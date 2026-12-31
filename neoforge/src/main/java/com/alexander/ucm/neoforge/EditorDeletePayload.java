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

public record EditorDeletePayload(String pack, String id, String name) implements CustomPacketPayload {
	public static final Type<EditorDeletePayload> TYPE = new Type<>(Constants.id("editor_delete"));
	public static final StreamCodec<ByteBuf, EditorDeletePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorDeletePayload::pack,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorDeletePayload::id,
		ByteBufCodecs.STRING_UTF8, EditorDeletePayload::name,
		EditorDeletePayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorFiles.delete(player, pack, id, name, result -> PacketDistributor.sendToPlayer(player, new EditorResultPayload(0, result)));
	}

	@Override
	public Type<EditorDeletePayload> type() {
		return TYPE;
	}
}
