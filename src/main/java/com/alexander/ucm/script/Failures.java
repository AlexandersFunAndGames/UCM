package com.alexander.ucm.script;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.compile.LoadError;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;

import java.util.ArrayList;
import java.util.List;

// scripts that failed while running, since the last reload
public final class Failures {
	// a message can quote a whole nbt tag, the packet takes 32767 characters
	private static final int MAX_MESSAGE = 500;
	private static final List<LoadError> FAILED = new ArrayList<>();

	public static void report(Where where, String message) {
		LoadError failure = new LoadError(where, StringUtil.truncateStringIfNecessary(message, MAX_MESSAGE, true));
		// a broken function fails once for every script that calls it
		if (FAILED.contains(failure)) return;
		FAILED.add(failure);
		MinecraftServer server = PlatformHelper.getInstance().getCurrentServer();
		if (server == null) return;
		for (ServerPlayer player : receivers(server)) {
			player.sendSystemMessage(line(failure));
			PlatformHelper.getInstance().scriptFailed(player, failure);
		}
	}

	public static List<ServerPlayer> receivers(MinecraftServer server) {
		return server.getPlayerList().getPlayers().stream().filter(EditorFiles::allowed).toList();
	}

	public static void loaded(MinecraftServer server, int errors) {
		if (errors == 0) return;
		Component line = Component.translatable(errors == 1 ? "ucm.load_errors.one" : "ucm.load_errors", errors)
			.withStyle(style -> style.withColor(ChatFormatting.RED)
				.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/ucm errors"))
				.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("ucm.load_errors.hover"))));
		receivers(server).forEach(player -> player.sendSystemMessage(line));
	}

	public static Component line(LoadError failure) {
		return Component.translatable("ucm.script_failed", failure.file().toString(), failure.message())
			.withStyle(style -> style.withColor(ChatFormatting.RED)
				.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, failure.toString()))
				.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.copy.click"))));
	}

	public static List<LoadError> of(ResourceLocation file) {
		return FAILED.stream().filter(failure -> failure.file().equals(file)).toList();
	}

	public static void clear() {
		FAILED.clear();
	}

	private Failures() {
	}
}
