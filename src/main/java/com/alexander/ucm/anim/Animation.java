package com.alexander.ucm.anim;

import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.state.States;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record Animation(ResourceLocation id, float length, Loop loop, boolean override, Map<String, Bone> bones, @Nullable Original copyOf, boolean replaces, boolean onlyStanding,
		@Nullable ResourceLocation state, Map<String, Boolean> poses) {
	public record Original(ResourceLocation file, String animation) {
		public boolean recorded() {
			return !file.getPath().endsWith(".json");
		}
	}

	public enum Loop {
		ONCE, LOOP, HOLD;

		public static Loop of(boolean repeat) {
			return repeat ? LOOP : ONCE;
		}
	}

	// which of an original's copies plays, null is the one without a state
	@Nullable
	public static <T> T pick(Map<ResourceLocation, T> byState, Map<ResourceLocation, States.On> on) {
		T best = byState.get(null);
		ResourceLocation newest = null;
		long start = 0;
		for (var entry : on.entrySet()) {
			ResourceLocation id = entry.getKey();
			T copy = byState.get(id);
			long since = entry.getValue().start();
			// same tick goes by id, or it could flip between syncs
			if (copy == null || newest != null && (since < start || since == start && id.compareTo(newest) < 0)) continue;
			best = copy;
			newest = id;
			start = since;
		}
		return best;
	}

	// the one playing instead of the original while no state is on
	@Nullable
	public static Animation replacement(Stream<Animation> animations, Original original) {
		return animations.filter(a -> a.replaces && a.state == null && a.copyOf.equals(original)).findFirst().orElse(null);
	}

	// a copy of the mob's own idle keeps running while it walks, like the original did
	public float standingWeight(float walking) {
		return onlyStanding ? 1 - Math.min(walking, 1) : 1;
	}

	// what the formulas read, without the q.
	public Set<String> queries() {
		return formulas().flatMap(formula -> formula.queries().stream()).collect(Collectors.toSet());
	}

	public Set<ResourceLocation> customQueries() {
		return formulas().flatMap(Molang::customQueries).collect(Collectors.toSet());
	}

	private Stream<Molang> formulas() {
		return bones.values().stream().flatMap(bone -> Stream.of(bone.rotation, bone.position, bone.scale))
			.filter(Objects::nonNull).flatMap(Channel::formulas);
	}

	public record Bone(@Nullable Channel rotation, @Nullable Channel position, @Nullable Channel scale) {
	}

	public Animation hold() {
		return with(Loop.HOLD);
	}

	public Animation with(Loop loop) {
		return loop == this.loop ? this : new Animation(id, length, loop, override, bones, copyOf, replaces, onlyStanding, state, poses);
	}

	public Animation posed(Map<String, Boolean> poses) {
		return poses.equals(this.poses) ? this : new Animation(id, length, loop, override, bones, copyOf, replaces, onlyStanding, state, poses);
	}

	public boolean overrides(String bone) {
		return poses.getOrDefault(bone, override);
	}

	public float wrap(float seconds) {
		if (loop == Loop.LOOP && length > 0) return seconds % length;
		return Math.min(seconds, length);
	}

	public static final class Channel {
		public static final byte LINEAR = 0, CATMULLROM = 1, STEP = 2;

		private final float[] times;
		private final float[] pre;
		private final float[] post;
		private final byte[] modes;
		@Nullable
		private final Molang[] preExpr;
		@Nullable
		private final Molang[] postExpr;
		@Nullable
		private final float[] factor;
		@Nullable
		private final Easing[] easings;
		@Nullable
		private final float[] easingArgs;
		@Nullable
		private final boolean[] split;

		Channel(float[] times, float[] pre, float[] post, byte[] modes, @Nullable Molang[] preExpr, @Nullable Molang[] postExpr, @Nullable float[] factor,
			@Nullable Easing[] easings, @Nullable float[] easingArgs, @Nullable boolean[] split) {
			this.times = times;
			this.pre = pre;
			this.post = post;
			this.modes = modes;
			this.preExpr = preExpr;
			this.postExpr = postExpr;
			this.factor = factor;
			this.easings = easings;
			this.easingArgs = easingArgs;
			this.split = split;
		}

		public Stream<String> queries() {
			return formulas().flatMap(formula -> formula.queries().stream());
		}

		Stream<Molang> formulas() {
			return Stream.of(preExpr, postExpr).filter(Objects::nonNull).flatMap(Arrays::stream).filter(Objects::nonNull);
		}

		public float[] times() {
			return times;
		}

		public float lastTime() {
			return times[times.length - 1];
		}

		public void sample(float seconds, MolangContext context, Vector3f out) {
			int last = times.length - 1;
			context.animTime = seconds;
			if (seconds < times[0]) {
				set(out, 0, context, false);
				return;
			}
			if (seconds >= times[last]) {
				set(out, last, context, true);
				return;
			}
			int i = 0;
			while (times[i + 1] <= seconds) i++;
			if (modes[i] == STEP) {
				set(out, i, context, true);
				return;
			}
			float alpha = (seconds - times[i]) / (times[i + 1] - times[i]);
			Easing easing = easings == null ? Easing.LINEAR : easings[i + 1];
			if (easing != Easing.LINEAR) alpha = easing.apply(alpha, easingArgs[i + 1]);
			if (modes[i] == CATMULLROM || modes[i + 1] == CATMULLROM || easing == Easing.CATMULLROM) {
				int after = Math.min(last, i + 2);
				// geckolib reads pre and post as two keys, so pre leads the spline
				boolean fromPre = easing == Easing.CATMULLROM && split[i];
				for (int axis = 0; axis < 3; axis++) {
					float before = fromPre ? pre(i * 3 + axis, context) : post(Math.max(0, i - 1) * 3 + axis, context);
					out.setComponent(axis, Mth.catmullrom(alpha, before,
						post(i * 3 + axis, context), pre((i + 1) * 3 + axis, context), pre(after * 3 + axis, context)));
				}
				return;
			}
			int a = i * 3, b = a + 3;
			out.set(
				Mth.lerp(alpha, post(a, context), pre(b, context)),
				Mth.lerp(alpha, post(a + 1, context), pre(b + 1, context)),
				Mth.lerp(alpha, post(a + 2, context), pre(b + 2, context)));
		}

		private float pre(int slot, MolangContext context) {
			if (preExpr == null || preExpr[slot] == null) return pre[slot];
			return preExpr[slot].eval(context) * factor[slot % 3];
		}

		private float post(int slot, MolangContext context) {
			if (postExpr == null || postExpr[slot] == null) return post[slot];
			return postExpr[slot].eval(context) * factor[slot % 3];
		}

		private void set(Vector3f out, int key, MolangContext context, boolean after) {
			int slot = key * 3;
			if (after) out.set(post(slot, context), post(slot + 1, context), post(slot + 2, context));
			else out.set(pre(slot, context), pre(slot + 1, context), pre(slot + 2, context));
		}
	}
}
