package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Walk;
import com.alexander.ucm.mixin.SoundEngineAccessor;
import com.alexander.ucm.mixin.SoundManagerAccessor;
import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import com.mojang.blaze3d.audio.Channel;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

final class Playback {
	private static final List<Float> SPEEDS = List.of(1F, 0.5F, 0.25F, 0.1F);
	private static boolean repeat;
	private static float speed = 1;

	final UIElement row = AnimationScreen.row();
	private final AnimationScreen screen;
	private final Button play = new Button();
	private final Toggle skips = new Toggle();
	private float time;
	private boolean playing;
	private long lastFrame;
	private final List<SoundInstance> sounding = new ArrayList<>();
	private float heard;
	// where a pause left its sounds waiting
	private float held = Float.NaN;
	// how long ago it ran out, things in the air still come down
	private float rest;
	// what a hit freeze still holds the time for
	float frozen;
	private boolean ranOut;

	Playback(AnimationScreen screen) {
		this.screen = screen;
		play.setText("ucm.animator.play").setOnClick(e -> {
			if (KeyState.isShiftDown()) restart();
			else play(!playing);
		});
		play.layout(l -> l.width(36)).setId("play");
		play.style(s -> s.tooltips(Component.translatable("ucm.animator.play.tooltip", EditorKeys.name(EditorKeys.PLAY), EditorKeys.name(EditorKeys.RESTART), EditorKeys.name(EditorKeys.STEP_BACK), EditorKeys.name(EditorKeys.STEP_FORWARD), EditorKeys.name(EditorKeys.PREVIOUS_KEY), EditorKeys.name(EditorKeys.NEXT_KEY))));
		Selector<Float> speeds = new Dropdown<Float>().setCandidates(SPEEDS).setSelected(speed, false);
		speeds.setCandidateUIProvider(s -> {
			String text = Clip.text(s == null ? 1 : s);
			return new Label().setText(Component.translatable("ucm.animator.speed", text.startsWith("0.") ? text.substring(1) : text));
		});
		speeds.setOnValueChanged(s -> speed = s);
		speeds.layout(l -> l.width(34));
		// the normal arrow leaves no room for the number
		speeds.buttonIcon.layout(l -> l.width(8).height(8).marginLeft(0));
		UIElement repeats = new Toggle().setText("ucm.animator.repeat").setOn(repeat, false).setOnToggleChanged(on -> repeat = on).layout(l -> l.width(96))
			.style(s -> s.tooltips(Component.translatable("ucm.animator.repeat.tooltip")));
		UIElement sounds = new Toggle().setText("ucm.animator.sounds").setOn(UCMClientConfig.PREVIEW_SOUNDS.get(), false).setOnToggleChanged(on -> {
			UCMClientConfig.PREVIEW_SOUNDS.set(on);
			UCMClientConfig.PREVIEW_SOUNDS.save();
			if (!on) hush();
		}).layout(l -> l.width(60)).style(s -> s.tooltips(Component.translatable("ucm.animator.sounds.tooltip")));
		sounds.setId("sounds");
		UIElement effects = new Toggle().setText("ucm.animator.effects").setOn(UCMClientConfig.PREVIEW_EFFECTS.get(), false).setOnToggleChanged(on -> {
			UCMClientConfig.PREVIEW_EFFECTS.set(on);
			UCMClientConfig.PREVIEW_EFFECTS.save();
		}).layout(l -> l.width(60)).style(s -> s.tooltips(Component.translatable("ucm.animator.effects.tooltip")));
		effects.setId("effects");
		skips.setText("ucm.animator.skips").setOn(RowPreview.skips, false).setOnToggleChanged(on -> {
			RowPreview.skips = on;
			screen.refreshValues();
		}).layout(l -> l.width(60)).setId("skips");
		skips.style(s -> s.tooltips(Component.translatable("ucm.animator.skips.tooltip")));
		row.addChildren(play, speeds, screen.combo.row, repeats, skips, sounds, effects);
		row.layout(l -> l.flexWrap(FlexWrap.WRAP).paddingBottom(3));
	}

	void refresh() {
		skips.setDisplay(screen.rowPreview.acts().stream().anyMatch(act -> act.rows() != null && !act.rows().skips().isEmpty()));
	}

	float time() {
		return time;
	}

	float rest() {
		return rest;
	}

	void time(float seconds) {
		screen.combo.stop();
		jump(seconds);
	}

	void jump(float seconds) {
		if (seconds != time) hush();
		time = seconds;
		rest = 0;
		ranOut = false;
		frozen = 0;
	}

	void freeze(int ticks) {
		frozen = Math.max(frozen, ticks / 20F);
	}

	void follow() {
		time = screen.combo.cursor(time);
	}

	void trim() {
		time = Math.min(time, screen.length());
	}

	boolean isPlaying() {
		return playing;
	}

