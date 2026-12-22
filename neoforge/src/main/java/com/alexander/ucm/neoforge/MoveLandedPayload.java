package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.move.LocalMoves;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record MoveLandedPayload(int sequence, int phase, int hits, int freeze, float shake) implements CustomPacketPayload {
	public static final Type<MoveLandedPayload> TYPE = new Type<>(Constants.id("move_landed"));
	public static final StreamCodec<ByteBuf, MoveLandedPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, MoveLandedPayload::sequence,
		ByteBufCodecs.VAR_INT, MoveLandedPayload::phase,
		ByteBufCodecs.VAR_INT, MoveLandedPayload::hits,
		ByteBufCodecs.VAR_INT, MoveLandedPayload::freeze,
		ByteBufCodecs.FLOAT, MoveLandedPayload::shake,
		MoveLandedPayload::new);

	public void handle(IPayloadContext context) {
		LocalMoves.landed(sequence, phase, hits, freeze, shake);
	}

	@Override
	public Type<MoveLandedPayload> type() {
		return TYPE;
	}
}
