package com.alexander.ucm.neoforge;

import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class UCMClientConfig {
	private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

	public static final ModConfigSpec.BooleanValue FIRST_PERSON_MODEL = BUILDER
		.comment("Attacks show your player model in first person unless they ask for vanilla hands. Off keeps the vanilla hands")
		.translation("ucm.configuration.first_person_model")
		.define("first_person_model", true);

	public static final ModConfigSpec.BooleanValue FIRST_PERSON_ARMS = BUILDER
		.comment("Show your arms and armor sleeves with the first person model, not just the held items")
		.translation("ucm.configuration.first_person_arms")
		.define("first_person_arms", false);

	public static final ModConfigSpec.BooleanValue SWING_THROUGH_GRASS = BUILDER
		.comment("Clicking grass, flowers and other blocks without collision with a weapon attacks instead of breaking them")
		.translation("ucm.configuration.swing_through_grass")
		.define("swing_through_grass", true);

	public static final ModConfigSpec.BooleanValue ATTACK_NEAR_ENEMIES = BUILDER
		.comment("Clicking a block with a weapon attacks instead of mining when a mob or player is in reach")
		.translation("ucm.configuration.attack_near_enemies")
		.define("attack_near_enemies", true);

	public static final ModConfigSpec.EnumValue<EditorTheme> EDITOR_THEME = BUILDER
		.comment("Look of the script and animation editors. Deepslate is a darker Minecraft")
		.translation("ucm.configuration.editor_theme")
		.defineEnum("editor_theme", EditorTheme.MINECRAFT);

	static final ModConfigSpec SPEC = BUILDER.build();

	private UCMClientConfig() {
	}
}
