package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AnimationJumpPayload(int entity, ResourceLocation animation, int number, double seconds) implements CustomPacketPayload {
	public static final Type<AnimationJumpPayload> TYPE = new Type<>(Constants.id("animation_jump"));
	public static final StreamCodec<ByteBuf, AnimationJumpPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, AnimationJumpPayload::entity,
		ResourceLocation.STREAM_CODEC, AnimationJumpPayload::animation,
		ByteBufCodecs.VAR_INT, AnimationJumpPayload::number,
		ByteBufCodecs.DOUBLE, AnimationJumpPayload::seconds,
		AnimationJumpPayload::new);

	public void handle(IPayloadContext context) {
		ClientAnimations.jump(context.player().level().getGameTime(), entity, animation, number, seconds);
	}

	@Override
	public Type<AnimationJumpPayload> type() {
		return TYPE;
	}
}
