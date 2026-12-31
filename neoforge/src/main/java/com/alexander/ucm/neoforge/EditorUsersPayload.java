package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record EditorUsersPayload(String id, String name, List<String> users, List<String> goals) implements CustomPacketPayload {
	public static final Type<EditorUsersPayload> TYPE = new Type<>(Constants.id("editor_users"));
	public static final StreamCodec<ByteBuf, EditorUsersPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorUsersPayload::id,
		ByteBufCodecs.STRING_UTF8, EditorUsersPayload::name,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID).apply(ByteBufCodecs.list()), EditorUsersPayload::users,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID).apply(ByteBufCodecs.list()), EditorUsersPayload::goals,
		EditorUsersPayload::new);

	public void handle(IPayloadContext context) {
		EditorClient.users(this);
	}

	@Override
	public Type<EditorUsersPayload> type() {
		return TYPE;
	}
}
