package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.anim.NativeMoves;
import com.alexander.ucm.anim.NativeMoves.Move;
import com.alexander.ucm.anim.Recording;
import com.alexander.ucm.anim.Recording.Key;
import com.alexander.ucm.anim.Recording.Track;
import com.alexander.ucm.mixin.LivingEntityRendererAccessor;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.floats.Float2ObjectFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class RecordedAnimations {
	private static final float STEP = 0.25F;
	private static final float LONGEST = 200;
	private static final Set<Original> WARNED = new HashSet<>();
	@Nullable
	private static Map<AnimationDefinition, Float> played;

	public static List<Original> originals(Entity entity) {
		Recorder recorder = Recorder.of(entity);
		if (recorder == null) return List.of();
		List<Original> originals = new ArrayList<>();
		for (String name : List.of(MobInputs.IDLE, MobInputs.WALK)) {
			Original original = original(entity, name);
			Boolean moves = recorder.run(original, () -> recorder.moves(name));
			if (moves != null && moves) originals.add(original);
		}
		MobInputs.of(entity).moves().keySet().stream().sorted().forEach(name -> originals.add(original(entity, name)));
		return originals;
	}

	private static Original original(Entity entity, String name) {
		return new Original(EntityType.getKey(entity.getType()), name);
	}

	@Nullable
	public static JsonObject json(Entity entity, String name) {
		Recorder recorder = Recorder.of(entity);
		return recorder == null ? null : recorder.run(original(entity, name), () -> recorder.json(name));
	}

	@Nullable
	static AnimationDefinition definition(Entity entity, String name) {
		Recorder recorder = Recorder.of(entity);
		return recorder.run(original(entity, name), () -> {
			AnimationDefinition definition = recorder.definition(recorder.inputs.moves().get(name));
			return definition == null || recorder.json(definition) == null ? null : definition;
		});
	}

	@Nullable
	static float[] swings(Entity entity) {
		Recorder recorder = Recorder.of(entity);
		return recorder.run(original(entity, MobInputs.WALK), recorder::swings);
	}

	public static boolean failed(Original original) {
		return WARNED.contains(original);
	}

	public static void animated(AnimationDefinition definition, float scale) {
		if (played != null) played.put(definition, scale);
	}

	private interface Action<T> {
		@Nullable
		T run();
	}

	private record Recorder(LivingEntity entity, LivingEntityRendererAccessor renderer, EntityModel<LivingEntity> model,
							MobInputs inputs, Map<String, DrawnBone> bones) {
		@Nullable
		@SuppressWarnings("unchecked")
		static Recorder of(Entity entity) {
			if (!(entity instanceof LivingEntity living) || entity instanceof Player) return null;
			if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer<?, ?> renderer)) return null;
			Map<String, DrawnBone> bones = new TreeMap<>();
			Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
			ModelAnimator.bones(renderer.getModel()).forEach((name, bone) -> {
				if (bone instanceof DrawnBone drawn && seen.add(drawn.part())) bones.put(name, drawn);
			});
			var model = (EntityModel<LivingEntity>) renderer.getModel();
			return new Recorder(living, (LivingEntityRendererAccessor) renderer, model, MobInputs.of(entity), bones);
		}

		@Nullable
		<T> T run(Original original, Action<T> action) {
			float attackTime = model.attackTime;
			boolean riding = model.riding, young = model.young;
			float yRot = entity.yRotO, xRot = entity.xRotO, bodyRot = entity.yBodyRotO, headRot = entity.yHeadRotO;
			bones.values().forEach(Bone::save);
			model.attackTime = 0;
			model.riding = false;
			model.young = entity.isBaby();
			// horse heads and armor stand plates lerp from the old rotations, pin those
			entity.yRotO = entity.getYRot();
			entity.xRotO = entity.getXRot();
			entity.yBodyRotO = entity.yBodyRot;
			entity.yHeadRotO = entity.yHeadRot;
			try {
				return action.run();
			} catch (RuntimeException | LinkageError e) {
				if (WARNED.add(original)) Constants.LOGGER.warn("Can't record {} of {}", original.animation(), original.file(), e);
				return null;
			} finally {
				played = null;
				model.attackTime = attackTime;
				model.riding = riding;
				model.young = young;
				entity.yRotO = yRot;
				entity.xRotO = xRot;
				entity.yBodyRotO = bodyRot;
				entity.yHeadRotO = headRot;
				bones.values().forEach(Bone::restore);
			}
		}

		boolean moves(String name) {
			Recording probe = new Recording(1);
			Float2ObjectFunction<Map<Track, Vector3f>> source = source(name);
			for (float t = 0; t < 60; t += 2.7F) probe.add(source.get(t));
			return probe.moves();
		}

		@Nullable
		JsonObject json(String name) {
			Move move = inputs.moves().get(name);
			if (move == null) return loop(source(name));
			if (move.kind() == NativeMoves.Kind.ANIMATION) return animation(move);
			AnimationDefinition definition = definition(move);
			JsonObject exact = definition == null ? null : json(definition);
			return exact == null ? state(move) : exact;
		}

		private Float2ObjectFunction<Map<Track, Vector3f>> source(String name) {
			Map<String, MobPose.Values> stance = pose(0, 0, 0, 0, null, 0);
			if (name.equals(MobInputs.WALK)) return t -> difference(pose((float) t, 1, 0, 0, null, 0), stance);
			return t -> difference(pose(0, 0, (int) (float) t, Mth.frac((float) t), null, 0), stance);
		}

		private float[] swings() {
			Map<String, MobPose.Values> stance = pose(0, 0, 0, 0, null, 0);
			// 61 steps hit both the warden's 1/6 and the camel's 0.4
			float[] swings = new float[61];
			float full = 0;
			for (float t = 1; t < 60; t += 5.3F) {
				Map<Track, Vector3f> whole = difference(pose(t, 1, 0, 0, null, 0), stance);
				full += along(whole, whole);
				for (int i = 0; i < swings.length; i++) swings[i] += along(difference(pose(t, i / 60F, 0, 0, null, 0), stance), whole);
			}
			for (int i = 0; i < swings.length; i++) swings[i] /= full;
			return swings;
		}

		private static float along(Map<Track, Vector3f> part, Map<Track, Vector3f> whole) {
			float sum = 0;
			for (Map.Entry<Track, Vector3f> entry : whole.entrySet()) {
				float rest = entry.getKey().kind() == Kind.SCALE ? 1 : 0;
				Vector3f a = entry.getValue(), b = part.get(entry.getKey());
				sum += (a.x - rest) * (b.x - rest) + (a.y - rest) * (b.y - rest) + (a.z - rest) * (b.z - rest);
			}
			return sum;
		}

		@Nullable
		private JsonObject loop(Float2ObjectFunction<Map<Track, Vector3f>> source) {
			Recording probe = record(source, STEP * 2, (int) (LONGEST / STEP));
			if (!probe.moves()) return null;
			float length = probe.period(LONGEST, source);
			// spider legs reverse every quarter period, a sample has to land there
			int steps = Mth.ceil(length / STEP / 4) * 4;
			Recording cycle = record(source, length / steps, steps);
			cycle.close();
			return cycle.json(true);
		}

		private static Recording record(Float2ObjectFunction<Map<Track, Vector3f>> source, float step, int steps) {
			Recording recording = new Recording(step);
			for (int i = 0; i <= steps; i++) recording.add(source.get(i * step));
			return recording;
		}

		@Nullable
		private JsonObject animation(Move move) {
			if (move.duration() < 1) return null;
			Recording recording = record(t -> {
				// the animation is gone on its last tick, sample that as the end of the one before
				int tick = Math.min((int) (float) t, move.duration() - 1);
				float partial = (float) t - tick;
				// the tick count has to run along, frostmaw roars shake with age
				return difference(pose(0, 0, tick, partial, move, tick), pose(0, 0, tick, partial, null, 0));
			}, STEP, (int) (move.duration() / STEP));
			return recording.moves() ? recording.json(false) : null;
		}

		@Nullable
		private JsonObject state(Move move) {
			Map<String, MobPose.Values> stance = pose(0, 0, 0, 0, null, 0);
			Float2ObjectFunction<Map<Track, Vector3f>> source = t -> difference(pose(0, 0, 0, 0, move, (float) t), stance);
			Recording recording = record(source, STEP, (int) (LONGEST / STEP));
			if (!recording.moves()) return null;
			int settled = recording.settled();
			return settled * STEP > LONGEST * 0.9F ? loop(source) : recording.until(Math.max(1, settled)).json(false);
		}

		@Nullable
		private AnimationDefinition definition(Move move) {
			played = new IdentityHashMap<>();
			pose(0, 0, 0, 0, null, 0);
			pose(1, 1, 0, 0, null, 0);
			Set<AnimationDefinition> others = played.keySet();
			played = new IdentityHashMap<>();
			pose(0, 0, 0, 0, move, 0);
			Map<AnimationDefinition, Float> found = played;
			played = null;
			found.keySet().removeAll(others);
			if (found.size() != 1 || found.values().iterator().next() != 1) return null;
			return found.keySet().iterator().next();
		}

		@Nullable
		private JsonObject json(AnimationDefinition definition) {
			Map<Track, List<Key>> tracks = new LinkedHashMap<>();
			for (Map.Entry<String, List<AnimationChannel>> bone : new TreeMap<>(definition.boneAnimations()).entrySet()) {
				if (!ModelAnimator.bones(model).containsKey(bone.getKey())) continue;
				for (AnimationChannel channel : bone.getValue()) {
					Kind kind = kind(channel);
					if (kind == null || tracks.containsKey(new Track(bone.getKey(), kind))) return null;
					List<Key> keys = keys(channel, kind);
					if (keys == null) return null;
					if (!keys.isEmpty()) tracks.put(new Track(bone.getKey(), kind), keys);
				}
			}
			return Recording.json(definition.lengthInSeconds(), definition.looping(), tracks);
		}

		@Nullable
		private static Kind kind(AnimationChannel channel) {
			if (channel.target() == AnimationChannel.Targets.ROTATION) return Kind.ROTATION;
			if (channel.target() == AnimationChannel.Targets.POSITION) return Kind.POSITION;
			return channel.target() == AnimationChannel.Targets.SCALE ? Kind.SCALE : null;
		}

		@Nullable
		private static List<Key> keys(AnimationChannel channel, Kind kind) {
			List<Key> keys = new ArrayList<>();
			for (Keyframe frame : channel.keyframes()) {
				boolean smooth = frame.interpolation() == AnimationChannel.Interpolations.CATMULLROM;
				if (!smooth && frame.interpolation() != AnimationChannel.Interpolations.LINEAR) return null;
				// a jump is 2 frames at one time, nudge the second
				float time = keys.isEmpty() ? frame.timestamp() : Math.max(frame.timestamp(), keys.getLast().time() + 0.001F);
				keys.add(new Key(time, toFileUnits(frame.target(), kind), smooth ? Easing.CATMULLROM : Easing.LINEAR));
			}
			return keys;
		}

		private Map<String, MobPose.Values> pose(float limbSwing, float limbSwingAmount, int tickCount, float partialTick,
												   @Nullable Move move, float ticks) {
			bones.values().forEach(Bone::restore);
			inputs.leaveOut(entity, null, 0);
			MobInputs.partialTick = partialTick;
			try {
				inputs.clock(entity, tickCount);
				float age = renderer.ucm$getBob(entity, partialTick);
				if (move != null) inputs.put(entity, move, ticks, age);
				// wolves and golems do their walk pose in prepareMobModel
				model.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
				model.setupAnim(entity, limbSwing, limbSwingAmount, age, 0, 0);
			} finally {
				MobInputs.partialTick = Float.NaN;
				inputs.restore(entity);
			}
			Map<String, MobPose.Values> pose = new LinkedHashMap<>();
			bones.forEach((name, bone) -> pose.put(name, bone.now()));
			return pose;
		}

		private static Map<Track, Vector3f> difference(Map<String, MobPose.Values> pose, Map<String, MobPose.Values> stance) {
			Map<Track, Vector3f> difference = new LinkedHashMap<>();
			pose.forEach((bone, now) -> {
				MobPose.Values rest = stance.get(bone);
				difference.put(new Track(bone, Kind.ROTATION), toFileUnits(now.rotation().sub(rest.rotation()), Kind.ROTATION));
				difference.put(new Track(bone, Kind.POSITION), toFileUnits(now.position().sub(rest.position()), Kind.POSITION));
				difference.put(new Track(bone, Kind.SCALE), toFileUnits(now.scale().sub(rest.scale()), Kind.SCALE));
			});
			return difference;
		}

		private static Vector3f toFileUnits(Vector3f value, Kind kind) {
			float rest = kind == Kind.SCALE ? 1 : 0;
			return new Vector3f(rest + value.x / kind.factor(0), rest + value.y / kind.factor(1), rest + value.z / kind.factor(2));
		}
	}

	private RecordedAnimations() {
	}
}
