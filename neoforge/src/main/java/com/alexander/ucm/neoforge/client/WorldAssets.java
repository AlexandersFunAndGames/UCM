package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.AssetFiles;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.neoforge.UCMClientConfig;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import javax.annotation.Nullable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public final class WorldAssets {
	private static final String PREFIX = Constants.MOD_ID + "/";
	private static final PackSelectionConfig ALWAYS_ON = new PackSelectionConfig(true, Pack.Position.TOP, true);

	// a broken reload never finishes
	@Nullable
	private static CompletableFuture<Void> running;
	private static boolean asked, failed;

	public static void register(AddPackFindersEvent event) {
		if (event.getPackType() == PackType.CLIENT_RESOURCES) event.addRepositorySource(WorldAssets::offer);
	}

	private static void offer(Consumer<Pack> offered) {
		List<Pack> packs = failed ? List.of() : worldPacks();
		if (packs.isEmpty()) return;
		// asked twice means the reload broke, offering again would throw you out of the world
		if (running != null && asked) {
			failed = true;
			running = null;
			Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("ucm.world_assets.broken"));
			return;
		}
		asked = true;
		// separate packs would sort by name, children keep the world's order
		offered.accept(packs.getFirst().withChildren(packs.subList(1, packs.size())));
	}

	private static List<Pack> worldPacks() {
		IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
		if (server == null || !UCMClientConfig.WORLD_ASSETS.get()) return List.of();
		Path folder = server.getWorldPath(LevelResource.DATAPACK_DIR);
		return server.getPackRepository().getSelectedPacks().stream()
			.filter(pack -> pack.getId().startsWith(EditorFiles.FOLDER_PACK))
			.map(pack -> asResources(pack, folder.resolve(pack.getId().substring(EditorFiles.FOLDER_PACK.length()))))
			.filter(pack -> pack != null && hasAssets(pack))
			.toList();
	}

	@Nullable
	private static Pack asResources(Pack pack, Path path) {
		PackLocationInfo location = new PackLocationInfo(PREFIX + pack.getId(), pack.getTitle(), PackSource.WORLD, Optional.empty());
		Pack.ResourcesSupplier files = Files.isDirectory(path) ? new PathPackResources.PathResourcesSupplier(path) : new FilePackResources.FileResourcesSupplier(path);
		// resource overlays can differ from the ones the data pack uses
		Pack.Metadata read = Pack.readPackMetadata(location, files, SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES));
		if (read == null) return null;
		// a data pack's format number says nothing about its assets
		return new Pack(location, files, new Pack.Metadata(read.description(), PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), read.overlays(), true), ALWAYS_ON);
	}

	private static boolean hasAssets(Pack pack) {
		List<ResourceLocation> found = new ArrayList<>();
		try (PackResources resources = pack.open()) {
			for (String namespace : resources.getNamespaces(PackType.CLIENT_RESOURCES)) {
				for (String folder : AssetFiles.FOLDERS) resources.listResources(PackType.CLIENT_RESOURCES, namespace, folder, (file, stream) -> found.add(file));
			}
		}
		return !found.isEmpty();
	}

	private static Set<String> loaded() {
		return Minecraft.getInstance().getResourceManager().listPacks().map(PackResources::packId)
			.filter(id -> id.startsWith(PREFIX + EditorFiles.FOLDER_PACK)).collect(Collectors.toSet());
	}

	private static void reload() {
		failed = false;
		asked = false;
		CompletableFuture<Void> ours = Minecraft.getInstance().reloadResourcePacks();
		running = ours;
		ours.thenRun(() -> {
			if (running == ours) running = null;
		});
	}

	public static void refresh() {
		if (Minecraft.getInstance().getSingleplayerServer() == null) failed = false;
		// quitting the game logs out too
		if (!failed && Minecraft.getInstance().isRunning() && !loaded().equals(worldPacks().stream().map(Pack::getId).collect(Collectors.toSet()))) reload();
	}

	public static boolean reloads(String id) {
		return Minecraft.getInstance().getSingleplayerServer() != null && UCMClientConfig.WORLD_ASSETS.get() && AssetFiles.isAsset(id.substring(id.indexOf(':') + 1));
	}

	public static void saved(String id) {
		if (reloads(id)) reload();
		else refresh();
	}

	public static void imported(String pack) {
		failed = false;
		if (loaded().contains(PREFIX + pack)) reload();
		else refresh();
	}

	private WorldAssets() {
	}
}
