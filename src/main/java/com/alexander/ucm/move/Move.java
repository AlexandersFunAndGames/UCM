package com.alexander.ucm.move;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

public record Move(ResourceLocation id, List<Phase> phases, int cooldown, int length) {
	public static final int ATTACK_SPEED = -1;
	private static final int MAX_LENGTH = 1200;

	public enum Shape {
		ARC, BOX, SPHERE
	}

	public record Phase(String name, float duration, @Nullable ResourceLocation animation, @Nullable ResourceLocation firstPerson, boolean model, @Nullable Movement movement, @Nullable Hit hit, boolean combo,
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

	// impulse is forward, up, right in blocks per tick
	public record Movement(Vec3 impulse, boolean body, float input, boolean turn) {
	}

	public record Hit(Shape shape, float range, float angle, Vec3 size, float damage, float knockback, int hitstun, boolean ignoreIframes, boolean crit) {
	}

	public int[] durations(double attackSpeed) {
		int[] ticks = new int[phases.size()];
		if (length == 0) {
			for (int i = 0; i < ticks.length; i++) ticks[i] = (int) phases.get(i).duration();
			return ticks;
		}
		double total = length == ATTACK_SPEED ? Math.min(20 / attackSpeed, MAX_LENGTH) : length;
		double weights = 0;
		for (Phase phase : phases) weights += phase.duration();
		double sum = 0;
		int used = 0;
		for (int i = 0; i < ticks.length; i++) {
			sum += phases.get(i).duration();
			ticks[i] = Math.max(1, (int) Math.round(sum / weights * total) - used);
			used += ticks[i];
		}
		return ticks;
	}
}