	// what ran out still gets its last sounds
	boolean audible() {
		return playing || ranOut;
	}

	void restart() {
		hush();
		playing = false;
		time = 0;
		frozen = 0;
		if (screen.combo.active()) screen.combo.restart();
		play(true);
	}

	// snap on pause, or edits make near duplicate keys
	void play(boolean on) {
		boolean combo = screen.combo.active();
		rest = 0;
		ranOut = false;
		if (playing && !on) time = Math.min(Timeline.snap(time, 0.025F), screen.length());
		if (on && combo) screen.combo.resume();
		else if (on && time >= screen.length()) time = 0;
		if (on && !playing) {
			boolean resumed = time == held;
			if (resumed) {
				channels(Channel::unpause);
				// back to before the snap, or a sound in between plays twice
				if (!combo) time = heard;
			} else {
				if (!Float.isNaN(held)) hush();
				// just before, so a sound right at the start is heard
				heard = time - 0.0001F;
			}
			held = Float.NaN;
			// after a pause the tick it stopped in has had its sounds
			screen.thirdPerson.effects.play((int) (screen.rowPreview.tick() + 0.001F) + (resumed ? 1 : 0));
		} else if (!on && playing) {
			channels(Channel::pause);
			held = time;
		}
		playing = on;
		play.setText(on ? "ucm.animator.pause" : "ucm.animator.play");
	}

	void frame() {
		// the game resumes every sound when one of its screens closes
		if (!Float.isNaN(held)) channels(Channel::pause);
		long now = Util.getMillis();
		if (playing && screen.combo.active()) {
			float passed = (now - lastFrame) / 1000F * speed, waited = Math.min(frozen, passed);
			frozen -= waited;
			if (!screen.combo.advance(passed - waited, repeat)) {
				playing = false;
				ranOut = true;
				frozen = 0;
				play.setText("ucm.animator.play");
			}
			follow();
			if (!playing) time = Math.min(Timeline.snap(time, 0.025F), screen.length());
			heard = time;
			screen.refreshNumbers();
		} else if (playing) {
			float passed = (now - lastFrame) / 1000F * speed, waited = Math.min(frozen, passed);
			frozen -= waited;
			time += passed - waited;
			land();
			boolean loops = repeat || screen.animation().loop() == Animation.Loop.LOOP;
			hear(loops ? Animation.Loop.LOOP : Animation.Loop.ONCE);
			if (time >= screen.length()) {
				if (loops) {
					screen.thirdPerson.effects.again();
					time %= screen.length();
				} else {
					// not play(false), the last sounds ring out
					playing = false;
					ranOut = true;
					frozen = 0;
					play.setText("ucm.animator.play");
					time = screen.length();
				}
			}
			heard = time;
			screen.refreshNumbers();
		} else if (ranOut) {
			rest = Math.min(rest + (now - lastFrame) / 1000F * speed, Fight.AFTER / 20F);
		}
		lastFrame = now;
	}

	// a landing jumps ahead like in game
	private void land() {
		Rows rows = screen.rowPreview.rows();
		if (rows == null) return;
		Walk walk = screen.rowPreview.walk(rows);
		for (Walk.Span skip = walk.skipped(heard, time); skip != null; skip = walk.skipped(heard, time)) {
			sound(rows, Animation.Loop.ONCE, heard, skip.from());
			time += skip.to() - skip.from();
			heard = skip.to() - 0.0001F;
		}
	}

	private void hear(Animation.Loop loop) {
		// after a lag spike a short loop would play the same sound many times at once
		sound(screen.rows.get(), loop, Math.max(heard, time - screen.length()), time);
	}

	void sound(@Nullable Rows rows, Animation.Loop loop, float from, float to) {
		if (rows == null) return;
		for (Rows.Sound sound : rows.sounds(loop, from, to)) sound(SoundEvent.createVariableRangeEvent(sound.sound()), sound.volume(), sound.pitch());
	}

	void sound(SoundEvent sound, float volume, float pitch) {
		if (!UCMClientConfig.PREVIEW_SOUNDS.get()) return;
		SoundManager manager = Minecraft.getInstance().getSoundManager();
		sounding.removeIf(old -> !manager.isActive(old));
		SoundInstance next = SimpleSoundInstance.forUI(sound, pitch, volume);
		manager.play(next);
		sounding.add(next);
	}

	void hush() {
		sounding.forEach(Minecraft.getInstance().getSoundManager()::stop);
		sounding.clear();
		held = Float.NaN;
	}

	private void channels(Consumer<Channel> change) {
		SoundEngine engine = ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager()).ucm$soundEngine();
		for (SoundInstance sound : sounding) {
			ChannelAccess.ChannelHandle channel = ((SoundEngineAccessor) engine).ucm$channels().get(sound);
			if (channel != null) channel.execute(change);
		}
	}
}
