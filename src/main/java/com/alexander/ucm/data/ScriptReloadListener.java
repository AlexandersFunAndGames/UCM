package com.alexander.ucm.data;

import com.alexander.ucm.Constants;
import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.ScriptBehavior;
import com.alexander.ucm.ai.ScriptGoal;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.QuerySync;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.editor.DamageFiles;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.state.States;
import com.alexander.ucm.store.Table;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ScriptReloadListener extends SimpleJsonResourceReloadListener {
	private static final Gson GSON = new Gson();
	// held until the reload commits, so a failed /reload keeps the old scripts
	@Nullable
	private static Scripts pending;

	private final HolderLookup.Provider registries;

	// the registry tags aren't bound yet during a reload
	private final Supplier<Materials.Known> materials;

	public ScriptReloadListener(HolderLookup.Provider registries, Supplier<Materials.Known> materials) {
		super(GSON, Constants.MOD_ID);
		this.registries = registries;
		this.materials = materials;
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		pending = load(files, manager, registries, materials.get());
	}

	public static void reload(MinecraftServer server) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		scanDirectory(server.getResourceManager(), Constants.MOD_ID, GSON, files);
		install(load(files, server.getResourceManager(), server.registryAccess(), Materials.known(server.registryAccess())));
		PlatformHelper.getInstance().sendFiles(server.getPlayerList().getPlayers());
	}

	private static Scripts load(Map<ResourceLocation, JsonElement> files, ResourceManager manager, HolderLookup.Provider registries,
		Materials.Known materials) {
		Scripts scripts = Scripts.load(files, tables(manager), null, DamageFiles.saved(manager), Side.SERVER, registries, materials);
		if (scripts.errors().isEmpty()) return scripts;
		String list = scripts.errors().stream().map(LoadError::toString).collect(Collectors.joining("\n  ", "\n  ", ""));
		Constants.LOGGER.warn("{} UCM script errors, a file that fails to load is skipped:{}", scripts.errors().size(), list);
		return scripts;
	}

	// tables merge across all packs, everything else only takes the top one
	private static Map<ResourceLocation, List<Table.Copy>> tables(ResourceManager manager) {
		Map<ResourceLocation, List<Table.Copy>> tables = new HashMap<>();
		FileToIdConverter files = FileToIdConverter.json(Constants.MOD_ID + "/tables");
		files.listMatchingResourceStacks(manager).forEach((location, stack) -> {
			List<Table.Copy> copies = new ArrayList<>();
			for (Resource resource : stack) {
				JsonElement json = null;
				try (Reader reader = resource.openAsReader()) {
					json = GsonHelper.fromJson(GSON, reader, JsonElement.class);
				} catch (IOException | JsonParseException e) {
					Constants.LOGGER.error("Couldn't parse {} from {}", location, resource.sourcePackId(), e);
				}
				copies.add(new Table.Copy(resource.sourcePackId(), json));
			}
			tables.put(files.fileToId(location).withPrefix(Table.TABLES), copies);
		});
		return tables;
	}

	public static void installPending() {
		if (pending == null) return;
		install(pending);
		pending = null;
		MinecraftServer server = PlatformHelper.getInstance().getCurrentServer();
		// the editor shows its own
		if (server != null && !EditorFiles.saving()) Failures.loaded(server, Scripts.current().errorsWithoutTies().size());
	}

	private static void install(Scripts scripts) {
		MinecraftServer server = PlatformHelper.getInstance().getCurrentServer();
		List<Mob> mobs = server == null ? List.of() : ScriptGoal.loadedMobs(server);
		// old stop actions need the old keys and triggers
		mobs.forEach(ScriptReloadListener::detach);
		PlayerAttacks.endAll();
		List<LivingEntity> inStates = server == null ? List.of() : States.beforeReload(server);
		scripts.install();
		inStates.forEach(States::afterReload);
		Animator.stopWorkedOut();
		QuerySync.clear();
		List<LoadError> ties = Stream.concat(scripts.moves().ties().stream(), scripts.attacks().ties().stream()).toList();
		if (!ties.isEmpty()) {
			String list = ties.stream().map(LoadError::toString).collect(Collectors.joining("\n  ", "\n  ", ""));
			Constants.LOGGER.warn("{} problems with UCM weapon and attack items:{}", ties.size(), list);
		}
		mobs.forEach(mob -> attach(mob, scripts));
	}

	// ai files go last so they find the scripted ones
	public static void attach(Mob mob, Scripts scripts) {
		ScriptBehavior.add(mob, scripts);
		ScriptGoal.add(mob, scripts);
		AiEdit.apply(mob, scripts);
	}

	public static void detach(Mob mob) {
		ScriptBehavior.remove(mob);
		// puts removed scripted goals back, so before ScriptGoal
		AiEdit.restore(mob);
		ScriptGoal.remove(mob);
	}
}
