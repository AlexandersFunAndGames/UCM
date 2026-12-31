package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

final class Playback {
	private static final List<Float> SPEEDS = List.of(1F, 0.5F, 0.25F, 0.1F);
	private static boolean repeat;
	private static float speed = 1;

	final UIElement row = AnimationScreen.row();
	private final AnimationScreen screen;
	private final Button play = new Button();
	private float time;
	private boolean playing;
	private long lastFrame;
	private final List<SoundInstance> sounding = new ArrayList<>();
	private float heard;

	Playback(AnimationScreen screen) {
		this.screen = screen;
		play.setText("ucm.animator.play").setOnClick(e -> {
			if (KeyState.isShiftDown()) restart();
			else play(!playing);
		});
		play.layout(l -> l.width(36)).setId("play");
		play.style(s -> s.tooltips(Component.translatable("ucm.animator.play.tooltip")));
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
		row.addChildren(play, speeds, screen.combo.row, repeats, sounds);
		row.layout(l -> l.flexWrap(FlexWrap.WRAP).paddingBottom(3));
	}

	float time() {
		return time;
	}

	void time(float seconds) {
		screen.combo.stop();
		time = seconds;
	}

	void jump(float seconds) {
		time = seconds;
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

	void restart() {
		hush();
		playing = false;
		time = 0;
		if (screen.combo.active()) screen.combo.restart();
		play(true);
	}

	// snap on pause, or edits make near duplicate keys
	void play(boolean on) {
		boolean combo = screen.combo.active();
		if (playing && !on) time = Math.min(Timeline.snap(time, 0.025F), screen.length());
		if (on && combo) screen.combo.resume();
		else if (on && time >= screen.length()) time = 0;
		// just before, so a sound right at the start is heard
		if (on && !playing) heard = time - 0.0001F;
		if (!on) hush();
		playing = on;
		play.setText(on ? "ucm.animator.pause" : "ucm.animator.play");
	}

	void frame() {
		long now = Util.getMillis();
		if (playing && screen.combo.active()) {
			if (!screen.combo.advance((now - lastFrame) / 1000F * speed, repeat)) {
				playing = false;
				play.setText("ucm.animator.play");
			}
			follow();
			if (!playing) time = Math.min(Timeline.snap(time, 0.025F), screen.length());
			heard = time;
			screen.refreshNumbers();
		} else if (playing) {
			time += (now - lastFrame) / 1000F * speed;
			boolean loops = repeat || screen.animation().loop() == Animation.Loop.LOOP;
			hear(loops ? Animation.Loop.LOOP : Animation.Loop.ONCE);
			if (time >= screen.length()) {
				if (loops) {
					time %= screen.length();
				} else {
					// not play(false), the last sounds ring out
					playing = false;
					play.setText("ucm.animator.play");
					time = screen.length();
				}
			}
			heard = time;
			screen.refreshNumbers();
		}
		lastFrame = now;
	}

	private void hear(Animation.Loop loop) {
		// after a lag spike a short loop would play the same sound many times at once
		sound(screen.rows.get(), loop, Math.max(heard, time - screen.length()), time);
	}

	void sound(@Nullable Rows rows, Animation.Loop loop, float from, float to) {
		if (rows == null || !UCMClientConfig.PREVIEW_SOUNDS.get()) return;
		SoundManager manager = Minecraft.getInstance().getSoundManager();
		for (Rows.Sound sound : rows.sounds(loop, from, to)) {
			sounding.removeIf(old -> !manager.isActive(old));
			SoundInstance next = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(sound.sound()), sound.pitch(), sound.volume());
			manager.play(next);
			sounding.add(next);
		}
	}

	void hush() {
		sounding.forEach(Minecraft.getInstance().getSoundManager()::stop);
		sounding.clear();
	}
}
