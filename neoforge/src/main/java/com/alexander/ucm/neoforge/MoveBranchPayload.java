package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.move.PlayerMoves;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record MoveBranchPayload(int from, int phase, int branch, int sequence, int played) implements CustomPacketPayload {
	public static final Type<MoveBranchPayload> TYPE = new Type<>(Constants.id("move_branch"));
	public static final StreamCodec<ByteBuf, MoveBranchPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, MoveBranchPayload::from,
		ByteBufCodecs.VAR_INT, MoveBranchPayload::phase,
		ByteBufCodecs.VAR_INT, MoveBranchPayload::branch,
		ByteBufCodecs.VAR_INT, MoveBranchPayload::sequence,
		ByteBufCodecs.VAR_INT, MoveBranchPayload::played,
		MoveBranchPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		if (!PlayerMoves.branch(player, from, phase, branch, sequence, played)) PacketDistributor.sendToPlayer(player, new MoveCancelPayload(sequence));
	}

	@Override
	public Type<MoveBranchPayload> type() {
		return TYPE;
	}
}
