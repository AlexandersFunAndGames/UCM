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

public record MoveStartPayload(ResourceLocation move, int index, int sequence, int played) implements CustomPacketPayload {
	public static final Type<MoveStartPayload> TYPE = new Type<>(Constants.id("move_start"));
	public static final StreamCodec<ByteBuf, MoveStartPayload> CODEC = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, MoveStartPayload::move,
		ByteBufCodecs.VAR_INT, MoveStartPayload::index,
		ByteBufCodecs.VAR_INT, MoveStartPayload::sequence,
		ByteBufCodecs.VAR_INT, MoveStartPayload::played,
		MoveStartPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		Move found = Scripts.current().moves().move(move);
		if (found == null || !PlayerMoves.start(player, found, index, sequence, played)) PacketDistributor.sendToPlayer(player, new MoveCancelPayload(sequence));
	}

	@Override
	public Type<MoveStartPayload> type() {
		return TYPE;
	}
}
