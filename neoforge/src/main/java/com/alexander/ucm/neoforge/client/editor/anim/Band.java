package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.MobAttack;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

record Band(String name, float from, float to, float full) {
	boolean at(float time) {
		return time >= from && time < to;
	}

	static List<Band> of(MobAttack attack, ResourceLocation animation, float length) {
		List<Band> bands = new ArrayList<>();
		float at = 0;
		for (int i = 0; i < attack.phases().size(); i++) {
			MobAttack.Phase phase = attack.phases().get(i);
			if (bands.isEmpty() && !phase.animations().contains(animation)) continue;
			if (!bands.isEmpty() && !phase.animations().isEmpty() || phase.name().isEmpty()) break;
			if (phase.seconds() == 0) {
				bands.add(new Band(phase.name(), at, Math.max(length, at), Float.POSITIVE_INFINITY));
				break;
			}
			bands.add(new Band(phase.name(), at, at + phase.seconds(), at + phase.seconds()));
			at += phase.seconds();
		}
		return bands;
	}
}
