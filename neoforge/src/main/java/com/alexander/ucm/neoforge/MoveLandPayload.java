package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.move.PlayerMoves;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record MoveLandPayload(int sequence, int phase) implements CustomPacketPayload {
	public static final Type<MoveLandPayload> TYPE = new Type<>(Constants.id("move_land"));
	public static final StreamCodec<ByteBuf, MoveLandPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, MoveLandPayload::sequence,
		ByteBufCodecs.VAR_INT, MoveLandPayload::phase,
		MoveLandPayload::new);

	public void handle(IPayloadContext context) {
		PlayerMoves.land(context.player(), sequence, phase);
	}

	@Override
	public Type<MoveLandPayload> type() {
		return TYPE;
	}
}
