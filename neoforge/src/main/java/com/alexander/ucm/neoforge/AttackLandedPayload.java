package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.move.LocalAttacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AttackLandedPayload(int sequence, double seconds) implements CustomPacketPayload {
	public static final Type<AttackLandedPayload> TYPE = new Type<>(Constants.id("attack_landed"));
	public static final StreamCodec<ByteBuf, AttackLandedPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, AttackLandedPayload::sequence, ByteBufCodecs.DOUBLE, AttackLandedPayload::seconds,
		AttackLandedPayload::new);

	public void handle(IPayloadContext context) {
		LocalAttacks.landed(sequence, seconds);
	}

	@Override
	public Type<AttackLandedPayload> type() {
		return TYPE;
	}
}
