package com.alexander.ucm.anim;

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

		Channel(float[] times, float[] pre, float[] post, byte[] modes) {
			this.times = times;
			this.pre = pre;
			this.post = post;
			this.modes = modes;
		}

		public float lastTime() {
			return times[times.length - 1];
		}

		public void sample(float seconds, Vector3f out) {
			int last = times.length - 1;
			if (seconds < times[0]) {
				set(out, pre, 0);
				return;
			}
			if (seconds >= times[last]) {
				set(out, post, last);
				return;
			}
			int i = 0;
			while (times[i + 1] <= seconds) i++;
			if (modes[i] == STEP) {
				set(out, post, i);
				return;
			}
			float alpha = (seconds - times[i]) / (times[i + 1] - times[i]);
			if (modes[i] == CATMULLROM || modes[i + 1] == CATMULLROM) {
				int before = Math.max(0, i - 1), after = Math.min(last, i + 2);
				out.set(catmullrom(alpha, before, i, after, 0), catmullrom(alpha, before, i, after, 1), catmullrom(alpha, before, i, after, 2));
				return;
			}
			int a = i * 3, b = a + 3;
			out.set(Mth.lerp(alpha, post[a], pre[b]), Mth.lerp(alpha, post[a + 1], pre[b + 1]), Mth.lerp(alpha, post[a + 2], pre[b + 2]));
		}

		private float catmullrom(float alpha, int before, int i, int after, int axis) {
			return Mth.catmullrom(alpha, post[before * 3 + axis], post[i * 3 + axis], pre[(i + 1) * 3 + axis], pre[after * 3 + axis]);
		}

		private static void set(Vector3f out, float[] values, int key) {
			out.set(values[key * 3], values[key * 3 + 1], values[key * 3 + 2]);
		}
	}
}
