package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

final class BoneKeys {
	@Nullable
	private static Map<Clip.Track, JsonElement> pose;
	private static Map<Clip.Key, JsonObject> copied = Map.of();
	@Nullable
	private static Rows.Copied row;

	private final AnimationScreen screen;
	@Nullable
	private Set<Clip.Key> several;
	@Nullable
	private String wholeBone;

	BoneKeys(AnimationScreen screen) {
		this.screen = screen;
	}

	boolean several() {
		return several != null && !several.isEmpty();
	}

	boolean has(Clip.Key key) {
		if (several != null) return several.contains(key);
		if (Math.abs(key.time() - screen.time()) >= Clip.SAME_TIME) return false;
		String bone = key.track().bone();
		boolean own = bone.equals(screen.bone()) && (bone.equals(wholeBone) || key.track().kind() == screen.kind());
		boolean here = own || screen.kind() != Kind.SCALE && screen.hinges.moves(screen.bone(), key.track());
		return here && screen.rows.picked() == null;
	}

	List<Clip.Key> picked() {
		if (several != null) return List.copyOf(several);
		return screen.clip() == null ? List.of() : screen.clip().keys().stream().filter(this::has).toList();
	}

	List<Clip.Key> together(List<Clip.Key> keys) {
		List<String> turned = keys.stream().filter(key -> screen.hinges.moves(key.track().bone(), key.track()))
			.map(key -> key.track().bone()).distinct().toList();
		if (turned.isEmpty()) return keys;
		float time = keys.getFirst().time();
		return screen.clip().keys().stream()
			.filter(key -> keys.contains(key) || Math.abs(key.time() - time) < Clip.SAME_TIME && turned.stream().anyMatch(bone -> screen.hinges.moves(bone, key.track())))
			.toList();
	}

	void set(Collection<Clip.Key> keys) {
		clear();
		several = new HashSet<>(keys);
	}

	void clear() {
		several = null;
		screen.rows.unpick();
	}

	void scrubbed() {
		if (!several()) several = null;
	}

	void row(@Nullable String whole) {
		wholeBone = whole;
		clear();
	}

	boolean toggle(List<Clip.Key> keys) {
		Set<Clip.Key> next = new HashSet<>(picked());
		boolean on = next.addAll(keys);
		if (!on) keys.forEach(next::remove);
		set(next);
		return on;
	}

	void all() {
		if (screen.clip() == null) return;
		set(screen.clip().keys());
		screen.refreshValues();
	}

	void prune() {
		if (screen.clip() == null) clear();
		if (!several()) return;
		Set<Clip.Key> before = several.stream().map(Clip.Key::rounded).collect(Collectors.toSet());
		List<Clip.Key> left = screen.clip().keys().stream().filter(key -> before.contains(key.rounded())).toList();
		if (left.isEmpty()) clear();
		else set(left);
	}

	void delete() {
		screen.rows.unpick();
		screen.changed(() -> screen.clip().delete(picked()));
	}

	List<Kind> missing(@Nullable Kind kind) {
		Clip clip = screen.clip();
		String bone = screen.bone();
		List<Kind> keyed = clip.tracks().stream().filter(track -> track.bone().equals(bone)).map(Clip.Track::kind).toList();
		List<Kind> wanted = kind != null ? List.of(kind) : keyed.isEmpty() ? List.of(screen.kind()) : keyed;
		return wanted.stream()
			.filter(of -> Float.isNaN(clip.keyAt(bone, of, screen.time()))).toList();
	}

	void add(@Nullable Kind kind) {
		List<Kind> missing = missing(kind);
		screen.changed(() -> {
			for (Kind of : missing) {
				float[] value = screen.clip().value(screen.bone(), of, screen.time());
				screen.hinges.set(of, value[0], value[1], value[2]);
			}
		});
	}

	void reset() {
		screen.play(false);
		screen.rows.unpick();
		boolean whole = screen.bone().equals(wholeBone);
		List<Clip.Key> scales = picked().stream().filter(key -> key.track().kind() == Kind.SCALE).toList();
		if (several() || !screen.hinges.reset(whole)) screen.changed(() -> screen.clip().reset(picked()));
		else if (!scales.isEmpty()) screen.changed(() -> screen.clip().reset(scales));
	}

	void ease(Easing easing) {
		screen.changed(() -> screen.clip().easing(eased(), easing));
	}

	List<Clip.Key> eased() {
		Map<Clip.Track, Float> first = new HashMap<>();
		return picked().stream()
			.filter(key -> first.computeIfAbsent(key.track(), track -> screen.clip().times(track.bone(), track.kind()).getFirst()) < key.time())
			.toList();
	}

	@Nullable
	Easing easing(List<Clip.Key> eased) {
		Clip clip = screen.clip();
		if (clip == null || eased.isEmpty()) return Easing.LINEAR;
		List<Easing> easings = eased.stream().map(key -> clip.easing(key.track().bone(), key.track().kind(), key.time())).distinct().limit(2).toList();
		return easings.size() == 1 ? easings.getFirst() : null;
	}

