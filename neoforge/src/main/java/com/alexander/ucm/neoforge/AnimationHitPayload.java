package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Strike;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record AnimationHitPayload(ResourceLocation animation, int number, int row, List<Integer> targets, Strike strike) implements CustomPacketPayload {
	public static final Type<AnimationHitPayload> TYPE = new Type<>(Constants.id("animation_hit"));
	public static final StreamCodec<FriendlyByteBuf, AnimationHitPayload> CODEC = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, AnimationHitPayload::animation,
		ByteBufCodecs.VAR_INT, AnimationHitPayload::number,
		ByteBufCodecs.VAR_INT, AnimationHitPayload::row,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(Hits.MAX_TARGETS)), AnimationHitPayload::targets,
		Strike.STREAM_CODEC, AnimationHitPayload::strike,
		AnimationHitPayload::new);

	public void handle(IPayloadContext context) {
		Animator.hit(context.player(), animation, number, row, targets, strike);
	}

	@Override
	public Type<AnimationHitPayload> type() {
		return TYPE;
	}
}
