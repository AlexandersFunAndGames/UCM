package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.move.PlayerMoves;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record MoveReleasePayload(int sequence, int phase) implements CustomPacketPayload {
	public static final Type<MoveReleasePayload> TYPE = new Type<>(Constants.id("move_release"));
	public static final StreamCodec<ByteBuf, MoveReleasePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, MoveReleasePayload::sequence,
		ByteBufCodecs.VAR_INT, MoveReleasePayload::phase,
		MoveReleasePayload::new);

	public void handle(IPayloadContext context) {
		PlayerMoves.release(context.player(), sequence, phase);
	}

	@Override
	public Type<MoveReleasePayload> type() {
		return TYPE;
	}
}
