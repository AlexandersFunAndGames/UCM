package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.PlayerMoves;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record MoveKeyPayload(ResourceLocation move, int key, int sequence, int played) implements CustomPacketPayload {
	public static final Type<MoveKeyPayload> TYPE = new Type<>(Constants.id("move_key"));
	public static final StreamCodec<ByteBuf, MoveKeyPayload> CODEC = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, MoveKeyPayload::move,
		ByteBufCodecs.VAR_INT, MoveKeyPayload::key,
		ByteBufCodecs.VAR_INT, MoveKeyPayload::sequence,
		ByteBufCodecs.VAR_INT, MoveKeyPayload::played,
		MoveKeyPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		Move found = Scripts.current().moves().move(move);
		if (found == null || !PlayerMoves.key(player, found, key, sequence, played)) PacketDistributor.sendToPlayer(player, new MoveCancelPayload(sequence));
	}

	@Override
	public Type<MoveKeyPayload> type() {
		return TYPE;
	}
}
