package com.alexander.ucm.neoforge;

import com.alexander.ucm.move.Hits;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class UCMConfig {
	private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

	public static final ModConfigSpec.IntValue STEP_BUDGET = BUILDER
		.comment("How many steps one script run can take before it gets stopped. Every action, loop pass and function call is a step")
		.translation("ucm.configuration.step_budget")
		.defineInRange("step_budget", 100_000, 1_000, 10_000_000);

	public static final ModConfigSpec.IntValue HIT_REWIND = BUILDER
		.comment("How many ticks back a player's hit can look for a target that has moved since. It only goes back as far as their ping plus a few ticks, 0 just leaves a block of slack")
		.translation("ucm.configuration.hit_rewind")
		.defineInRange("hit_rewind", 10, 0, Hits.MAX_REWIND);

	public static final ModConfigSpec.DoubleValue COMBO_TIME = BUILDER
		.comment("How many seconds a combo lasts without another hit before it starts over")
		.translation("ucm.configuration.combo_time")
		.defineInRange("combo_time", 3.0, 0.1, 60);

	public static final ModConfigSpec.BooleanValue LOCK_ON = BUILDER
		.comment("Players can lock on to a target with the Lock On key. Scripts can lock on either way")
		.translation("ucm.configuration.lock_on")
		.define("lock_on", true);

	public static final ModConfigSpec.DoubleValue LOCK_ON_RANGE = BUILDER
		.comment("How many blocks away a target can be to lock on to it. The lock lets go a bit farther out")
		.translation("ucm.configuration.lock_on_range")
		.defineInRange("lock_on_range", 24.0, 1, 128);

	static final ModConfigSpec SPEC = BUILDER.build();

	private UCMConfig() {
	}
}
