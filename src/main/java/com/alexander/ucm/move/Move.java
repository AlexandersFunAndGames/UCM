package com.alexander.ucm.move;

import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.effect.EffectFile;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public final class Move {
	private static final int MAX_LENGTH = 1200;

	public enum Shape {
		ARC, BOX, SPHERE, BLADE, THROWN
	}

	public record Trigger(String name, @Nullable ResourceLocation key) {
		public static final Trigger CLICK = new Trigger("click", null), HOLD = new Trigger("hold", null);
		public static final Trigger RELEASE = new Trigger("release", null), USE = new Trigger("use", null);
		public static final Trigger KEY_1 = new Trigger("key_1", null), KEY_2 = new Trigger("key_2", null);
		public static final Trigger KEY_3 = new Trigger("key_3", null), KEY_4 = new Trigger("key_4", null);
		public static final Trigger HIT = new Trigger("hit", null), LAND = new Trigger("land", null);
		public static final List<Trigger> BUILT_IN = List.of(CLICK, HOLD, RELEASE, USE, KEY_1, KEY_2, KEY_3, KEY_4, HIT, LAND);

		public Trigger(ResourceLocation key) {
			this(key.toString(), key);
		}

		@Nullable
		public static Trigger parse(String name) {
			ResourceLocation key = name.indexOf(':') < 0 ? null : ResourceLocation.tryParse(name);
			if (key != null) return new Trigger(key);
			return BUILT_IN.stream().filter(trigger -> trigger.name.equals(name)).findFirst().orElse(null);
		}
	}

	public record Sound(Holder<SoundEvent> event, float volume, float pitch) {
	}

	// forward, up, right from where the row started
	public record Spot(float at, Vec3 to, Easing easing) {
	}

	// angle is the whole cone, gap and range are between the two hitboxes
	public record Aim(float range, float angle, float gap, float stretch) {
	}

	// scale only changes the flat travel
	public record Aimed(float heading, double scale) {
		public Vec3 turned(Vec3 step) {
			return Movement.turned(step.multiply(scale, 1, scale), heading);
		}
	}

	// impulse is forward, up, right in blocks per tick
	public record Movement(Vec3 impulse, List<Spot> keys, boolean reset, boolean body, float input, boolean turn, @Nullable Aim aim) {
		public Aimed aimed(AABB self, @Nullable AABB target, float heading) {
			if (aim == null || target == null) return new Aimed(heading, 1);
			Vec3 way = target.getCenter().subtract(self.getCenter());
			double far = Math.hypot(way.x, way.z);
			if (far < 1.0E-4) return new Aimed(heading, 0);
			// how far along that line the two hitboxes start to touch
			double edge = far * Math.max(1 - (self.getXsize() + target.getXsize()) / 2 / Math.abs(way.x),
				1 - (self.getZsize() + target.getZsize()) / 2 / Math.abs(way.z));
			if (edge > aim.range) return new Aimed(heading, 1);
			double forward = keys.isEmpty() ? 0 : keys.getLast().to.x;
			double scale = forward > 0 ? Mth.clamp((edge - aim.gap) / forward, 0, aim.stretch) : 1;
			return new Aimed((float) (Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG), scale);
		}

		public Vec3 at(float progress) {
			Vec3 from = Vec3.ZERO;
			float start = 0;
			for (Spot key : keys) {
				if (progress < key.at) return from.lerp(key.to, key.easing.apply((progress - start) / (key.at - start), Float.NaN));
				from = key.to;
				start = key.at;
			}
			return from;
		}

		public static Vec3 turned(Vec3 step, float heading) {
			return new Vec3(-step.z, step.y, step.x).yRot(-heading * Mth.DEG_TO_RAD);
		}

		public Vec3 push(float heading, float pitch) {
			return Vec3.directionFromRotation(body ? 0 : pitch, heading).scale(impulse.x).add(turned(new Vec3(0, impulse.y, impulse.z), heading));
		}

		public boolean moves(float progress) {
			return !keys.isEmpty() && progress < keys.getLast().at - 0.000002F;
		}

		public boolean floats(boolean onGround) {
			return reset && !onGround || keys.stream().anyMatch(key -> key.to.y != 0);
		}
	}

	// offset is forward, up, right from the eyes
	// height 0 is the attacker's height
	public record Area(Shape shape, float range, float angle, Vec3 size, Vec3 offset, float yaw, float height) {
		private static final float STEP = 0.5F;

		private Area toward(Area to, float t) {
			return new Area(shape, Mth.lerp(t, range, to.range), Mth.lerp(t, angle, to.angle), size.lerp(to.size, t),
				offset.lerp(to.offset, t), Mth.lerp(t, yaw, to.yaw),
				height == 0 || to.height == 0 ? t < 1 ? height : to.height : Mth.lerp(t, height, to.height));
		}

		public double tall(double attacker) {
			return height > 0 ? height : attacker;
		}

		public double reach() {
			return shape == Shape.BOX ? Math.hypot(size.x / 2, size.z) : range;
		}

		private int steps(Area to) {
			double turned = Math.abs(to.yaw - yaw) * Mth.DEG_TO_RAD * Math.max(reach(), to.reach());
			return Math.max(1, Mth.ceil((turned + offset.distanceTo(to.offset)) / STEP));
		}
	}

	public record Key(float at, Area area) {
	}

	public record Sweep(Area area, List<Key> keys) {
		public Area at(float progress) {
			if (keys.isEmpty()) return area;
			int next = 0;
			while (next < keys.size() && keys.get(next).at <= progress) next++;
			if (next == 0) return keys.getFirst().area;
			Key before = keys.get(next - 1);
			if (next == keys.size()) return before.area;
			Key after = keys.get(next);
			return before.area.toward(after.area, (progress - before.at) / (after.at - before.at));
		}

		public List<Area> path(float from, float to) {
			if (keys.size() < 2) return List.of(at(from));
			List<Area> stops = new ArrayList<>();
			for (Key key : keys) {
				if (key.at > from && key.at < to) stops.add(key.area);
			}
			stops.add(at(to));
			Area last = at(from);
			List<Area> path = new ArrayList<>(List.of(last));
			for (Area stop : stops) {
				int steps = last.steps(stop);
				for (int i = 1; i <= steps; i++) path.add(last.toward(stop, (float) i / steps));
				last = stop;
			}
			return path;
		}
	}

	public record Interrupt(float damage, int hitstun, @Nullable Sound sound, @Nullable ResourceLocation particle) {
	}

	// pierce 0 is no limit, spin is degrees per tick
	public record Thrown(float speed, float width, int pierce, boolean returns, boolean recall, float spin, float tilt) {
	}

	public record Hit(InteractionHand hand, Area area, List<Key> keys, float damage, float cleave, float knockback, int hitstun,
		boolean ignoreIframes, @Nullable Boolean crit, @Nullable Interrupt interrupt, float from, float to,
			@Nullable Sound sound, @Nullable ResourceLocation particle, @Nullable EffectFile effect, @Nullable Thrown thrown) {
		public static Hit plain(InteractionHand hand, float damage, float knockback, int hitstun, boolean ignoreIframes, @Nullable Boolean crit) {
			Area none = new Area(Shape.SPHERE, 0, 0, Vec3.ZERO, Vec3.ZERO, 0, 0);
			return new Hit(hand, none, List.of(), damage, 1, knockback, hitstun, ignoreIframes, crit, null, 0, 1, null, null, null, null);
		}

		public Hit with(float cleave, @Nullable Interrupt interrupt, @Nullable Sound sound, @Nullable ResourceLocation particle,
			@Nullable EffectFile effect) {
			return new Hit(hand, area, keys, damage, cleave, knockback, hitstun, ignoreIframes, crit, interrupt, from, to, sound, particle, effect, thrown);
		}

		public static Hit shape(InteractionHand hand, Area area, List<Key> keys, float from, float to, @Nullable Thrown thrown) {
			return new Hit(hand, area, keys, 1, 1, 1, 0, false, null, null, from, to, null, null, null, thrown);
		}

		public Sweep sweep() {
			return new Sweep(area, keys);
		}

		public Area at(float progress) {
			return sweep().at(progress);
		}

		public List<Area> path(float from, float to) {
			return sweep().path(from, to);
		}
	}

	public static double swingTicks(double attackSpeed) {
		return Math.min(20 / attackSpeed, MAX_LENGTH);
	}

	private Move() {
	}
}
