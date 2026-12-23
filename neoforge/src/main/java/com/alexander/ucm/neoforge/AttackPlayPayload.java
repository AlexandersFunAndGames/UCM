package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.move.LocalAttacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AttackPlayPayload(ResourceLocation attack, int sequence) implements CustomPacketPayload {
	public static final Type<AttackPlayPayload> TYPE = new Type<>(Constants.id("attack_play"));
	public static final StreamCodec<ByteBuf, AttackPlayPayload> CODEC = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, AttackPlayPayload::attack,
		ByteBufCodecs.VAR_INT, AttackPlayPayload::sequence,
		AttackPlayPayload::new);

	public void handle(IPayloadContext context) {
		LocalAttacks.play(attack, sequence);
	}

	@Override
	public Type<AttackPlayPayload> type() {
		return TYPE;
	}
}
