package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.EffectLife;
import net.minecraft.util.Mth;

// a running screen, entity or world layer
public abstract class FadedLayer<T extends EffectFile.Fading> {
	final EffectStage stage;
	final T layer;
	final boolean held;
	private int age;
	private int stoppedAt = -1;
	private float set, fade, strength, lastFade, lastStrength;

	FadedLayer(EffectStage stage, T layer, boolean held, int age) {
		this.stage = stage;
		this.layer = layer;
		this.held = held;
		this.age = age;
	}

	public T layer() {
		return layer;
	}

	void start(EffectLife life) {
		read(life);
		lastFade = fade;
		lastStrength = strength;
	}

	// what the formulas say this tick
	void read(EffectLife life) {
		set = life.get(layer.strength());
		update();
	}

	// it fades out on its own from here
	void stop() {
		if (stoppedAt < 0) stoppedAt = age;
	}

	// infinity until stopped
	float stoppedSeconds() {
		return stoppedAt < 0 ? Float.POSITIVE_INFINITY : stoppedAt / 20F;
	}

	void tick() {
		age++;
		lastFade = fade;
		lastStrength = strength;
		update();
	}

	private void update() {
		fade = layer.envelope(age / 20F, held, stoppedSeconds());
		strength = shape(set, age / 20F);
	}

	float shape(float value, float seconds) {
		return value;
	}

	// fade times strength, smooth between ticks
	public float amount() {
		return Mth.lerp(stage.partialTick(), lastFade * lastStrength, fade * strength);
	}

	// fade times strength as of the last tick
	float current() {
		return fade * strength;
	}

	float strength() {
		return Mth.lerp(stage.partialTick(), lastStrength, strength);
	}

	float seconds() {
		return (age + stage.partialTick()) / 20;
	}

	public float fade() {
		return Mth.lerp(stage.partialTick(), lastFade, fade);
	}

	// one tick past the end, the last frames still fade to 0
	boolean over() {
		int end = held && layer.length() == 0 ? Integer.MAX_VALUE : Mth.ceil((layer.fadeIn() + layer.length() + layer.fadeOut()) * 20);
		if (stoppedAt >= 0) end = Math.min(end, stoppedAt + Mth.ceil(layer.fadeOut() * 20));
		return age > end;
	}
}
