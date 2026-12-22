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

	static final ModConfigSpec SPEC = BUILDER.build();

	private UCMConfig() {
	}
}
