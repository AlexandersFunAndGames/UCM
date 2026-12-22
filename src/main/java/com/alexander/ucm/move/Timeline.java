package com.alexander.ucm.move;

import net.minecraft.util.Mth;

public final class Timeline {
	private final Move move;
	private final int[] ends;
	private int tick;
	private int phase;

	public Timeline(Move move, double attackSpeed) {
		this.move = move;
		ends = move.durations(attackSpeed);
		for (int i = 1; i < ends.length; i++) ends[i] += ends[i - 1];
	}

	public Move move() {
		return move;
	}

	public Move.Phase phase() {
		return move.phases().get(phase);
	}

	public int index() {
		return phase;
	}

	public boolean near(int index, int slack) {
		return near(index, slack, slack);
	}

	public boolean near(int index, int early, int late) {
		if (index < 0 || index >= ends.length) return false;
		return tick >= start(index) - early && tick < ends[index] + late;
	}

	public float progress(int index, int ticks) {
		return Mth.clamp((float) (tick + ticks - start(index)) / (ends[index] - start(index)), 0, 1);
	}

	public int since(int index) {
		return tick - start(index);
	}

	private int start(int index) {
		return index == 0 ? 0 : ends[index - 1];
	}

	public void land(int index) {
		if (index >= phase && index < ends.length && move.phases().get(index).land()) skip(index);
	}

	public void skip(int index) {
		int early = ends[index] - Math.max(tick, start(index)) - 1;
		if (early <= 0) return;
		for (int i = index; i < ends.length; i++) ends[i] -= early;
	}

	public boolean advance() {
		tick++;
		if (phase == ends.length - 1 || tick < ends[phase]) return false;
		phase++;
		return true;
	}

	public boolean done() {
		return tick >= ends[ends.length - 1];
	}

	public int left() {
		return ends[ends.length - 1] - tick;
	}

	public boolean landing(int early, int late) {
		for (int i = 0; i < ends.length; i++) {
			if (move.phases().get(i).land() && near(i, early, late)) return true;
		}
		return false;
	}

	public boolean comboOpen(int early, int late) {
		for (int i = 0; i < ends.length; i++) {
			if (move.phases().get(i).combo() && near(i, early, late)) return true;
		}
		return ends[ends.length - 1] - tick <= early;
	}
}
