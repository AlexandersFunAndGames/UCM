package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.attack.PlayerAttacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AttackStartPayload(ResourceLocation attack, int sequence, int held, int played) implements CustomPacketPayload {
	public static final Type<AttackStartPayload> TYPE = new Type<>(Constants.id("attack_start"));
	public static final StreamCodec<ByteBuf, AttackStartPayload> CODEC = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, AttackStartPayload::attack,
		ByteBufCodecs.VAR_INT, AttackStartPayload::sequence,
		ByteBufCodecs.VAR_INT, AttackStartPayload::held,
		ByteBufCodecs.VAR_INT, AttackStartPayload::played,
		AttackStartPayload::new);

	public void handle(IPayloadContext context) {
		PlayerAttacks.request(context.player(), attack, sequence, held, played);
	}

	@Override
	public Type<AttackStartPayload> type() {
		return TYPE;
	}
}
