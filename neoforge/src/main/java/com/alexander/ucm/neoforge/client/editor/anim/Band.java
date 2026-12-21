package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Flight;
import com.alexander.ucm.editor.anim.MobAttack;
import com.alexander.ucm.move.Move;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

record Band(int phase, String name, float from, float to, boolean hit, float full) {
	boolean at(float time) {
		return time >= from && time < to;
	}

	float progress(float time) {
		return Mth.clamp((time - from) / (full - from), 0, 1);
	}

	float time(float progress) {
		return Mth.lerp(progress, from, full);
	}

	static List<Band> of(int start, Move move, double attackSpeed) {
		if (start < 0) return List.of();
		List<Band> bands = new ArrayList<>();
		int[] durations = move.durations(attackSpeed);
		float at = 0;
		for (int i = start; i < durations.length; i++) {
			Move.Phase phase = move.phases().get(i);
			if (!bands.isEmpty() && phase.played() != null) break;
			bands.add(new Band(i, phase.name(), at, at + durations[i] / 20F, !phase.hits().isEmpty(), at + durations[i] / 20F));
			at += durations[i] / 20F;
		}
		return bands;
	}

	static List<Band> of(MobAttack attack, ResourceLocation animation, float length) {
		List<Band> bands = new ArrayList<>();
		float at = 0;
		for (int i = 0; i < attack.phases().size(); i++) {
			MobAttack.Phase phase = attack.phases().get(i);
			if (bands.isEmpty() && !phase.animations().contains(animation)) continue;
			if (!bands.isEmpty() && !phase.animations().isEmpty() || phase.name().isEmpty()) break;
			if (phase.seconds() == 0) {
				bands.add(new Band(i, phase.name(), at, Math.max(length, at), false, Float.POSITIVE_INFINITY));
				break;
			}
			bands.add(new Band(i, phase.name(), at, at + phase.seconds(), false, at + phase.seconds()));
			at += phase.seconds();
		}
		return bands;
	}

	static List<Band> whole(Move move, Flight flight, double attackSpeed) {
		List<Band> bands = new ArrayList<>();
		int[] starts = flight.starts(), durations = move.durations(attackSpeed);
		if (starts[0] > 0) bands.add(new Band(-1, Component.translatable("ucm.animator.move.jump").getString(), 0, starts[0] / 20F, false, starts[0] / 20F));
		for (int i = 0; i < starts.length - 1; i++) {
			Move.Phase phase = move.phases().get(i);
			bands.add(new Band(i, phase.name(), starts[i] / 20F, starts[i + 1] / 20F, !phase.hits().isEmpty(), (starts[i] + durations[i]) / 20F));
		}
		return bands;
	}
}
