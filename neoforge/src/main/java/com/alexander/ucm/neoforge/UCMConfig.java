package com.alexander.ucm.neoforge;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class UCMConfig {
	private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

	public static final ModConfigSpec.IntValue STEP_BUDGET = BUILDER
		.comment("How many steps one script run can take before it gets stopped. Every action, loop pass and function call is a step")
		.translation("ucm.configuration.step_budget")
		.defineInRange("step_budget", 100_000, 1_000, 10_000_000);

	static final ModConfigSpec SPEC = BUILDER.build();

	private UCMConfig() {
	}
}
