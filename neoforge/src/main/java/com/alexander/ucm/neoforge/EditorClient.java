package com.alexander.ucm.neoforge;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.MobAttack;
import com.alexander.ucm.neoforge.client.editor.EditorScreen;
import com.alexander.ucm.neoforge.client.editor.Guide;
import com.alexander.ucm.neoforge.client.editor.PackTransfer;
import com.alexander.ucm.neoforge.client.editor.anim.AnimationScreen;
import com.alexander.ucm.script.compile.LoadError;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class EditorClient {
	public static List<EditorFiles.File> files = List.of();
	public static List<EditorPacks.Pack> packs = List.of();
	public static String pack = EditorFiles.PACK;
	public static boolean packGone;
	private static boolean gotPacks;
	@Nullable
	public static EditorFiles.Source source;
	@Nullable
	public static EditorFiles.Result result;
	@Nullable
	public static Listener listener;
	public static List<MobAttack> mobAttacks = List.of();
	public static final List<Draft> DRAFTS = new ArrayList<>();
	@Nullable
	public static Script script;
	public static boolean windowFocused, drawingWindow;

	public record Script(String id, String text, String base) {
	}

	public interface Listener {
		default void source(EditorFiles.Source source) {
		}

		default void checked(int edit, String id, List<LoadError> errors) {
		}

		default void made(EditorPacks.Made made) {
		}

		default void deleted(EditorPacks.Deleted deleted) {
		}

		default void exported(boolean ok, String message, @Nullable Path file) {
		}

		default void imported(EditorPacks.Imported imported) {
		}

		void result(int batch, EditorFiles.Result result);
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

	static void deleted(EditorPacks.Deleted deleted) {
		files = deleted.files();
		if (deleted.ok()) packGone = false;
		if (listener != null) listener.deleted(deleted);
	}

	public static void exported(boolean ok, String message, @Nullable Path file) {
		if (listener != null) listener.exported(ok, message, file);
	}

	public static void imported(EditorPacks.Imported imported) {
		if (listener != null) listener.imported(imported);
	}

	static void source(EditorFiles.Source source) {
		EditorClient.source = source;
		if (listener != null) listener.source(source);
	}

	static void result(int batch, EditorFiles.Result result) {
		EditorClient.result = result;
		files = result.files();
		if (listener != null) listener.result(batch, result);
	}

	static void clear() {
		DRAFTS.clear();
		script = null;
		mobAttacks = List.of();
		files = List.of();
		packs = List.of();
		pack = EditorFiles.PACK;
		packGone = false;
		gotPacks = false;
		PackTransfer.clear();
		Guide.leftWorld();
		source = null;
		result = null;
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
