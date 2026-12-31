package com.alexander.ucm.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;

// the math of the curve view, values in the units the inspector shows
public final class Curves {
	public record Range(float from, float to) {
		// room above and below, and a flat curve still gets some height
		public static Range fit(float min, float max, float step) {
			float middle = (min + max) / 2;
			// huge values need a wider range or both ends round to the same float
			float half = Math.max(Math.max((max - min) * 0.6F, step * 10), Math.abs(middle) * 1e-5F);
			return new Range(middle - half, middle + half);
		}

		public float y(float value, float top, float height) {
			return top + (to - value) / (to - from) * height;
		}

		public float by(float pixels, float height) {
			return -pixels / height * (to - from);
		}

		public float at(float y, float top, float height) {
			return to + by(y - top, height);
		}

		public Range zoom(float around, float factor, float step) {
			float least = Math.max(step * 5, Math.abs(around) * 1e-5F);
			float span = Math.max(Math.min((to - from) * factor, step * 1_000_000), least);
			float low = around - (around - from) * span / (to - from);
			return new Range(low, low + span);
		}

		public Range grown(float value) {
			return new Range(Math.min(from, value), Math.max(to, value));
		}

		// 1, 2 or 5 times a power of ten with at least this many pixels between the lines
		public float grid(float height, float pixels) {
			float least = (to - from) * pixels / height;
			float power = (float) Math.pow(10, Math.floor(Math.log10(least)));
			for (float times : new float[] {1, 2, 5}) if (power * times >= least) return power * times;
			return power * 10;
		}
	}

	// one drag of a value, measured on the range it was grabbed in
	public static final class ValueDrag {
		private final Range start;
		private Range range;
		private boolean moved;

		public ValueDrag(Range start) {
			this.start = range = start;
		}

		// grows when dragged past the edge
		public Range range() {
			return range;
		}

		// how far the stored number goes, NaN while there is nothing to write
		public float by(float stored, float drawn, float down, float height, float step) {
			float by = down == 0 ? 0 : dragged(stored, start.by(down, height), step);
			range = range.grown(drawn + by);
			if (by == 0 && !moved) return Float.NaN;
			moved = true;
			return by;
		}
	}

	private Curves() {
	}

	public static float step(Kind kind) {
		return switch (kind) {
			case ROTATION -> 1;
			case POSITION -> 0.1F;
			case SCALE -> 0.01F;
		};
	}

	// how far a dragged value goes, step 0 is no snapping
	public static float dragged(float from, float by, float step) {
		if (step == 0) return by;
		float to = Math.round((from + by) / step) * step;
		// a sideways drag leaves an odd value as it is
		return to == Math.round(from / step) * step ? 0 : to - from;
	}
}
