package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AnimationPlayPayload(int entity, ResourceLocation animation, int elapsed, float speed, int fadeIn, int fadeOut) implements CustomPacketPayload {
	public static final Type<AnimationPlayPayload> TYPE = new Type<>(Constants.id("animation_play"));
	public static final StreamCodec<ByteBuf, AnimationPlayPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, AnimationPlayPayload::entity,
		ResourceLocation.STREAM_CODEC, AnimationPlayPayload::animation,
		ByteBufCodecs.VAR_INT, AnimationPlayPayload::elapsed,
		ByteBufCodecs.FLOAT, AnimationPlayPayload::speed,
		ByteBufCodecs.VAR_INT, AnimationPlayPayload::fadeIn,
		ByteBufCodecs.VAR_INT, AnimationPlayPayload::fadeOut,
		AnimationPlayPayload::new);

	public static AnimationPlayPayload of(Entity entity, Playing playing) {
		return new AnimationPlayPayload(entity.getId(), playing.animation().id(), playing.elapsed(entity.level().getGameTime()), playing.speed(), playing.fadeIn(), playing.fadeOut());
	}

	public void handle(IPayloadContext context) {
		ClientAnimations.play(context.player().level(), this);
	}

	@Override
	public Type<AnimationPlayPayload> type() {
		return TYPE;
	}
}
