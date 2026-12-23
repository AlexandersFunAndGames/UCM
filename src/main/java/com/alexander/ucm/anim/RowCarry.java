package com.alexander.ucm.anim;

import com.alexander.ucm.move.Carry;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

public final class RowCarry {
	private final Carry carry = new Carry();
	private long index;

	public boolean add(LivingEntity carrier, LivingEntity target, List<AnimationCarry> rows, Pass pass) {
		if (pass.index() < index || !left(rows, pass.from())) return false;
		start(pass.index());
		carry.add(carrier, target);
		return true;
	}

	public void tick(LivingEntity carrier, List<AnimationCarry> rows, Pass pass) {
		// a player's client can already be in the next pass
		if (pass.index() < index) {
			carry.tick(carrier, false, true);
			return;
		}
		start(pass.index());
		boolean carrying = false, later = false;
		for (AnimationCarry row : rows) {
			carrying |= row.holds(pass);
			later |= row.from() > pass.to();
		}
		carry.tick(carrier, carrying, later);
	}

	private static boolean left(List<AnimationCarry> rows, double time) {
		for (AnimationCarry row : rows) {
			if (row.to() > time) return true;
		}
		return false;
	}

	private void start(long pass) {
		if (pass > index) clear();
		index = pass;
	}

	public void clear() {
		carry.clear();
	}
}