	void copy() {
		Rows.Row picked = screen.rows.picked();
		if (picked != null) {
			row = screen.rows.get().copied(picked.spot());
			pose = null;
			copied = Map.of();
			screen.say(Component.translatable("ucm.animator.rows.copied", RowLanes.name(screen, picked)));
			return;
		}
		List<Clip.Key> keys = picked();
		if (keys.isEmpty()) {
			screen.say(Component.translatable("ucm.animator.keys.none"));
			return;
		}
		copied = screen.clip().copyKeys(keys);
		pose = null;
		row = null;
		screen.say(Component.translatable("ucm.animator.keys.copied", keys.size()));
	}

	void cut() {
		boolean entry = screen.rows.picked() != null;
		copy();
		if (entry) screen.rows.delete();
		else if (!picked().isEmpty()) delete();
	}

	void copyPose() {
		if (screen.clip() == null) return;
		pose = screen.clip().pose(screen.time());
		copied = Map.of();
		row = null;
		screen.say(Component.translatable("ucm.animator.pose.copied"));
	}

	boolean copiedRow() {
		return row != null;
	}

	boolean canPaste() {
		return screen.clip() != null && (pose != null || row != null || !copied.isEmpty());
	}

	void paste(@Nullable String bone) {
		if (!canPaste()) return;
		if (row != null) {
			screen.rows.paste(row);
			return;
		}
		Collection<String> bones = screen.preview().bones();
		Set<String> leftOut = new HashSet<>();
		Map<Clip.Track, JsonElement> posed = pose == null ? null : screen.clip().fitting(pose, Clip.Track::bone, bones, leftOut);
		Map<Clip.Key, JsonObject> keys = screen.clip().fitting(Clip.retargeted(copied, "".equals(bone) ? null : bone),
			key -> key.track().bone(), bones, leftOut);
		// a pose with no bone of this model would only put everything at rest
		if (!keys.isEmpty() || posed != null && (!posed.isEmpty() || leftOut.isEmpty())) {
			screen.play(false);
			screen.changed(() -> {
				clear();
				if (posed != null) screen.clip().paste(posed, screen.time());
				else set(screen.clip().pasteKeys(keys, null, screen.time()));
			});
		}
		if (!leftOut.isEmpty()) screen.say(Component.translatable("ucm.animator.paste.left_out", leftOut.size()));
	}

	void mirror() {
		List<Clip.Key> keys = picked();
		if (keys.isEmpty()) return;
		screen.play(false);
		int[] formulas = {0};
		screen.changed(() -> {
			Clip.Mirrored mirrored = screen.clip().mirror(keys, screen.preview().bones());
			set(mirrored.keys());
			formulas[0] = mirrored.formulas();
		});
		// changed clears the message
		warn(formulas[0]);
	}

	void mirrorPose() {
		if (screen.clip() == null) return;
		screen.play(false);
		int[] formulas = {0};
		screen.changed(() -> {
			clear();
			formulas[0] = screen.clip().mirrorPose(screen.time(), screen.preview().bones(), ModelAnimator.ITEMS);
		});
		warn(formulas[0]);
	}

	private void warn(int formulas) {
		if (formulas > 0) screen.say(Component.translatable("ucm.animator.mirror.formulas", formulas));
	}

	final class Drag {
		private final List<Float> from;
		private final float grabbed, first, last;
		private List<Clip.Key> keys;
		private List<Float> times;
		private float at;

		Drag(List<Clip.Key> keys, float grabbed) {
			this.keys = keys;
			this.grabbed = grabbed;
			at = grabbed;
			from = keys.stream().map(Clip.Key::time).toList();
			times = from;
			first = from.stream().min(Float::compare).orElse(grabbed);
			last = from.stream().max(Float::compare).orElse(grabbed);
		}

		// where the grabbed key is now
		float at() {
			return at;
		}

		boolean moved() {
			return times != from;
		}

		// in the order they were given, at their new times
		List<Clip.Key> keys() {
			return keys;
		}

		void move(float to) {
			float by = Mth.clamp(to - grabbed, -first, Math.max(0, screen.length() - last));
			go(from.stream().map(time -> time + by).toList(), grabbed + by);
		}

		void stretch(float to) {
			if (last - first < Clip.SAME_TIME) {
				move(to);
				return;
			}
			float fixed = grabbed - first < last - grabbed ? last : first;
			float room = (fixed == first ? screen.length() - first : last) / (last - first);
			float by = Mth.clamp((to - fixed) / (grabbed - fixed), 0, room);
			go(from.stream().map(time -> fixed + (time - fixed) * by).toList(), fixed + (grabbed - fixed) * by);
		}

		private void go(List<Float> to, float playhead) {
			if (keys.isEmpty() || to.equals(times)) return;
			screen.changed(() -> {
				List<Clip.Key> moved = screen.clip().move(keys, to);
				if (moved.isEmpty()) return;
				keys = moved;
				times = to;
				at = playhead;
				if (several()) set(moved);
				screen.scrub(playhead);
			});
		}
	}
}
