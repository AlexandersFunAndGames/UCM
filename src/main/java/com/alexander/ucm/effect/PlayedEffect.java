package com.alexander.ucm.effect;

import com.alexander.ucm.platform.PlatformHelper;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// at is the contact point of a hit, otherwise it only matters without an entity.
// source is who caused it, weapon the material it was done with and only hits have one
public record PlayedEffect(ResourceLocation effect, int entity, Vec3 at, Map<String, Float> values, int source,
		@Nullable ResourceLocation weapon) {
	public static final int NO_ENTITY = -1;
	public static final StreamCodec<FriendlyByteBuf, PlayedEffect> STREAM_CODEC = StreamCodec.of(PlayedEffect::write, PlayedEffect::read);

	private static final List<Runnable> late = new ArrayList<>();

	public void send(ServerLevel level) {
		// not added yet in its join event, so the client doesn't have it either
		if (entity != NO_ENTITY && level.getEntity(entity) == null) late.add(() -> sendNow(level));
		else sendNow(level);
	}

	// end of the server tick
	public static void sendLate() {
		List<Runnable> waiting = List.copyOf(late);
		late.clear();
		waiting.forEach(Runnable::run);
	}

	public static void clearLate() {
		late.clear();
	}

	private void sendNow(ServerLevel level) {
		if (!PlatformHelper.getInstance().canPlayEffect(level, this)) return;
		for (ServerPlayer player : level.players()) {
			if (player.blockPosition().closerToCenterThan(at, 32)) PlatformHelper.getInstance().playEffect(player, this);
		}
	}

	private static void write(FriendlyByteBuf buf, PlayedEffect p) {
		buf.writeResourceLocation(p.effect);
		buf.writeInt(p.entity);
		buf.writeVec3(p.at);
		writeValues(buf, p.values);
		buf.writeInt(p.source);
		buf.writeNullable(p.weapon, FriendlyByteBuf::writeResourceLocation);
	}

	static void writeValues(FriendlyByteBuf buf, Map<String, Float> values) {
		buf.writeMap(values, FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeFloat);
	}

	private static PlayedEffect read(FriendlyByteBuf buf) {
		ResourceLocation effect = buf.readResourceLocation();
		int entity = buf.readInt();
		Vec3 at = buf.readVec3();
		if (!Double.isFinite(at.x) || !Double.isFinite(at.y) || !Double.isFinite(at.z)) throw new DecoderException("effect position " + at);
		return new PlayedEffect(effect, entity, at, readValues(buf), buf.readInt(), buf.readNullable(FriendlyByteBuf::readResourceLocation));
	}

	static Map<String, Float> readValues(FriendlyByteBuf buf) {
		Map<String, Float> values = buf.readMap(FriendlyByteBuf::readUtf, FriendlyByteBuf::readFloat);
		values.forEach((name, value) -> {
			if (!Float.isFinite(value)) throw new DecoderException("effect value " + name + " " + value);
		});
		return values;
	}
}
