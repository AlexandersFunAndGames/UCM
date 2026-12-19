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

public record EditorAnimationPayload(String id, String name, String json, String base) implements CustomPacketPayload {
	public static final Type<EditorAnimationPayload> TYPE = new Type<>(Constants.id("editor_animation"));
	public static final StreamCodec<ByteBuf, EditorAnimationPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorAnimationPayload::id,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorAnimationPayload::name,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorAnimationPayload::json,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorAnimationPayload::base,
		EditorAnimationPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorFiles.saveAnimation(player, id, name, json, base, result -> PacketDistributor.sendToPlayer(player, new EditorResultPayload(result)));
	}

	@Override
	public Type<EditorAnimationPayload> type() {
		return TYPE;
	}
}
