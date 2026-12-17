package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;

public record AnimationStopPayload(int entity, Optional<ResourceLocation> animation, int fade) implements CustomPacketPayload {
	public static final Type<AnimationStopPayload> TYPE = new Type<>(Constants.id("animation_stop"));
	public static final StreamCodec<ByteBuf, AnimationStopPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, AnimationStopPayload::entity,
		ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), AnimationStopPayload::animation,
		ByteBufCodecs.VAR_INT, AnimationStopPayload::fade,
		AnimationStopPayload::new);

	public void handle(IPayloadContext context) {
		ClientAnimations.stop(context.player().level().getGameTime(), entity, animation.orElse(null), fade);
	}

	@Override
	public Type<AnimationStopPayload> type() {
		return TYPE;
	}
}
