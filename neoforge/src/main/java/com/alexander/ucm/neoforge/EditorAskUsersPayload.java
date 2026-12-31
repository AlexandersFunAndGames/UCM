package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record EditorAskUsersPayload(String id, String name) implements CustomPacketPayload {
	public static final Type<EditorAskUsersPayload> TYPE = new Type<>(Constants.id("editor_ask_users"));
	public static final StreamCodec<ByteBuf, EditorAskUsersPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorAskUsersPayload::id,
		ByteBufCodecs.STRING_UTF8, EditorAskUsersPayload::name,
		EditorAskUsersPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		List<String> users = EditorFiles.allowed(player) ? EditorFiles.users(player.server, id, name) : List.of();
		List<String> goals = EditorFiles.allowed(player) ? EditorFiles.starterGoals(player.server, id, name) : List.of();
		context.reply(new EditorUsersPayload(id, name, users, goals));
	}

	@Override
	public Type<EditorAskUsersPayload> type() {
		return TYPE;
	}
}
