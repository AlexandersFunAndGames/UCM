package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Map;

public record AttackValuesPayload(ResourceLocation animation, int sequence, List<Double> results, Map<String, Float> values) implements CustomPacketPayload {
	public static final Type<AttackValuesPayload> TYPE = new Type<>(Constants.id("attack_values"));
	public static final StreamCodec<ByteBuf, AttackValuesPayload> CODEC = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, AttackValuesPayload::animation,
		ByteBufCodecs.VAR_INT, AttackValuesPayload::sequence,
		AnimationPlayPayload.RESULTS, AttackValuesPayload::results,
		AnimationPlayPayload.VALUES, AttackValuesPayload::values,
		AttackValuesPayload::new);

	public void handle(IPayloadContext context) {
		ClientAnimations.workedOut(context.player().getId(), this);
	}

	@Override
	public Type<AttackValuesPayload> type() {
		return TYPE;
	}
}
