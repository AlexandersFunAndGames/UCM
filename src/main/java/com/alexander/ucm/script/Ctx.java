package com.alexander.ucm.script;

import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.move.Strike;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

public final class Ctx {
	public static final int MAX_DEPTH = 64;

	Frame frame;
	private final int budget;
	private int steps;
	private int depth;
	private boolean cancelled;
	private boolean firstTarget = true;
	@Nullable
	private Vec3 flight;
	private Strike strike = Strike.NONE;
	@Nullable
	private PlayerAttacks.Run attack;

	public Ctx(int frameSize, int budget) {
		this(new Frame(frameSize), budget);
	}

	public Ctx(Frame frame, int budget) {
		this.frame = frame;
		this.budget = budget;
	}

	public void step(Where where) {
		if (++steps > budget) throw new ScriptException("used up the step budget of " + budget, where);
	}

	public void cancel() {
		cancelled = true;
	}

	public boolean cancelled() {
		return cancelled;
	}

	public boolean firstTarget() {
		return firstTarget;
	}

	public void firstTarget(boolean first) {
		firstTarget = first;
	}

	@Nullable
	public Vec3 flight() {
		return flight;
	}

	public void flight(@Nullable Vec3 way) {
		flight = way;
	}

	public Strike strike() {
		return strike;
	}

	public void strike(Strike strike) {
		this.strike = strike;
	}

	public void attack(@Nullable PlayerAttacks.Run attack) {
		this.attack = attack;
	}

	// only the first play block gets it, that one plays the attack's own animation
	@Nullable
	public PlayerAttacks.Run takeAttack() {
		PlayerAttacks.Run taken = attack;
		attack = null;
		return taken;
	}

	Frame enter(Frame callee, Where where) {
		step(where);
		if (++depth > MAX_DEPTH) throw new ScriptException("calls nested deeper than " + MAX_DEPTH, where);
		Frame caller = frame;
		frame = callee;
		return caller;
	}

	void leave(Frame caller) {
		frame = caller;
		depth--;
	}

	public double num(int slot) {
		return frame.num[slot];
	}

	public void num(int slot, double value) {
		frame.num[slot] = value;
	}

	public Object obj(int slot) {
		return frame.obj[slot];
	}

	public void obj(int slot, Object value) {
		frame.obj[slot] = value;
	}

	public void set(int slot, ValueType type, Object value) {
		set(frame, slot, type, value);
	}

	static void set(Frame frame, int slot, ValueType type, Object value) {
		if (type == ValueType.NUMBER) frame.num[slot] = ((Number) value).doubleValue();
		else if (type == ValueType.BOOLEAN) frame.num[slot] = (Boolean) value ? 1 : 0;
		else frame.obj[slot] = value;
	}
}
