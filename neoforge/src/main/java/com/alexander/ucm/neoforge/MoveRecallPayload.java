package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.move.PlayerMoves;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record MoveRecallPayload() implements CustomPacketPayload {
	public static final Type<MoveRecallPayload> TYPE = new Type<>(Constants.id("move_recall"));
	public static final StreamCodec<ByteBuf, MoveRecallPayload> CODEC = StreamCodec.unit(new MoveRecallPayload());

	public void handle(IPayloadContext context) {
		PlayerMoves.recall(context.player());
	}

	@Override
	public Type<MoveRecallPayload> type() {
		return TYPE;
	}
}
