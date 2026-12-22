package com.alexander.ucm.neoforge;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.MobAttack;
import com.alexander.ucm.neoforge.client.editor.EditorScreen;
import com.alexander.ucm.neoforge.client.editor.anim.AnimationScreen;
import com.alexander.ucm.script.compile.LoadError;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public final class EditorClient {
	public static List<EditorFiles.File> files = List.of();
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
