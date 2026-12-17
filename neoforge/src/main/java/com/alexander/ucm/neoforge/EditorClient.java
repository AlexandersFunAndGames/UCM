package com.alexander.ucm.neoforge;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.neoforge.client.editor.EditorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.util.List;

public final class EditorClient {
	public static List<EditorFiles.File> files = List.of();
	@Nullable
	public static EditorFiles.Source source;
	@Nullable
	public static EditorFiles.Result result;
	@Nullable
	public static Listener listener;

	public interface Listener {
		void source(EditorFiles.Source source);

		void result(EditorFiles.Result result);
	}

	static void open(List<EditorFiles.File> files) {
		EditorClient.files = files;
		if (ModList.get().isLoaded("ldlib2")) openEditor();
		else needsLdlib();
	}

	static void source(EditorFiles.Source source) {
		EditorClient.source = source;
		if (listener != null) listener.source(source);
	}

	static void result(EditorFiles.Result result) {
		EditorClient.result = result;
		files = result.files();
		if (listener != null) listener.result(result);
	}

	static void clear() {
		files = List.of();
		source = null;
		result = null;
	}

	private static void openEditor() {
		EditorScreen.open();
	}

	private static void needsLdlib() {
		Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("ucm.editor.needs_ldlib2"));
	}

	private EditorClient() {
	}
}
