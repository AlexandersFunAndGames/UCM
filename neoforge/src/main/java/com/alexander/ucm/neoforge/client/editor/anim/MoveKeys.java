package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.move.Move;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

final class MoveKeys {
	static final List<Easing> EASINGS = Arrays.stream(Easing.values()).filter(easing -> easing != Easing.STEP && easing != Easing.CATMULLROM).toList();

	private final AnimationScreen screen;
	@Nullable
	private Float held;

	MoveKeys(AnimationScreen screen) {
		this.screen = screen;
	}

	private Band band() {
		return screen.bands().stream().filter(band -> band.phase() == screen.movePhase()).findFirst().orElseThrow();
	}

	int under(float time) {
		int phase = Math.max(0, screen.flight().phase(time * 20));
		return screen.bands().stream().filter(band -> band.phase() == phase - 1 && band.phase() >= 0 && Math.abs(band.to() - time) < 0.0005F
			&& screen.attack().spots(band.phase()).stream().anyMatch(key -> Math.abs(band.time(key.at()) - time) < 0.0005F)).findFirst().map(Band::phase).orElse(phase);
	}

	List<Move.Spot> list() {
		return screen.attack().spots(screen.movePhase());
	}

	private int ticks() {
		return Math.max(1, Math.round((band().full() - band().from()) * 20));
	}

	float at() {
		if (held != null) return held;
		int ticks = ticks();
		float now = band().progress(screen.time()) * ticks;
		Move.Spot close = list().stream().min(Comparator.comparingDouble(key -> Math.abs(key.at() * ticks - now))).filter(key -> Math.abs(key.at() * ticks - now) < 0.49F).orElse(null);
		if (close != null) return close.at();
		int tick = Math.round(now);
		if (tick == 0) return list().isEmpty() ? 1F / ticks : list().getFirst().at();
		return (float) tick / ticks;
	}

	int tick() {
		return Math.round(at() * ticks());
	}

	@Nullable
	Move.Spot current() {
		return near(list(), at());
	}

	boolean onKey() {
		Move.Spot current = current();
		return current != null && Math.abs(band().time(current.at()) - screen.time()) < 0.026F;
	}

	@Nullable
	private Move.Spot near(List<Move.Spot> keys, float at) {
		return keys.stream().filter(key -> Math.abs(key.at() - at) * ticks() < 0.1F).findFirst().orElse(null);
	}

	Vec3 shown() {
		return screen.attack().move().phases().get(screen.movePhase()).movement().at(at());
	}

	void set(Vec3 to) {
		screen.play(false);
		float at = at();
		if (screen.press.isDown()) held = at;
		Move.Spot old = current();
		put(list(), new Move.Spot(at, to, old == null ? Easing.LINEAR : old.easing()));
	}

	void ease(Easing easing) {
		Move.Spot old = current();
		if (old != null) put(list(), new Move.Spot(old.at(), old.to(), easing));
	}

	void add() {
		screen.play(false);
		if (!list().isEmpty()) {
			if (current() == null) set(shown());
			return;
		}
		int phase = screen.movePhase(), start = screen.flight().starts()[phase];
		List<Move.Spot> keys = new ArrayList<>();
		screen.flight().corners(phase).forEach(tick -> keys.add(new Move.Spot((float) tick / ticks(), offset(start, tick), Easing.LINEAR)));
		int tick = Math.min(tick(), screen.flight().starts()[phase + 1] - start);
		put(keys, new Move.Spot((float) tick / ticks(), offset(start, tick), Easing.LINEAR));
	}

	private Vec3 offset(int start, int tick) {
		return screen.flight().spots().get(start + tick).subtract(screen.flight().spots().get(start));
	}

	void delete() {
		Move.Spot old = current();
		if (old == null) return;
		List<Move.Spot> keys = new ArrayList<>(list());
		keys.remove(old);
		write(keys, old.at());
	}

	void release() {
		held = null;
	}

	List<Float> times() {
		return screen.bands().stream().flatMap(band -> Stream.concat(Stream.of(band.from()), band.phase() < 0 ? Stream.empty() : screen.attack().spots(band.phase()).stream().map(key -> band.time(key.at())).filter(time -> time <= band.to()))).toList();
	}

	boolean retime(float from, float to) {
		Move.Spot old = near(list(), from);
		if (old == null || to <= 0 || near(list(), to) != null) return false;
		List<Move.Spot> keys = new ArrayList<>(list());
		keys.remove(old);
		return put(keys, new Move.Spot(to, old.to(), old.easing()));
	}

	private boolean put(List<Move.Spot> keys, Move.Spot key) {
		List<Move.Spot> changed = new ArrayList<>(keys);
		changed.remove(near(changed, key.at()));
		changed.add(key);
		changed.sort(Comparator.comparingDouble(Move.Spot::at));
		return write(changed, key.at());
	}

	private boolean write(List<Move.Spot> keys, float at) {
		screen.play(false);
		int phase = screen.movePhase();
		if (!screen.changeMove(() -> screen.attack().path(phase, keys))) return false;
		go(phase, at);
		return true;
	}

	void go(int phase, float at) {
		screen.pickPhase(phase);
		screen.scrub(Math.min(band().time(at), band().to()));
		screen.pickPhase(phase);
	}
}
