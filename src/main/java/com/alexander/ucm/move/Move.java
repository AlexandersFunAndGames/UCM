package com.alexander.ucm.move;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public record Move(ResourceLocation id, List<Phase> phases, int cooldown, int length) {
	public static final int ATTACK_SPEED = -1;
	private static final int MAX_LENGTH = 1200;

	public enum Shape {
		ARC, BOX, SPHERE, BLADE
	}

	public record Phase(String name, float duration, @Nullable ResourceLocation animation, @Nullable ResourceLocation firstPerson, boolean model, @Nullable Movement movement, @Nullable Hit hit, boolean combo, boolean carry, boolean land,
		@Nullable ResourceLocation startScript, @Nullable ResourceLocation tickScript, @Nullable ResourceLocation hitScript, @Nullable Sound sound) {
		@Nullable
		public ResourceLocation played() {
			return animation != null ? animation : firstPerson;
		}
	}

	public record Sound(Holder<SoundEvent> event, float volume, float pitch) {
		public void play(Player player) {
			player.level().playSound(player, player.getX(), player.getY(), player.getZ(), event, player.getSoundSource(), volume, pitch);
		}
	}

	public record Movement(Vec3 impulse, boolean reset, boolean body, float input, boolean turn) {
	}

	public record Area(Shape shape, float range, float angle, Vec3 size, Vec3 offset, float yaw) {
		private static final float STEP = 0.5F;

		private Area toward(Area to, float t) {
			return new Area(shape, Mth.lerp(t, range, to.range), Mth.lerp(t, angle, to.angle), size.lerp(to.size, t), offset.lerp(to.offset, t), Mth.lerp(t, yaw, to.yaw));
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

	public record Hit(Area area, List<Key> keys, float damage, float cleave, float knockback, int hitstun, boolean ignoreIframes, boolean crit) {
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

	public int swing(int phase) {
		for (int i = phase; i >= 0; i--) {
			if (phases.get(i).played() != null) return phases.get(i).animation() != null ? i : -1;
		}
		return -1;
	}

	public boolean lands() {
		return phases.stream().anyMatch(Phase::land);
	}

	public boolean carries(int phase) {
		return phases.stream().skip(phase).anyMatch(Phase::carry);
	}

	public int round(int phase) {
		int round = 0;
		boolean carried = false;
		for (int i = phase - 1; i >= 0; i--) {
			carried |= phases.get(i).carry();
			if (carried && phases.get(i).hit() != null) round++;
		}
		return round;
	}

	public double peak(double attackSpeed) {
		int[] ticks = durations(attackSpeed);
		double peak = 0, y = 0, speed = 0;
		for (int i = 0; i < ticks.length; i++) {
			Movement movement = phases.get(i).movement();
			if (movement != null) speed = (movement.reset() ? 0 : speed) + movement.impulse().y;
			for (int tick = 0; tick < ticks[i]; tick++) {
				y = Math.max(0, y + speed);
				peak = Math.max(peak, y);
				speed = y == 0 ? 0 : (speed - 0.08) * 0.98;
			}
		}
		return peak;
	}

	public double scaledLength(double attackSpeed) {
		return length == ATTACK_SPEED ? Math.min(20 / attackSpeed, MAX_LENGTH) : length;
	}

	public int[] durations(double attackSpeed) {
		int[] ticks = new int[phases.size()];
		if (length == 0) {
			for (int i = 0; i < ticks.length; i++) ticks[i] = (int) phases.get(i).duration();
			return ticks;
		}
		float[] weights = new float[ticks.length];
		for (int i = 0; i < ticks.length; i++) weights[i] = phases.get(i).duration();
		return scaled(weights, scaledLength(attackSpeed));
	}

	public static int[] scaled(float[] weights, double total) {
		int[] ticks = new int[weights.length];
		double all = 0;
		for (float weight : weights) all += weight;
		double sum = 0;
		int used = 0;
		for (int i = 0; i < ticks.length; i++) {
			sum += weights[i];
			ticks[i] = Math.max(1, (int) Math.round(sum / all * total) - used);
			used += ticks[i];
		}
		return ticks;
	}
}
