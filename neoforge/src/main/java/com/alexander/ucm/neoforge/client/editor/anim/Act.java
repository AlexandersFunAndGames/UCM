package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Walk;
import net.minecraft.world.phys.Vec3;

// one animation in a preview run, start and end are ticks since the run started. path is the walk even if it stays in place
record Act(Rows rows, Animation animation, Walk path, Walk walk, float speed, int start, int end) {
	float played(float tick) {
		return (tick - start) / 20 * speed;
	}

	float tick(float time) {
		return start + walk.played(time) * 20 / speed;
	}

	Vec3 spot(float tick) {
		return walk.at(walk.reached(played(Math.min(tick, end))));
	}
}
