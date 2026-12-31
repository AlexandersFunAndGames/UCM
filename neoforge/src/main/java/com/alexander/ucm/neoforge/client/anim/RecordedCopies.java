package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.NativeMoves.Kind;
import com.alexander.ucm.anim.NativeMoves.Move;
import com.alexander.ucm.mixin.AnimationStateAccessor;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.state.States;
import com.google.gson.JsonObject;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.EntityModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RecordedCopies {
	private static Map<EntityType<?>, Candidates> copied = Map.of();
	@Nullable
	private static Copied posing;
	@Nullable
	private static Entity posed;
	@Nullable
	private static List<Bone> touched;

	private record State(Move move, Animation copy, @Nullable AnimationDefinition definition) {
	}

	// copies by name and state, resolved by the ids that got picked
	private static final class Candidates {
		private final Map<String, Map<ResourceLocation, Animation>> byName = new HashMap<>();
		private final Map<Set<ResourceLocation>, Copied> resolved = new HashMap<>();
		// the one without any state, asked for every frame
		@Nullable
		private Copied stateless;

		private Copied resolve(Map<ResourceLocation, States.On> on) {
			Set<ResourceLocation> picked = new HashSet<>();
			for (var byState : byName.values()) {
				Animation copy = Animation.pick(byState, on);
				if (copy != null) picked.add(copy.id());
			}
			Copied made = resolved.get(picked);
			if (made != null) return made;
			resolved.put(picked, made = new Copied());
			for (var entry : byName.entrySet()) {
				Animation copy = Animation.pick(entry.getValue(), on);
				if (copy != null) made.copies.put(entry.getKey(), copy);
			}
			return made;
		}
	}

	private static final class Copied {
		private final Map<String, Animation> copies = new HashMap<>();
		private final Set<String> leftOut = new HashSet<>();
		private final List<State> states = new ArrayList<>();
		@Nullable
		private MobInputs inputs;
		@Nullable
		private Animation idle, walk, ownIdle;
		@Nullable
		private float[] swings;

		// only what the mob has, the copy can be from another version of its mod
		private void measure(Entity entity) {
			inputs = MobInputs.of(entity);
			Entity fresh = entity.getType().create(entity.level());
			if (fresh == null) return;
			Set<String> names = new HashSet<>();
			RecordedAnimations.originals(fresh).forEach(original -> names.add(original.animation()));
			names.retainAll(copies.keySet());
			for (String name : names) {
				Animation copy = copies.get(name);
				Move move = inputs.moves().get(name);
				AnimationDefinition definition = move != null && move.kind() == Kind.STATE ? RecordedAnimations.definition(fresh, name) : null;
				if (move != null && move.kind() == Kind.STATE) states.add(new State(move, copy, definition));
				if (definition == null) leftOut.add(name);
			}
			if (names.contains(MobInputs.WALK)) {
				swings = RecordedAnimations.swings(fresh);
				if (swings == null) leftOut.remove(MobInputs.WALK);
				else walk = copies.get(MobInputs.WALK);
			}
			// a mob that holds still has no idle of its own, ours still plays
			idle = copies.get(MobInputs.IDLE);
			if (!names.contains(MobInputs.IDLE)) return;
			JsonObject recorded = inputs.countsFrames() ? RecordedAnimations.json(fresh, MobInputs.IDLE) : null;
			if (recorded != null) ownIdle = Animations.parse(idle.copyOf().file(), MobInputs.IDLE, recorded);
		}

		private float swing(float amount) {
			float at = Math.min(amount, 1) * (swings.length - 1);
			int i = Math.min((int) at, swings.length - 2);
			return Mth.lerp(at - i, swings[i], swings[i + 1]);
		}
	}

	static void replace(Collection<Animation> animations) {
		Map<EntityType<?>, Candidates> byType = new IdentityHashMap<>();
		for (Animation animation : animations) {
			if (!animation.replaces() || !animation.copyOf().recorded()) continue;
			Original original = animation.copyOf();
			BuiltInRegistries.ENTITY_TYPE.getOptional(original.file())
				.ifPresent(type -> byType.computeIfAbsent(type, t -> new Candidates())
					.byName.computeIfAbsent(original.animation(), name -> new HashMap<>()).put(animation.state(), animation));
		}
		copied = byType;
	}

	public static void remeasure() {
		copied.values().forEach(mob -> {
			mob.resolved.clear();
			mob.stateless = null;
		});
	}

	@Nullable
	private static Copied of(Entity entity) {
		Candidates mob = copied.get(entity.getType());
		// partialTick is set while recording and for the editor, both need the bare stance
		if (mob == null || !Float.isNaN(MobInputs.partialTick)) return null;
		var on = PlatformHelper.getInstance().states(entity).on();
		Copied made = on.isEmpty() ? mob.stateless : null;
		if (made == null) made = mob.resolve(on);
		if (on.isEmpty()) mob.stateless = made;
		if (made.inputs == null) made.measure(entity);
		return made.leftOut.isEmpty() && made.states.isEmpty() && made.idle == null ? null : made;
	}

	public static <T extends Entity> boolean prepareMobModel(EntityModel<T> model, T entity, float limbSwing, float limbSwingAmount, float partialTick) {
		Copied mob = of(entity);
		if (mob == null) return false;
		boolean walks = mob.walk == null;
		leaveOut(mob, entity, entity.tickCount + partialTick);
		try {
			model.prepareMobModel(entity, walks ? limbSwing : 0, walks ? limbSwingAmount : 0, partialTick);
		} finally {
			putBack(mob, entity);
		}
		return true;
	}

	public static <T extends Entity> boolean setupAnim(EntityModel<T> model, T entity, float limbSwing, float limbSwingAmount, float age,
														float headYaw, float headPitch, float partialTick) {
		Copied mob = of(entity);
		if (mob == null) return false;
		boolean walks = mob.walk == null;
		float modelAge = leaveOut(mob, entity, age);
		try {
			model.setupAnim(entity, walks ? limbSwing : 0, walks ? limbSwingAmount : 0, modelAge, headYaw, headPitch);
		} finally {
			putBack(mob, entity);
		}
		touched = new ArrayList<>();
		ModelAnimator.molang(entity, partialTick);
		if (mob.idle != null) {
			float walking = mob.walk == null ? limbSwingAmount : mob.swing(limbSwingAmount);
			play(model, entity, mob.idle, around(mob.idle, age), mob.idle.standingWeight(walking));
			// subtract the idle the model still played under the attack
			if (mob.ownIdle != null && modelAge > 0) play(model, entity, mob.ownIdle, around(mob.ownIdle, modelAge), -1);
		}
		if (mob.walk != null) play(model, entity, mob.walk, around(mob.walk, limbSwing), mob.swing(limbSwingAmount));
		Animation attack = mob.copies.get(mob.inputs.playing(entity));
		if (attack != null) play(model, entity, attack, attack.wrap((mob.inputs.tick(entity) + partialTick) / 20), 1);
		for (State state : mob.states) {
			AnimationState running = MobInputs.state(entity, state.move);
			if (!running.isStarted()) continue;
			// states are stopped for the model, add the time since lastTime ourselves
			long since = Mth.lfloor(age * 50) - ((AnimationStateAccessor) running).ucm$getLastTime();
			play(model, entity, state.copy, state.copy.wrap(Math.max(0, running.getAccumulatedTime() + since) / 1000F), 1);
		}
		ModelAnimator.molangDone();
		return true;
	}

	private static float leaveOut(Copied mob, Entity entity, float age) {
		posing = mob;
		posed = entity;
		return mob.inputs.leaveOut(entity, mob.leftOut, age);
	}

	private static void putBack(Copied mob, Entity entity) {
		posing = null;
		posed = null;
		mob.inputs.restore(entity);
	}

	private static float around(Animation animation, float ticks) {
		return animation.length() > 0 ? Mth.positiveModulo(ticks / 20, animation.length()) : 0;
	}

	private static void play(Object model, Entity entity, Animation animation, float seconds, float weight) {
		ModelAnimator.add(model, entity, animation, seconds, weight, touched);
	}

	@Nullable
	static List<Bone> takeTouched() {
		List<Bone> bones = touched;
		touched = null;
		return bones;
	}

	public static boolean skips(AnimationDefinition definition, long time) {
		if (posing == null) return false;
		for (State state : posing.states) {
			if (state.definition != definition) continue;
			AnimationState running = MobInputs.state(posed, state.move);
			if (running.isStarted() && running.getAccumulatedTime() == time) return true;
		}
		return false;
	}

	private RecordedCopies() {
	}
}
