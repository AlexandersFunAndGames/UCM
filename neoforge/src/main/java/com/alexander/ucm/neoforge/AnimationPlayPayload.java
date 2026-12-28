package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public record AnimationPlayPayload(int entity, ResourceLocation animation, int elapsed, float speed, int fadeIn, int fadeOut, Optional<ResourceLocation> firstPerson, boolean model, boolean move,
	boolean lean, int number, Animation.Loop loop, double lasts, double stopped, int stopFade,
	List<Double> results, Map<String, Float> values) implements CustomPacketPayload {
	public static final Type<AnimationPlayPayload> TYPE = new Type<>(Constants.id("animation_play"));
	public static final StreamCodec<ByteBuf, AnimationPlayPayload> CODEC = StreamCodec.of(AnimationPlayPayload::write, AnimationPlayPayload::read);
	private static final StreamCodec<ByteBuf, Optional<ResourceLocation>> COMPANION = ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs::optional);
	private static final StreamCodec<ByteBuf, Animation.Loop> LOOP = ByteBufCodecs.idMapper(i -> Animation.Loop.values()[i], Animation.Loop::ordinal);
	static final StreamCodec<ByteBuf, List<Double>> RESULTS = ByteBufCodecs.DOUBLE.apply(ByteBufCodecs.list());
	static final StreamCodec<ByteBuf, Map<String, Float>> VALUES = ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.FLOAT);

	private static void write(ByteBuf buf, AnimationPlayPayload payload) {
		ByteBufCodecs.VAR_INT.encode(buf, payload.entity);
		ResourceLocation.STREAM_CODEC.encode(buf, payload.animation);
		ByteBufCodecs.VAR_INT.encode(buf, payload.elapsed);
		ByteBufCodecs.FLOAT.encode(buf, payload.speed);
		ByteBufCodecs.VAR_INT.encode(buf, payload.fadeIn);
		ByteBufCodecs.VAR_INT.encode(buf, payload.fadeOut);
		COMPANION.encode(buf, payload.firstPerson);
		ByteBufCodecs.BOOL.encode(buf, payload.model);
		ByteBufCodecs.BOOL.encode(buf, payload.move);
		ByteBufCodecs.BOOL.encode(buf, payload.lean);
		ByteBufCodecs.VAR_INT.encode(buf, payload.number);
		LOOP.encode(buf, payload.loop);
		ByteBufCodecs.DOUBLE.encode(buf, payload.lasts);
		ByteBufCodecs.DOUBLE.encode(buf, payload.stopped);
		ByteBufCodecs.VAR_INT.encode(buf, payload.stopFade);
		RESULTS.encode(buf, payload.results);
		VALUES.encode(buf, payload.values);
	}

	private static AnimationPlayPayload read(ByteBuf buf) {
		return new AnimationPlayPayload(ByteBufCodecs.VAR_INT.decode(buf), ResourceLocation.STREAM_CODEC.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.FLOAT.decode(buf),
			ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), COMPANION.decode(buf), ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.BOOL.decode(buf),
			ByteBufCodecs.VAR_INT.decode(buf), LOOP.decode(buf), ByteBufCodecs.DOUBLE.decode(buf), ByteBufCodecs.DOUBLE.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
			RESULTS.decode(buf), VALUES.decode(buf));
	}

	public static AnimationPlayPayload of(Entity entity, Playing playing) {
		return new AnimationPlayPayload(entity.getId(), playing.animation().id(), playing.elapsed(entity.level().getGameTime()), playing.speed(), playing.fadeIn(), playing.fadeOut(),
			Optional.ofNullable(playing.firstPerson()), playing.model(), playing.move(), playing.lean(), playing.number(),
			playing.animation().loop(), playing.ends() - playing.start(), playing.stoppedAt() - playing.start(), playing.stopFade(), playing.results(), playing.values());
	}

	public void handle(IPayloadContext context) {
		ClientAnimations.play(context.player().level(), this);
	}

	@Override
	public Type<AnimationPlayPayload> type() {
		return TYPE;
	}
}
