package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animator;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AnimationSkipRowPayload(ResourceLocation animation, int number, int row) implements CustomPacketPayload {
	public static final Type<AnimationSkipRowPayload> TYPE = new Type<>(Constants.id("animation_skip_row"));
	public static final StreamCodec<ByteBuf, AnimationSkipRowPayload> CODEC = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, AnimationSkipRowPayload::animation,
		ByteBufCodecs.VAR_INT, AnimationSkipRowPayload::number,
		ByteBufCodecs.VAR_INT, AnimationSkipRowPayload::row,
		AnimationSkipRowPayload::new);

	public void handle(IPayloadContext context) {
		Animator.skipRow(context.player(), animation, number, row);
	}

	@Override
	public Type<AnimationSkipRowPayload> type() {
		return TYPE;
	}
}
