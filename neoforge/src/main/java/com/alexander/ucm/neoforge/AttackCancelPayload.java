package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.move.LocalAttacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AttackCancelPayload(int sequence, int left) implements CustomPacketPayload {
	public static final Type<AttackCancelPayload> TYPE = new Type<>(Constants.id("attack_cancel"));
	public static final StreamCodec<ByteBuf, AttackCancelPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, AttackCancelPayload::sequence,
		ByteBufCodecs.VAR_INT, AttackCancelPayload::left,
		AttackCancelPayload::new);

	public void handle(IPayloadContext context) {
		LocalAttacks.cancel(sequence, left);
	}

	@Override
	public Type<AttackCancelPayload> type() {
		return TYPE;
	}
}
