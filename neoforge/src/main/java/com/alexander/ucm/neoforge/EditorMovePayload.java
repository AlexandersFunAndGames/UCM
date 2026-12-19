package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorMovePayload(String id, String json, String base) implements CustomPacketPayload {
	public static final Type<EditorMovePayload> TYPE = new Type<>(Constants.id("editor_move"));
	public static final StreamCodec<ByteBuf, EditorMovePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorMovePayload::id,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorMovePayload::json,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorMovePayload::base,
		EditorMovePayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorFiles.saveMove(player, id, json, base, result -> PacketDistributor.sendToPlayer(player, new EditorResultPayload(result)));
	}

	@Override
	public Type<EditorMovePayload> type() {
		return TYPE;
	}
}
