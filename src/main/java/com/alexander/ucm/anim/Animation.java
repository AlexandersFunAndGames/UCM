package com.alexander.ucm.anim;

import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.anim.molang.MolangContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.Map;

public record Animation(ResourceLocation id, float length, Loop loop, boolean override, Map<String, Bone> bones) {
	public enum Loop {
		ONCE, LOOP, HOLD
	}

	public record Bone(@Nullable Channel rotation, @Nullable Channel position, @Nullable Channel scale) {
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

		Channel(float[] times, float[] pre, float[] post, byte[] modes, @Nullable Molang[] preExpr, @Nullable Molang[] postExpr, @Nullable float[] factor,
			@Nullable Easing[] easings, @Nullable float[] easingArgs) {
			this.times = times;
			this.pre = pre;
			this.post = post;
			this.modes = modes;
			this.preExpr = preExpr;
			this.postExpr = postExpr;
			this.factor = factor;
			this.easings = easings;
			this.easingArgs = easingArgs;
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
				int before = Math.max(0, i - 1), after = Math.min(last, i + 2);
				out.set(catmullrom(alpha, before, i, after, 0, context), catmullrom(alpha, before, i, after, 1, context), catmullrom(alpha, before, i, after, 2, context));
				return;
			}
			int a = i * 3, b = a + 3;
			out.set(Mth.lerp(alpha, post(a, context), pre(b, context)), Mth.lerp(alpha, post(a + 1, context), pre(b + 1, context)), Mth.lerp(alpha, post(a + 2, context), pre(b + 2, context)));
		}

		private float pre(int slot, MolangContext context) {
			if (preExpr == null || preExpr[slot] == null) return pre[slot];
			return preExpr[slot].eval(context) * factor[slot % 3];
		}

		private float post(int slot, MolangContext context) {
			if (postExpr == null || postExpr[slot] == null) return post[slot];
			return postExpr[slot].eval(context) * factor[slot % 3];
		}

		private float catmullrom(float alpha, int before, int i, int after, int axis, MolangContext context) {
			return Mth.catmullrom(alpha, post(before * 3 + axis, context), post(i * 3 + axis, context), pre((i + 1) * 3 + axis, context), pre(after * 3 + axis, context));
		}

		private void set(Vector3f out, int key, MolangContext context, boolean after) {
			int slot = key * 3;
			if (after) out.set(post(slot, context), post(slot + 1, context), post(slot + 2, context));
			else out.set(pre(slot, context), pre(slot + 1, context), pre(slot + 2, context));
		}
	}
}
