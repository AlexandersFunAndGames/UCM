package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.AnimationImport;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.editor.anim.StartAnimator;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

final class BlockbenchImport {
	private static final int MAX_FILE = 32 * 1024 * 1024;

	static void choose(FittedScreen screen) {
		screen.zips.pick("ucm.import.button", Dialog.suffixFilter(".bbmodel").or(Dialog.suffixFilter(".json")), BlockbenchImport::takes,
			"ucm.editor.zip.confirm", "ucm.import.drop_too", file -> read(screen, file));
	}

	static boolean takes(File file) {
		String name = file.getName().toLowerCase(Locale.ROOT);
		return (name.endsWith(".bbmodel") || name.endsWith(".json")) && file.isFile();
	}

	static void read(FittedScreen screen, File file) {
		if (file.length() > MAX_FILE) {
			screen.say(Component.translatable("ucm.import.too_big", file.getName(), MAX_FILE / 1024 / 1024));
			return;
		}
		Util.ioPool().execute(() -> {
			AnimationImport.Result read = null;
			try {
				read = AnimationImport.convert(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
			} catch (IOException e) {
				Constants.LOGGER.warn("Couldn't read {}", file, e);
			}
			AnimationImport.Result result = read;
			Minecraft.getInstance().execute(() -> {
				if (EditorClient.listener != screen) return;
				if (result == null) screen.say(Component.translatable("ucm.editor.zip.unreadable", file.getName()));
				else if (result.error() != null) screen.say(result.error());
				else open(screen, file, result);
			});
		});
	}

	private static void open(FittedScreen screen, File file, AnimationImport.Result result) {
		String stem = EditorFiles.name(file.getName().replaceFirst("(?i)(\\.animation)?\\.json$|\\.bbmodel$", ""));
		String name = stem.isEmpty() ? "animation" : stem;
		Runnable then = () -> StartAnimator.imported(name, result.file(), result.leftOut());
		if (screen instanceof EditorScreen editor) editor.packing.inPack(() -> editor.leave(then));
		else then.run();
	}

	private BlockbenchImport() {
	}
}
