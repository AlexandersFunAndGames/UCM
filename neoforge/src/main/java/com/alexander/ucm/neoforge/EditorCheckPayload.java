package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorCheckPayload(int edit, String pack, String id, String json) implements CustomPacketPayload {
	public static final Type<EditorCheckPayload> TYPE = new Type<>(Constants.id("editor_check"));
	public static final StreamCodec<ByteBuf, EditorCheckPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, EditorCheckPayload::edit,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorCheckPayload::pack,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorCheckPayload::id,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorCheckPayload::json,
		EditorCheckPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		if (EditorFiles.allowed(player)) context.reply(new EditorErrorsPayload(edit, id, EditorFiles.check(player.server, pack, id, json)));
	}

	@Override
	public Type<EditorCheckPayload> type() {
		return TYPE;
	}
}
