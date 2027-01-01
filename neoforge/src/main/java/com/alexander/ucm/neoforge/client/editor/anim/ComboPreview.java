package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.Attacks;
import com.alexander.ucm.attack.Combos;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Walk;
import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.alexander.ucm.neoforge.client.move.ClientAttacks;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

final class ComboPreview {
	final UIElement row = new UIElement();
	final Label name = new Label();
	private final AnimationScreen screen;
	private final Dropdown<List<Attack>> picker = new Dropdown<>();
	private List<List<Attack>> choices = List.of();
	private List<Attack> combo = List.of();
	// game seconds since the first attack started
	private float time;
	private float heard;
	// only the open animation shows while it's being edited
	private boolean editing;
	@Nullable
	private List<Step> steps;
	private int built, changes;
	private boolean stayed, skipped;
	@Nullable
	private Attacks searched;
	@Nullable
	private ResourceLocation searchedFor;
	private List<Attack> searchedPlayable = List.of();

	// ticks since the first attack started
	record Step(Attack attack, Act act, int stopFade) {
		float local(float time) {
			return Math.clamp(act.walk().reached(act.played(time * 20)), 0, act.animation().length());
		}
	}

	ComboPreview(AnimationScreen screen) {
		this.screen = screen;
		picker.setCandidateUIProvider(path -> new Label().setText(title(path)));
		picker.setOnValueChanged(this::pick);
		picker.layout(l -> l.flexShrink(1).minWidth(0)).setId("combo");
		row.layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(2).flexShrink(1).minWidth(0))
			.style(s -> s.tooltips(Component.translatable("ucm.animator.combo.tooltip")));
		row.addChildren(new Label().setText("ucm.animator.combo").textStyle(s -> s.adaptiveWidth(true)), picker).setDisplay(false);
		name.textStyle(s -> s.adaptiveWidth(true)).setAllowHitTest(false).style(s -> s.zIndex(1))
			.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).bottom(12)).setDisplay(false);
	}

	static Component title(List<Attack> path) {
		if (path == null || path.isEmpty()) return Component.translatable("ucm.animator.combo.off");
		return ComponentUtils.formatList(path, Component.literal(" > "), ComboPreview::attackName);
	}

	private static Component attackName(Attack attack) {
		return attack.name() != null ? attack.name() : Component.literal(attack.id().getPath());
	}

	void refresh() {
		steps = null;
		Entry open = screen.entry();
		if (screen.mob() != null || open == null) {
			searched = null;
			offer(List.of());
			return;
		}
		Attacks attacks = ClientAttacks.attacks();
		List<Attack> playable = attacks.attacks().values().stream().filter(this::playable).toList();
		if (attacks == searched && open.id().equals(searchedFor) && playable.equals(searchedPlayable)) return;
		searched = attacks;
		searchedFor = open.id();
		searchedPlayable = playable;
		offer(Combos.through(attacks.attacks().values(), this::playable, open.id()));
	}

	private void offer(List<List<Attack>> found) {
		if (!found.equals(choices)) {
			choices = found;
			List<Attack> kept = Combos.same(found, combo);
			if (kept.isEmpty()) stop();
			else combo = kept;
			picker.setCandidates(Stream.concat(Stream.of(List.<Attack>of()), found.stream()).toList());
			picker.setSelected(combo, false);
			fit();
			// room for the list padding and scrollbar
			int longest = found.stream().mapToInt(path -> Minecraft.getInstance().font.width(title(path))).max().orElse(0) + 20;
			picker.listWidth = Math.min(longest, 300);
		}
		row.setDisplay(!found.isEmpty());
	}

	private boolean playable(Attack attack) {
		return attack.animation() != null && screen.drafts.canOpen(attack.animation().animation());
	}

	boolean active() {
		return !combo.isEmpty();
	}

	boolean shows() {
		return active() && !editing;
	}

	// another attack's pose is on screen, or still fading out
	boolean elsewhere() {
		if (!shows()) return false;
		List<Step> steps = steps();
		int current = current(steps);
		Step step = steps.get(current);
		return !isOpen(step) || current > 0 && time * 20 < step.act.start() + step.attack.animation().fadeIn();
	}

	private boolean isOpen(Step step) {
		return step.act.animation().id().equals(screen.entry().id());
	}

	float seconds() {
		return time;
	}

	void edit() {
		if (!active()) return;
		if (elsewhere()) screen.playback.hush();
		editing = true;
		name.setDisplay(false);
	}

	private void pick(List<Attack> path) {
		screen.play(false);
		screen.playback.hush();
		screen.playback.frozen = 0;
		combo = path;
		fit();
		steps = null;
		editing = false;
		screen.thirdPerson.effects.reset();
		rewind();
		// rows of the others have the sounds and unsaved windows
		for (Step step : steps()) screen.drafts.openRows(screen.drafts.clip(step.act.animation().id()));
		name.setDisplay(active());
		if (active()) {
			show();
			screen.playback.follow();
		}
		screen.refreshNumbers();
	}

	void stop() {
		if (!active()) return;
		combo = List.of();
		steps = null;
		editing = false;
		picker.setSelected(combo, false);
		fit();
		name.setDisplay(false);
	}

	// as wide as its text, plus the arrow and padding
	private void fit() {
		int width = Math.clamp(Minecraft.getInstance().font.width(title(combo)) + 24, 60, 200);
		picker.layout(l -> l.width(width));
	}

	void restart() {
		editing = false;
		name.setDisplay(true);
		rewind();
	}

	private void rewind() {
		time = 0;
		heard = -0.0001F;
	}

	void resume() {
		if (editing) resumeAtCursor();
		if (time >= length(steps())) rewind();
	}

	private void resumeAtCursor() {
		editing = false;
		name.setDisplay(true);
		time = cursorTick() / 20;
		heard = time - 0.0001F;
	}

	// where the cursor is in the whole combo
	private float cursorTick() {
		Act open = open();
		return Math.min(open.tick(screen.time()), open.end());
	}

	// the open animation's part, the one playing if it's in there twice
	@Nullable
	Act open() {
		if (!active()) return null;
		List<Step> steps = steps();
		Step current = steps.get(current(steps));
		return isOpen(current) ? current.act : steps.stream().filter(this::isOpen).findFirst().orElseThrow().act;
	}

	List<Act> acts() {
		return steps().stream().map(Step::act).toList();
	}

	float tick() {
		return editing ? cursorTick() : (time + screen.playback.rest()) * 20;
	}

	private static float length(List<Step> steps) {
		return steps.isEmpty() ? 0 : steps.getLast().act.end() / 20F;
	}

	// the preview only samples a blade path again for new animation instances
	private List<Step> steps() {
		// rows of the others can arrive later
		boolean missing = steps != null && steps.stream().anyMatch(step -> step.act.rows() == null && rows(step.act.animation().id()) != null);
		if (steps != null && built == Draft.edits() && stayed == RowPreview.stays && skipped == RowPreview.skips && changes == screen.rowPreview.changes && !missing) return steps;
		built = Draft.edits();
		stayed = RowPreview.stays;
		skipped = RowPreview.skips;
		changes = screen.rowPreview.changes;
		List<Attack> playable = combo.stream().filter(this::playable).toList();
		steps = new ArrayList<>();
		int start = 0;
		Vec3 at = Vec3.ZERO, speed = Walk.STANDING;
		for (int i = 0; i < playable.size(); i++) {
			Attack attack = playable.get(i), next = i + 1 < playable.size() ? playable.get(i + 1) : null;
			Attack.Play play = attack.animation();
			Animation animation = screen.drafts.posed(screen.drafts.clip(play.animation()).animation());
			if (play.loop() != null) animation = animation.with(play.loop());
			List<AnimationWindow> windows = screen.drafts.windows(play.animation());
			Rows rows = rows(play.animation());
			Walk path = rows == null ? Walk.of(animation.length(), List.of(), List.of(), Map.of(), at, speed, play.speed() / 20)
				: rows.walk(at, speed, play.speed(), RowPreview.skips, screen.rowPreview.moments(rows, i));
			Walk walk = RowPreview.played(path);
			int end = start + Combos.ticks(attack, walk.played(Combos.seconds(attack, next, windows, animation.length())));
			int stopFade = next == null ? 0 : Combos.stopFade(attack, next, windows, animation.length());
			Act act = new Act(rows, animation, path, walk, play.speed(), start, end);
			steps.add(new Step(attack, act, stopFade));
			float over = walk.reached(act.played(end));
			at = walk.at(over);
			speed = walk.speed(over);
			start = end;
		}
		return steps;
	}

	@Nullable
	private Rows rows(ResourceLocation id) {
		return screen.drafts.rows(screen.drafts.clip(id));
	}

	private int current(List<Step> steps) {
		return current(steps, time);
	}

	private static int current(List<Step> steps, float time) {
		int i = steps.size() - 1;
		while (i > 0 && steps.get(i).act.start() > time * 20) i--;
		return i;
	}

	// false once it's over
	boolean advance(float seconds, boolean repeat) {
		List<Step> steps = steps();
		float length = length(steps);
		time += seconds;
		for (Step step : steps) hear(step);
		heard = time;
		boolean over = time >= length;
		if (over && repeat) {
			screen.thirdPerson.effects.again();
			time %= length;
			heard = -0.0001F;
		} else if (over) {
			time = length;
		}
		show();
		return !over || repeat;
	}

	private void hear(Step step) {
		Act act = step.act;
		float start = act.start() / 20F, end = act.end() / 20F;
		if (time < start || heard >= end) return;
		float from = heard < start ? -0.0001F : act.played(heard * 20);
		Animation.Loop loop = act.animation().loop() == Animation.Loop.LOOP ? Animation.Loop.LOOP : Animation.Loop.ONCE;
		for (Walk.Span part : act.walk().between(from, act.played(Math.min(time, end) * 20)))
			screen.playback.sound(act.rows(), loop, part.from(), part.to());
	}

	private void show() {
		List<Step> steps = steps();
		name.setText(attackName(steps.get(current(steps)).attack));
	}

	// the cursor only follows the open animation
	float cursor(float otherwise) {
		List<Step> steps = steps();
		Step step = steps.get(current(steps));
		return isOpen(step) ? step.local(time) : otherwise;
	}

	Pose pose() {
		List<Step> steps = steps();
		Step step = steps.get(current(steps));
		float local = step.local(time);
		return new Pose(step.act.animation(), local, step.act.walk().at(local));
	}

	// the same playings and stop fades the game ends up with
	void draw(float time, PreviewPlayer player, List<Animation> along, boolean firstPerson, PoseStack pose, MultiBufferSource buffers) {
		List<Step> steps = steps();
		int current = current(steps, time);
		long now = player.level().getGameTime();
		List<Playing> playing = new ArrayList<>();
		for (int i = 0; i <= current; i++) {
			Step step = steps.get(i);
			Act act = step.act;
			Attack.Play play = step.attack.animation();
			Animation animation = i == current && act.animation().loop() != Animation.Loop.LOOP ? act.animation().hold() : act.animation();
			// a landing that jumped ahead is the same as having started earlier
			float passed = Math.min(act.played(time * 20), act.played(act.end()));
			long ahead = Math.round((act.walk().reached(passed) - passed) * 20 / play.speed());
			Playing next = new Playing(animation, now + act.start() - ahead, play.speed(), i == 0 ? 0 : play.fadeIn(), play.fadeOut(), null, firstPerson, false, true, 0)
				.with(null, screen.drafts.values(animation.id()));
			if (i < current) {
				next = next.lasting(play.duration() + ahead).stop(now + act.end(), step.stopFade);
				if (next.done(now + time * 20)) continue;
			}
			playing.add(next);
		}
		player.draw(along, playing, steps.get(current).act.animation(), time * 20, firstPerson, pose, buffers);
	}
}
