package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorPacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorAskIconPayload(String pack, long changed) implements CustomPacketPayload {
	public static final Type<EditorAskIconPayload> TYPE = new Type<>(Constants.id("editor_ask_icon"));
	public static final StreamCodec<ByteBuf, EditorAskIconPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorAskIconPayload::pack,
		ByteBufCodecs.VAR_LONG, EditorAskIconPayload::changed,
		EditorAskIconPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorPacks.icon(player, pack, png -> PacketDistributor.sendToPlayer(player, new EditorPackIconPayload(pack, changed, png)));
	}

	@Override
	public Type<EditorAskIconPayload> type() {
		return TYPE;
	}
}
