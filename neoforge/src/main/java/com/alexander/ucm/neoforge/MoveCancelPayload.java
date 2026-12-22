package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.move.LocalMoves;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record MoveCancelPayload(int sequence, int left) implements CustomPacketPayload {
	public static final Type<MoveCancelPayload> TYPE = new Type<>(Constants.id("move_cancel"));
	public static final StreamCodec<ByteBuf, MoveCancelPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, MoveCancelPayload::sequence,
		ByteBufCodecs.VAR_INT, MoveCancelPayload::left,
		MoveCancelPayload::new);

	public void handle(IPayloadContext context) {
		LocalMoves.cancel(sequence, left);
	}

	@Override
	public Type<MoveCancelPayload> type() {
		return TYPE;
	}
}
