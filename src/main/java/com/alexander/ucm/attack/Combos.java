package com.alexander.ucm.attack;

import com.alexander.ucm.anim.AnimationWindow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public final class Combos {
	private static final int MAX_LISTED = 16;
	// attacks that all follow each other make far too many paths
	private static final int MAX_STEPS = 20_000;

	// longest first, only the ones that play the animation
	public static List<List<Attack>> through(Collection<Attack> attacks, Predicate<Attack> playable, ResourceLocation animation) {
		Set<Attack> linked = linked(attacks, attacks.stream().filter(attack -> playable.test(attack) && plays(attack, animation)).toList());
		return paths(linked, playable, path -> path.stream().anyMatch(attack -> plays(attack, animation)));
	}

	// every group of linked attacks gets its own cap, or one big group hides the rest
	public static List<List<Attack>> all(Collection<Attack> attacks, Predicate<Attack> playable) {
		List<List<Attack>> found = new ArrayList<>();
		Set<Attack> seen = new HashSet<>();
		for (Attack attack : attacks) {
			if (seen.contains(attack)) continue;
			Set<Attack> linked = linked(attacks, List.of(attack));
			seen.addAll(linked);
			found.addAll(paths(linked, playable, path -> true));
		}
		return found;
	}

	private static Set<Attack> linked(Collection<Attack> attacks, List<Attack> from) {
		Set<Attack> linked = new LinkedHashSet<>(from);
		while (linked.addAll(attacks.stream().filter(attack -> linked.stream().anyMatch(other -> follows(attack, other) || follows(other, attack))).toList())) ;
		return linked;
	}

	private static List<List<Attack>> paths(Set<Attack> linked, Predicate<Attack> playable, Predicate<List<Attack>> wanted) {
		Set<List<Attack>> paths = new LinkedHashSet<>();
		int[] steps = {MAX_STEPS};
		for (Attack attack : linked) {
			if (attack.after().isEmpty()) follow(linked, new ArrayList<>(List.of(attack)), playable, wanted, paths, steps);
		}
		return paths.stream()
			.sorted(Comparator.comparingInt((List<Attack> path) -> path.size()).reversed())
			.limit(MAX_LISTED)
			.toList();
	}

	// by ids, a reload makes new attacks that don't equal the old ones
	public static List<Attack> same(List<List<Attack>> choices, List<Attack> picked) {
		List<ResourceLocation> ids = picked.stream().map(Attack::id).toList();
		return choices.stream().filter(path -> path.stream().map(Attack::id).toList().equals(ids)).findFirst().orElse(List.of());
	}

	private static boolean plays(Attack attack, ResourceLocation animation) {
		return attack.animation() != null && attack.animation().animation().equals(animation);
	}

	private static boolean follows(Attack next, Attack attack) {
		return next.after().stream().anyMatch(after -> after.attack().equals(attack.id()));
	}

	private static void follow(Collection<Attack> attacks, List<Attack> path, Predicate<Attack> playable, Predicate<List<Attack>> wanted,
		Set<List<Attack>> paths, int[] steps) {
		boolean followed = false;
		for (Attack next : attacks) {
			if (path.contains(next) || !follows(next, path.getLast())) continue;
			if (steps[0]-- <= 0) return;
			followed = true;
			path.add(next);
			follow(attacks, path, playable, wanted, paths, steps);
			path.removeLast();
		}
		if (followed) return;
		List<Attack> found = path.stream().filter(playable).toList();
		if (found.size() > 1 && wanted.test(found)) paths.add(found);
	}

	// ticks until the next one takes over, or until the animation ends
	public static int ticks(Attack attack, @Nullable Attack next, List<AnimationWindow> windows, float length) {
		return ticks(attack, seconds(attack, next, windows, length));
	}

	public static int ticks(Attack attack, float seconds) {
		Attack.Play play = attack.animation();
		return Math.max(1, (int) Math.min(Mth.ceil(seconds * 20 / play.speed() - 0.001F), play.duration()));
	}

	// how far into its animation that is
	public static float seconds(Attack attack, @Nullable Attack next, List<AnimationWindow> windows, float length) {
		return next == null ? length : (float) next.after().stream()
			.filter(after -> after.attack().equals(attack.id()))
			.mapToDouble(after -> windows.stream().filter(window -> window.name().equals(after.window())).mapToDouble(AnimationWindow::from).min().orElse(length))
			.min().orElse(length);
	}

	// the game stops a still running attack with FADE first, one that ended by itself only fades with the next one
	public static int stopFade(Attack attack, Attack next, List<AnimationWindow> windows, float length) {
		int fadeIn = next.animation().fadeIn();
		return ticks(attack, next, windows, length) < ticks(attack, null, windows, length) ? Math.min(PlayerAttacks.FADE, fadeIn) : fadeIn;
	}

	private Combos() {
	}
}
