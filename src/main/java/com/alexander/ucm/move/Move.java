package com.alexander.ucm.move;

import com.alexander.ucm.anim.Easing;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.StringUtils;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public record Move(ResourceLocation id, List<Phase> phases, int cooldown, int length, boolean earlyClicks, @Nullable Component name) {
	public static final int ATTACK_SPEED = -1;
	private static final int MAX_LENGTH = 1200;

	public enum Shape {
		ARC, BOX, SPHERE, BLADE, THROWN
	}

	public enum Trigger {
		CLICK, HOLD, RELEASE, USE, KEY_1, KEY_2, KEY_3, KEY_4, HIT, LAND
	}

	public record Phase(String name, float duration, @Nullable ResourceLocation animation, @Nullable ResourceLocation firstPerson, boolean model, @Nullable Movement movement, List<Hit> hits, boolean combo, boolean carry, boolean land, boolean hitAgain,
		@Nullable ResourceLocation startScript, @Nullable ResourceLocation tickScript, @Nullable ResourceLocation hitScript, @Nullable Sound sound, List<Branch> branches) {
		@Nullable
		public ResourceLocation played() {
			return animation != null ? animation : firstPerson;
		}
	}

	public record Branch(Trigger on, @Nullable ResourceLocation move, float after, float before, Conditions conditions) {
	}

	public record Conditions(@Nullable Boolean ground, @Nullable Boolean sprinting, @Nullable Boolean sneaking, @Nullable Boolean falling, int held, int recentHits, int within) {
		public static final Conditions NONE = new Conditions(null, null, null, null, 0, 0, 100);
	}

	public record Sound(Holder<SoundEvent> event, float volume, float pitch) {
		public void play(Player player) {
			player.level().playSound(player, player.getX(), player.getY(), player.getZ(), event, player.getSoundSource(), volume, pitch);
		}
	}

	public record Spot(float at, Vec3 to, Easing easing) {
	}

	public record Movement(Vec3 impulse, List<Spot> keys, boolean reset, boolean body, float input, boolean turn) {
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
			return !onGround || keys.stream().anyMatch(key -> key.to.y != 0);
		}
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

	public record Interrupt(float damage, int hitstun, @Nullable Sound sound, @Nullable ResourceLocation particle, int freeze, float shake) {
	}

	public record Thrown(float speed, float width, int pierce, boolean returns, boolean recall, float spin, float tilt) {
	}

	public record Hit(InteractionHand hand, Area area, List<Key> keys, float damage, float cleave, float knockback, int hitstun, boolean ignoreIframes, @Nullable Boolean crit, @Nullable Interrupt interrupt,
		float after, float before, float from, float to, @Nullable Sound sound, @Nullable ResourceLocation particle, int freeze, float shake, @Nullable Thrown thrown) {
		public static Hit plain(InteractionHand hand, float damage, float knockback, int hitstun, boolean ignoreIframes, @Nullable Boolean crit) {
			Area none = new Area(Shape.SPHERE, 0, 0, Vec3.ZERO, Vec3.ZERO, 0);
			return new Hit(hand, none, List.of(), damage, 1, knockback, hitstun, ignoreIframes, crit, null, 0, 1, 0, 1, null, null, 0, 0, null);
		}

		public Hit with(float cleave, @Nullable Interrupt interrupt, @Nullable Sound sound, @Nullable ResourceLocation particle) {
			return new Hit(hand, area, keys, damage, cleave, knockback, hitstun, ignoreIframes, crit, interrupt, after, before, from, to, sound, particle, freeze, shake, thrown);
		}

		public static Hit shape(InteractionHand hand, Area area, List<Key> keys, float from, float to, @Nullable Thrown thrown) {
			return new Hit(hand, area, keys, 1, 1, 1, 0, false, null, null, 0, 1, from, to, null, null, 0, 0, thrown);
		}

		public boolean active(float since, float until) {
			return after <= until && before >= since;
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

	public Component title() {
		return name != null ? name : Component.literal(readable(id));
	}

	public static String readable(ResourceLocation id) {
		return StringUtils.capitalize(id.getPath().substring(id.getPath().lastIndexOf('/') + 1).replace('_', ' '));
	}

	public int swing(int phase) {
		for (int i = phase; i >= 0; i--) {
			if (phases.get(i).played() != null) return phases.get(i).animation() != null ? i : -1;
		}
		return -1;
	}

	public InteractionHand hand() {
		List<Hit> hits = phases.stream().flatMap(phase -> phase.hits().stream()).toList();
		return !hits.isEmpty() && hits.stream().allMatch(hit -> hit.hand() == InteractionHand.OFF_HAND) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
	}

	public boolean lands() {
		return phases.stream().anyMatch(Phase::land);
	}

	public boolean carries(int phase) {
		return phases.stream().skip(phase).anyMatch(Phase::carry);
	}

	public int round(int phase) {
		int round = 0;
		boolean fresh = phases.get(phase).hitAgain();
		for (int i = phase - 1; i >= 0; i--) {
			fresh |= phases.get(i).carry();
			if (fresh && !phases.get(i).hits().isEmpty()) round++;
			fresh |= phases.get(i).hitAgain();
		}
		return round;
	}

	public double scaledLength(double attackSpeed) {
		return length == ATTACK_SPEED ? swingTicks(attackSpeed) : length;
	}

	public static double swingTicks(double attackSpeed) {
		return Math.min(20 / attackSpeed, MAX_LENGTH);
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
