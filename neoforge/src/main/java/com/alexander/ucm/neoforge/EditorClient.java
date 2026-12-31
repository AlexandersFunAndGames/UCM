package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.ai.AiNames;
import com.alexander.ucm.editor.DeathMessages;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.PackMirrors;
import com.alexander.ucm.editor.SoundEvents;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.MobAttack;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.neoforge.client.WorldAssets;
import com.alexander.ucm.neoforge.client.editor.EditorScreen;
import com.alexander.ucm.neoforge.client.editor.Guide;
import com.alexander.ucm.neoforge.client.editor.PackTransfer;
import com.alexander.ucm.neoforge.client.editor.anim.AnimationScreen;
import com.alexander.ucm.script.compile.LoadError;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class EditorClient {
	public static final KeyMapping EDITOR_KEY = new KeyMapping("key.ucm.editor", InputConstants.UNKNOWN.getValue(), "key.categories.ucm");
	public static final KeyMapping ANIMATIONS_KEY = new KeyMapping("key.ucm.animation_editor", InputConstants.UNKNOWN.getValue(), "key.categories.ucm");
	private static boolean editorHeld, animationsHeld;
	public static List<EditorFiles.File> files = List.of();
	public static List<EditorPacks.Pack> packs = List.of();
	public static String pack = EditorFiles.PACK;
	public static boolean packGone;
	private static boolean gotPacks;
	@Nullable
	public static EditorFiles.Source source;
	@Nullable
	public static EditorFiles.Result result;
	private static final AiNames NO_NAMES = new AiNames(List.of(), List.of(), Map.of());
	public static EditorAiNamesPayload aiNames = new EditorAiNamesPayload(List.of(), NO_NAMES);
	@Nullable
	public static SoundEvents.Info sound;
	public static DeathMessages.Info death;
	@Nullable
	public static Listener listener;
	public static List<MobAttack> mobAttacks = List.of();
	public static final Map<String, ScriptFile> SCRIPT_HISTORY = new HashMap<>();
	public static final List<Draft> DRAFTS = new ArrayList<>();
	@Nullable
	public static Script script;
	public static final List<Draft> HISTORY = new ArrayList<>();
	// state of the editor's own window, kept here because the window class needs ldlib2
	public static boolean windowFocused, drawingWindow;

	public record Script(String id, String text, String base) {
	}

	public interface Listener {
		default void source(EditorFiles.Source source) {
		}

		default void users(EditorUsersPayload answer) {
		}

		default void mirror(PackMirrors.State state) {
		}

		default void section(EditorSectionPayload answer) {
		}

		default void checked(int edit, String id, List<LoadError> errors) {
		}

		default void failed(LoadError failure) {
		}

		default void made(EditorPacks.Made made) {
		}

		default void changed(EditorPacks.Made changed) {
		}

		default void icon(String pack, long changed, byte[] png) {
		}

		default void deleted(EditorPacks.Deleted deleted) {
		}

		default void exported(boolean ok, String message, @Nullable Path file) {
		}

		default void imported(EditorPacks.Imported imported) {
		}

		void result(int batch, EditorFiles.Result result);
	}

	static void keys() {
		editorHeld = pressed(EDITOR_KEY, editorHeld, "ucm editor");
		animationsHeld = pressed(ANIMATIONS_KEY, animationsHeld, "ucm editor animations");
	}

	private static boolean pressed(KeyMapping key, boolean held, String command) {
		boolean clicked = false;
		while (key.consumeClick()) clicked = true;
		if (clicked && !held) command(command);
		return key.isDown();
	}

	private static void command(String command) {
		LocalPlayer player = Minecraft.getInstance().player;
		// the server only sends us the command when we may use it
		if (player.connection.getCommands().getRoot().getChild(Constants.MOD_ID) != null) player.connection.sendCommand(command);
		else player.displayClientMessage(Component.translatable("ucm.editor.no_permission_open"), true);
	}

	static void open(List<EditorFiles.File> files) {
		EditorClient.files = files;
		if (ModList.get().isLoaded("ldlib2")) openEditor();
		else needsLdlib();
	}

	public static void openAnimations() {
		if (ModList.get().isLoaded("ldlib2")) openAnimationEditor();
		else needsLdlib();
	}

	static void packs(List<EditorPacks.Pack> packs) {
		// keep the open pack when the list only reorders. a new world's ucm pack isn't listed yet
		boolean gone = isListed(EditorClient.packs) && !isListed(packs);
		if (gone || !gotPacks) pack = packs.isEmpty() ? EditorFiles.PACK : packs.getFirst().id();
		packGone |= gone;
		gotPacks = true;
		EditorClient.packs = packs;
	}

	public static boolean isListed(List<EditorPacks.Pack> packs) {
		return packs.stream().anyMatch(listed -> listed.id().equals(pack));
	}

	static void made(EditorPacks.Made made) {
		if (listener != null) listener.made(made);
	}

	static void changed(EditorPacks.Made changed) {
		if (listener != null) listener.changed(changed);
	}

	static void icon(String pack, long changed, byte[] png) {
		if (listener != null) listener.icon(pack, changed, png);
	}

	static void deleted(EditorPacks.Deleted deleted) {
		files = deleted.files();
		if (deleted.ok()) packGone = false;
		if (listener != null) listener.deleted(deleted);
		if (deleted.ok()) WorldAssets.refresh();
	}

	public static void exported(boolean ok, String message, @Nullable Path file) {
		if (listener != null) listener.exported(ok, message, file);
	}

	public static void imported(EditorPacks.Imported imported) {
		if (listener != null) listener.imported(imported);
		if (imported.ok()) WorldAssets.imported(imported.id());
	}

	static void source(EditorFiles.Source source) {
		EditorClient.source = source;
		if (listener != null) listener.source(source);
	}

	public static void askAiNames(List<String> entities) {
		if (entities.equals(aiNames.entities())) return;
		aiNames = new EditorAiNamesPayload(entities, NO_NAMES);
		if (!entities.isEmpty()) PacketDistributor.sendToServer(new EditorAskAiNamesPayload(entities));
	}

	static void mirror(PackMirrors.State state) {
		if (listener != null) listener.mirror(state);
	}

	static void users(EditorUsersPayload answer) {
		if (listener != null) listener.users(answer);
	}

	// a deleted file's drafts and undo steps would bring it back
	public static void forget(String file) {
		List<Draft> gone = Stream.concat(lost(DRAFTS, file), lost(HISTORY, file)).toList();
		DRAFTS.removeAll(gone);
		HISTORY.removeAll(gone);
	}

	// never saved animations weren't in the file, they stay with their rows
	public static Stream<Draft> lost(List<Draft> drafts, String file) {
		Set<ResourceLocation> fresh = Stream.concat(DRAFTS.stream(), HISTORY.stream())
			.filter(draft -> draft instanceof Clip clip && clip.isNew())
			.map(draft -> ((Clip) draft).animation().id())
			.collect(Collectors.toSet());
		return drafts.stream().filter(draft -> draft.file().toString().equals(file)
			&& !(draft instanceof Clip clip && fresh.contains(clip.animation().id()))
			&& !(draft instanceof Rows rows && fresh.contains(rows.animation())));
	}

	static void result(int batch, EditorFiles.Result result) {
		EditorClient.result = result;
		files = result.files();
		if (listener != null) listener.result(batch, result);
		// imports send one with the pack's id too, imported() handles those
		if (result.ok() && !result.id().startsWith(EditorFiles.FOLDER_PACK)) WorldAssets.saved(result.id());
	}

	static void clear() {
		DRAFTS.clear();
		HISTORY.clear();
		script = null;
		mobAttacks = List.of();
		SCRIPT_HISTORY.clear();
		files = List.of();
		packs = List.of();
		pack = EditorFiles.PACK;
		packGone = false;
		gotPacks = false;
		PackTransfer.clear();
		Guide.leftWorld();
		if (ModList.get().isLoaded("ldlib2")) {
			AnimationScreen.leftWorld();
			EditorScreen.leftWorld();
		}
		source = null;
		result = null;
		aiNames = new EditorAiNamesPayload(List.of(), NO_NAMES);
		sound = null;
		death = null;
	}

	private static void openEditor() {
		EditorScreen.open();
	}

	private static void openAnimationEditor() {
		AnimationScreen.open();
	}

	private static void needsLdlib() {
		Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("ucm.editor.needs_ldlib2"));
	}

	private EditorClient() {
	}
}
