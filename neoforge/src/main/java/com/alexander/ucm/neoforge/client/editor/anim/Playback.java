package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;

import java.util.List;

final class Playback {
	private static final List<Float> SPEEDS = List.of(1F, 0.5F, 0.25F, 0.1F);
	private static boolean repeat;

	final UIElement row = AnimationScreen.row();
	private final AnimationScreen screen;
	private final Button play = new Button();
	private float time;
	private float speed = 1;
	private boolean playing;
	private long lastFrame;

	Playback(AnimationScreen screen) {
		this.screen = screen;
		play.setText("ucm.animator.play").setOnClick(e -> play(!playing));
		play.layout(l -> l.width(36)).setId("play");
		play.style(s -> s.tooltips(Component.translatable("ucm.animator.play.tooltip")));
		Selector<Float> speeds = new Dropdown<Float>().setCandidates(SPEEDS).setSelected(1F, false);
		speeds.setCandidateUIProvider(s -> new Label().setText(Component.translatable("ucm.animator.speed", Clip.text(s == null ? 1 : s))));
		speeds.setOnValueChanged(s -> speed = s);
		speeds.layout(l -> l.width(48));
		UIElement repeats = new Toggle().setText("ucm.animator.repeat").setOn(repeat, false).setOnToggleChanged(on -> repeat = on).layout(l -> l.width(60))
			.style(s -> s.tooltips(Component.translatable("ucm.animator.repeat.tooltip")));
		row.addChildren(play, speeds, repeats);
		row.layout(l -> l.flexWrap(FlexWrap.WRAP).paddingBottom(3));
	}

	float time() {
		return time;
	}

	void time(float seconds) {
		time = seconds;
	}

	void trim() {
		time = Math.min(time, screen.length());
	}

	boolean isPlaying() {
		return playing;
	}

	// snap on pause, or edits make near duplicate keys
	void play(boolean on) {
		if (playing && !on) time = Math.min(Timeline.snap(time, 0.025F), screen.length());
		if (on && time >= screen.length()) time = 0;
		playing = on;
		play.setText(on ? "ucm.animator.pause" : "ucm.animator.play");
	}

	void frame() {
		long now = Util.getMillis();
		if (playing) {
			time += (now - lastFrame) / 1000F * speed;
			if (time >= screen.length()) {
				if (repeat || screen.animation().loop() == Animation.Loop.LOOP) {
					time %= screen.length();
				} else {
					play(false);
					time = screen.length();
				}
			}
			screen.refreshNumbers();
		}
		lastFrame = now;
	}
}
