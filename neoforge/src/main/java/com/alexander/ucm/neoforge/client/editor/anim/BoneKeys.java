package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.Clip;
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

	private final AnimationScreen screen;
	private final Set<Clip.Key> several = new HashSet<>();
	@Nullable
	private String wholeBone;

	BoneKeys(AnimationScreen screen) {
		this.screen = screen;
	}

	boolean several() {
		return !several.isEmpty();
	}

	boolean has(Clip.Key key) {
		if (several()) return several.contains(key);
		if (Math.abs(key.time() - screen.time()) >= Clip.SAME_TIME) return false;
		String bone = key.track().bone();
		boolean here = bone.equals(screen.bone()) && (bone.equals(wholeBone) || key.track().kind() == screen.kind()) || screen.kind() != Kind.SCALE && screen.hinges.moves(screen.bone(), key.track());
		return here && screen.rows.picked() == null;
	}

	List<Clip.Key> picked() {
		if (several()) return List.copyOf(several);
		return screen.clip() == null ? List.of() : screen.clip().keys().stream().filter(this::has).toList();
	}

	List<Clip.Key> together(List<Clip.Key> keys) {
		List<String> turned = keys.stream().filter(key -> screen.hinges.moves(key.track().bone(), key.track())).map(key -> key.track().bone()).distinct().toList();
		if (turned.isEmpty()) return keys;
		float time = keys.getFirst().time();
		return screen.clip().keys().stream().filter(key -> keys.contains(key) || Math.abs(key.time() - time) < Clip.SAME_TIME && turned.stream().anyMatch(bone -> screen.hinges.moves(bone, key.track()))).toList();
	}

	void set(Collection<Clip.Key> keys) {
		clear();
		several.addAll(keys);
	}

	void clear() {
		several.clear();
		screen.rows.unpick();
	}

	void row(@Nullable String whole) {
		wholeBone = whole;
		clear();
	}

	boolean toggle(List<Clip.Key> keys) {
		Set<Clip.Key> now = new HashSet<>(picked());
		boolean on = now.addAll(keys);
		if (!on) keys.forEach(now::remove);
		set(now);
		return on;
	}

	void all() {
		if (screen.clip() == null || screen.onAttack()) return;
		set(screen.clip().keys());
		screen.refreshValues();
	}

	void prune() {
		if (screen.clip() == null) clear();
		if (!several()) return;
		Set<Clip.Key> before = several.stream().map(Clip.Key::rounded).collect(Collectors.toSet());
		set(screen.clip().keys().stream().filter(key -> before.contains(key.rounded())).toList());
	}

	void delete() {
		screen.rows.unpick();
		screen.changed(() -> screen.clip().delete(picked()));
	}

	List<Kind> missing(@Nullable Kind kind) {
		Clip clip = screen.clip();
		String bone = screen.bone();
		List<Kind> keyed = clip.tracks().stream().filter(track -> track.bone().equals(bone)).map(Clip.Track::kind).toList();
		return (kind != null ? List.of(kind) : keyed.isEmpty() ? List.of(screen.kind()) : keyed).stream()
			.filter(of -> clip.editable(bone, of) && Float.isNaN(clip.keyAt(bone, of, screen.time()))).toList();
	}

	void add(@Nullable Kind kind) {
		List<Kind> missing = missing(kind);
		screen.changed(() -> {
			for (Kind of : missing) {
				float[] now = screen.clip().value(screen.bone(), of, screen.time());
				screen.hinges.set(of, now[0], now[1], now[2]);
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
		return picked().stream().filter(key -> first.computeIfAbsent(key.track(), track -> screen.clip().times(track.bone(), track.kind()).getFirst()) < key.time()).toList();
	}

	@Nullable
	Easing easing(List<Clip.Key> eased) {
		Clip clip = screen.clip();
		if (clip == null || eased.isEmpty()) return Easing.LINEAR;
		List<Easing> easings = eased.stream().map(key -> clip.easing(key.track().bone(), key.track().kind(), key.time())).distinct().limit(2).toList();
		return easings.size() == 1 ? easings.getFirst() : null;
	}

	void copy() {
		if (screen.onAttack()) return;
		List<Clip.Key> keys = picked();
		if (keys.isEmpty()) {
			screen.say(Component.translatable("ucm.animator.keys.none"));
			return;
		}
		copied = screen.clip().copyKeys(keys);
		pose = null;
		screen.say(Component.translatable("ucm.animator.keys.copied", keys.size()));
	}

	void copyPose() {
		if (screen.clip() == null) return;
		screen.tab(Tab.BONES);
		pose = screen.clip().pose(screen.time());
		copied = Map.of();
		screen.say(Component.translatable("ucm.animator.pose.copied"));
	}

	boolean canPaste() {
		return screen.clip() != null && (pose != null || !copied.isEmpty());
	}

	void paste(@Nullable String bone) {
		if (!canPaste()) return;
		screen.play(false);
		boolean single = bone != null && copied.keySet().stream().map(key -> key.track().bone()).distinct().count() == 1;
		Map<Clip.Key, JsonObject> keys = !single ? copied : copied.entrySet().stream()
			.collect(Collectors.toMap(entry -> new Clip.Key(new Clip.Track(bone, entry.getKey().track().kind()), entry.getKey().time()), Map.Entry::getValue));
		screen.changed(() -> {
			clear();
			if (pose != null) screen.clip().paste(pose, screen.time());
			else set(screen.clip().pasteKeys(keys, screen.time()));
		});
	}

	final class Drag {
		private final List<Float> from;
		private final float grabbed, first, last;
		private List<Clip.Key> keys;
		private List<Float> now;

		Drag(List<Clip.Key> keys, float grabbed) {
			this.keys = keys;
			this.grabbed = grabbed;
			from = keys.stream().map(Clip.Key::time).toList();
			now = from;
			first = from.stream().min(Float::compare).orElse(grabbed);
			last = from.stream().max(Float::compare).orElse(grabbed);
		}

		boolean moved() {
			return now != from;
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
			if (keys.isEmpty() || to.equals(now)) return;
			screen.changed(() -> {
				List<Clip.Key> there = screen.clip().move(keys, to);
				if (there.isEmpty()) return;
				keys = there;
				now = to;
				if (several()) set(there);
				screen.scrub(playhead);
			});
		}
	}
}
