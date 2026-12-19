package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.move.LocalMoves;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record MoveCarryPayload(int sequence, int target) implements CustomPacketPayload {
	public static final Type<MoveCarryPayload> TYPE = new Type<>(Constants.id("move_carry"));
	public static final StreamCodec<ByteBuf, MoveCarryPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, MoveCarryPayload::sequence,
		ByteBufCodecs.VAR_INT, MoveCarryPayload::target,
		MoveCarryPayload::new);

	public void handle(IPayloadContext context) {
		LocalMoves.carry(sequence, target);
	}

	@Override
	public Type<MoveCarryPayload> type() {
		return TYPE;
	}
}
