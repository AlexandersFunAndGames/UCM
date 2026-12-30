package com.alexander.ucm.neoforge.api;

import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.HeldEffects;
import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.effect.PlayedEffect;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.state.StateFile;
import com.alexander.ucm.state.States;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Map;

/** What the script blocks do, for other mods. Call it on the server. */
public final class UcmApi {
	/** Plays an effect once at a place. Throws IllegalArgumentException for an unknown effect or value. */
	public static void playEffect(ServerLevel level, ResourceLocation effect, Vec3 at, Map<String, Float> values) {
		check(effect(effect), values);
		if (!Double.isFinite(at.x) || !Double.isFinite(at.y) || !Double.isFinite(at.z)) throw new IllegalArgumentException("at can't be " + at);
		new PlayedEffect(effect, PlayedEffect.NO_ENTITY, at, Map.copyOf(values), PlayedEffect.NO_ENTITY, null).send(level);
	}

	/** Plays an effect once on an entity. Source is who caused it and has to be in the same level. */
	public static void playEffect(Entity on, ResourceLocation effect, Map<String, Float> values, @Nullable Entity source) {
		server(on);
		check(effect(effect), values);
		if (source != null && source.level() != on.level()) throw new IllegalArgumentException("source is in another level");
		new PlayedEffect(effect, on.getId(), on.position(), Map.copyOf(values), source == null ? PlayedEffect.NO_ENTITY : source.getId(), null)
			.send((ServerLevel) on.level());
	}

	/** Starts a held effect, or gives a running one new values. */
	public static void startEffect(Entity on, ResourceLocation effect, Map<String, Float> values) {
		server(on);
		check(effect(effect), values);
		HeldEffects.start(on, effect, Map.copyOf(values));
	}

	public static void stopEffect(Entity on, ResourceLocation effect) {
		server(on);
		effect(effect);
		HeldEffects.stop(on, effect);
	}

	/** Stops every held effect on the entity. */
	public static void stopEffects(Entity on) {
		server(on);
		HeldEffects.stopAll(on);
	}

	public static boolean effectPlaying(Entity on, ResourceLocation effect) {
		effect(effect);
		return HeldEffects.playing(on, effect);
	}

	/** Starts a state, or starts its time over. 0 seconds or less takes the length from its file. */
	public static void startState(LivingEntity on, ResourceLocation state, double seconds) {
		server(on);
		StateFile file = Scripts.current().states().get(state);
		if (file == null) throw new IllegalArgumentException(StateFile.unknown(state, Scripts.current().stateFiles()));
		States.start(on, file, seconds > 0 ? States.ticks(seconds) : file.length());
	}

	public static void stopState(LivingEntity on, ResourceLocation state) {
		server(on);
		declared(state);
		States.stop(on, state);
	}

	public static boolean hasState(LivingEntity on, ResourceLocation state) {
		return on(on, state) != null;
	}

	/** -1 when the entity isn't in the state, infinity when it has no end. */
	public static double stateSecondsLeft(LivingEntity on, ResourceLocation state) {
		States.On current = on(on, state);
		if (current == null) return -1;
		return current.ticks() < 0 ? Double.POSITIVE_INFINITY : current.ticks() / 20.0;
	}

	/** Null when it has no material. */
	@Nullable
	public static ResourceLocation entityMaterial(Entity entity) {
		return Materials.of(entity.getType());
	}

	@Nullable
	public static ResourceLocation itemMaterial(ItemStack stack) {
		return Materials.of(stack);
	}

	@Nullable
	public static ResourceLocation blockMaterial(BlockState state) {
		return Materials.of(state);
	}

	private static EffectFile effect(ResourceLocation id) {
		EffectFile file = Scripts.current().effects().get(id);
		if (file == null) throw new IllegalArgumentException(EffectFile.unknown(id, Scripts.current().effectFiles()));
		return file;
	}

	private static void check(EffectFile effect, Map<String, Float> values) {
		values.forEach((name, value) -> {
			String wrong = AnimationValues.wrong(effect.id(), effect.values().defaults(), name, value);
			if (wrong != null) throw new IllegalArgumentException(wrong);
		});
	}

	private static void server(Entity on) {
		if (on.level().isClientSide) throw new IllegalArgumentException("call this on the server");
	}

	private static void declared(ResourceLocation state) {
		if (!Scripts.current().stateFiles().contains(state.withPrefix(StateFile.STATES)))
			throw new IllegalArgumentException(StateFile.unknown(state, Scripts.current().stateFiles()));
	}

	@Nullable
	private static States.On on(LivingEntity entity, ResourceLocation state) {
		declared(state);
		return PlatformHelper.getInstance().states(entity).on().get(state);
	}

	private UcmApi() {
	}
}
