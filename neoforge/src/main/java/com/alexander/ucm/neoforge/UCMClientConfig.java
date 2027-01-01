package com.alexander.ucm.neoforge;

import com.alexander.ucm.neoforge.client.editor.BackdropKind;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.move.AttackTooltips;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public final class UCMClientConfig {
	private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

	public static final ModConfigSpec.BooleanValue FIRST_PERSON_MODEL = BUILDER
		.comment("Attacks show your player model in first person unless they ask for vanilla hands. Off keeps the vanilla hands")
		.translation("ucm.configuration.first_person_model")
		.define("first_person_model", true);

	public static final ModConfigSpec.BooleanValue FIRST_PERSON_ARMS = BUILDER
		.comment("Show your arms and armor sleeves with the first person model, not just the held items. When off, an attack still shows the arms it moves while your main hand is empty. With Punchy its arms always show")
		.translation("ucm.configuration.first_person_arms")
		.define("first_person_arms", false);

	public static final ModConfigSpec.BooleanValue SEE_THROUGH = BUILDER
		.comment("Your arms and weapon turn see-through while a first person attack swings them across the middle of the screen")
		.translation("ucm.configuration.see_through")
		.define("see_through", true);

	public static final ModConfigSpec.DoubleValue SEE_THROUGH_OPACITY = BUILDER
		.comment("How solid they stay at their most see-through. 1 keeps them solid")
		.translation("ucm.configuration.see_through_opacity")
		.defineInRange("see_through_opacity", 0.4, 0, 1);

	public static final ModConfigSpec.BooleanValue HIT_FREEZE = BUILDER
		.comment("Your swing holds for a moment when it hits something, and effects can hold anyone's pose. Only the picture stops, nothing gets slower")
		.translation("ucm.configuration.hit_freeze")
		.define("hit_freeze", true);

	public static final ModConfigSpec.DoubleValue HIT_SHAKE = BUILDER
		.comment("How hard hits, effects and scripts shake and knock the camera. 0 turns it off")
		.translation("ucm.configuration.hit_shake")
		.defineInRange("hit_shake", 1.0, 0, 1);

	public static final ModConfigSpec.BooleanValue HIT_FLASH = BUILDER
		.comment("Effects can flash a mob, a player or your screen in a color. Turn it off if flashing bothers you")
		.translation("ucm.configuration.hit_flash")
		.define("hit_flash", true);

	public static final ModConfigSpec.BooleanValue WEAPON_TRAILS = BUILDER
		.comment("Effects can draw a trail behind a swinging weapon or limb. Off hides them")
		.translation("ucm.configuration.weapon_trails")
		.define("weapon_trails", true);

	public static final ModConfigSpec.BooleanValue BLADE_CONTACT = BUILDER
		.comment("Sparks, dust and sounds where a swinging blade touches a block, when the attack has them. Off hides them")
		.translation("ucm.configuration.blade_contact")
		.define("blade_contact", true);

	public static final ModConfigSpec.BooleanValue ENTITY_EFFECTS = BUILDER
		.comment("Effects can tint, outline, resize and dress up mobs and players. Off hides all of it")
		.translation("ucm.configuration.entity_effects")
		.define("entity_effects", true);

	public static final ModConfigSpec.BooleanValue TEXT_EFFECTS = BUILDER
		.comment("Effects can show floating words and numbers in the world, like damage numbers. Off hides all of them")
		.translation("ucm.configuration.text_effects")
		.define("text_effects", true);

	public static final ModConfigSpec.BooleanValue WORLD_EFFECTS = BUILDER
		.comment("Effects can crack blocks, make them jump and draw things in the world. No block really changes. Off hides all of it")
		.translation("ucm.configuration.world_effects")
		.define("world_effects", true);

	public static final ModConfigSpec.BooleanValue PHOTON_EFFECTS = BUILDER
		.comment("Effects can play Photon particle effects when Photon is installed. Off hides them")
		.translation("ucm.configuration.photon_effects")
		.define("photon_effects", true);

	public static final ModConfigSpec.DoubleValue SCREEN_EFFECTS = BUILDER
		.comment("How strong tints, vignettes, black bars and other things effects draw over your view are. 0 turns them off")
		.translation("ucm.configuration.screen_effects")
		.defineInRange("screen_effects", 1.0, 0, 1);

	public static final ModConfigSpec.BooleanValue POST_EFFECTS = BUILDER
		.comment("Effects can blur, bend and recolor your view of the world. Off hides all of it")
		.translation("ucm.configuration.post_effects")
		.define("post_effects", true);

	public static final ModConfigSpec.DoubleValue FOV_KICK = BUILDER
		.comment("How much effects can change your field of view for a moment. 0 turns it off")
		.translation("ucm.configuration.fov_kick")
		.defineInRange("fov_kick", 1.0, 0, 1);

	public static final ModConfigSpec.BooleanValue CAMERA_ANIMATIONS = BUILDER
		.comment("Some attacks tilt and turn your camera in first person. Only the view moves, not where you aim")
		.translation("ucm.configuration.camera_animations")
		.define("camera_animations", true);

	public static final ModConfigSpec.BooleanValue SWING_THROUGH_GRASS = BUILDER
		.comment("Clicking grass, flowers and other blocks without collision with a weapon attacks instead of breaking them")
		.translation("ucm.configuration.swing_through_grass")
		.define("swing_through_grass", true);

	public static final ModConfigSpec.BooleanValue ATTACK_NEAR_ENEMIES = BUILDER
		.comment("Clicking a block with a weapon attacks instead of mining when a mob or player is in reach")
		.translation("ucm.configuration.attack_near_enemies")
		.define("attack_near_enemies", true);

	public static final ModConfigSpec.EnumValue<AttackTooltips> ATTACK_TOOLTIPS = BUILDER
		.comment("How item tooltips show the named attacks of an item. ONE shows one at a time and the Next Attack in Tooltips key goes through them, ALL lists them with their keys")
		.translation("ucm.configuration.attack_tooltips")
		.defineEnum("attack_tooltips", AttackTooltips.ONE);

	public static final ModConfigSpec.DoubleValue LOCK_ON_TURN = BUILDER
		.comment("How fast your view follows the target you locked on to. Higher is faster")
		.translation("ucm.configuration.lock_on_turn")
		.defineInRange("lock_on_turn", 10.0, 1, 60);

	public static final ModConfigSpec.BooleanValue LOCK_ON_NEXT = BUILDER
		.comment("When the target you locked on to dies or vanishes, the lock moves to the next one near your crosshair")
		.translation("ucm.configuration.lock_on_next")
		.define("lock_on_next", true);

	public static final ModConfigSpec.EnumValue<EditorTheme> EDITOR_THEME = BUILDER
		.comment("Look of the script and animation editors. Deepslate is a darker Minecraft. It shows the next time the editor opens")
		.translation("ucm.configuration.editor_theme")
		.defineEnum("editor_theme", EditorTheme.DEEPSLATE);

	public static final ModConfigSpec.IntValue EDITOR_GUI_SCALE = BUILDER
		.comment("GUI scale for the script and animation editors only. 0 uses the one from the video settings")
		.translation("ucm.configuration.editor_gui_scale")
		.defineInRange("editor_gui_scale", 0, 0, 16);

	public static final ModConfigSpec.BooleanValue EDITOR_WINDOW = BUILDER
		.comment("The script and animation editors open in their own window, next to the game. The button in the script editor and the Window menu in the animation editor do it once")
		.translation("ucm.configuration.editor_window")
		.define("editor_window", false);

	public static final ModConfigSpec.BooleanValue PREVIEW_SOUNDS = BUILDER
		.comment("The preview of the animation editor plays the sounds of the event rows while it plays. The Sounds switch there changes it")
		.translation("ucm.configuration.preview_sounds")
		.define("preview_sounds", true);

	public static final ModConfigSpec.BooleanValue PREVIEW_EFFECTS = BUILDER
		.comment("The preview of the animation editor shows the effects of the effect and event rows. The Effects switch there changes it")
		.translation("ucm.configuration.preview_effects")
		.define("preview_effects", true);

	public static final ModConfigSpec.BooleanValue CURVE_VIEW = BUILDER
		.comment("The timeline of the animation editor shows the curves of the picked bone. The Curves switch there changes it")
		.translation("ucm.configuration.curve_view")
		.define("curve_view", false);

	public static final ModConfigSpec.BooleanValue EDITOR_MINI_VIEW = BUILDER
		.comment("The preview of the animation editor shows the other view small in a corner. The mini view shortcut in Controls changes it there")
		.translation("ucm.configuration.editor_mini_view")
		.define("editor_mini_view", false);

	public static final ModConfigSpec.BooleanValue EDITOR_MINI_VIEW_THIRD = BUILDER
		.comment("The mini view is only there while third person is the big view")
		.translation("ucm.configuration.editor_mini_view_third")
		.define("editor_mini_view_third", false);

	public static final ModConfigSpec.EnumValue<BackdropKind> EDITOR_BACKDROP = BUILDER
		.comment("What is behind the preview of the animation editor. HILLS is grassy hills, FLAT is a stone floor under the sky, NONE is plain black, which shows effects better")
		.translation("ucm.configuration.editor_backdrop")
		.defineEnum("editor_backdrop", BackdropKind.HILLS);

	public static final ModConfigSpec.BooleanValue EDITOR_PAUSE = BUILDER
		.comment("The game pauses in single player while an editor is open, like it does in the menu. Not in a world open to LAN, and never for an editor in its own window")
		.translation("ucm.configuration.editor_pause")
		.define("editor_pause", true);

	public static final ModConfigSpec.BooleanValue WORLD_ASSETS = BUILDER
		.comment("In single player the game loads the textures, sounds and language files in the packs of a world, and reloads its resources when you join, leave or change one of them in the editor. A change here counts from the next world you join")
		.translation("ucm.configuration.world_assets")
		.define("world_assets", true);

	public static final ModConfigSpec.ConfigValue<List<? extends Integer>> EDITOR_WINDOW_BOUNDS = BUILDER
		.comment("Where that window was last time: x, y, width and height. Empty puts it wherever your system wants")
		.translation("ucm.configuration.editor_window_bounds")
		.defineListAllowEmpty("editor_window_bounds", List.of(), () -> 0, value -> value instanceof Integer);

	public static final ModConfigSpec.ConfigValue<List<? extends Integer>> PREVIEW_WINDOW_BOUNDS = BUILDER
		.comment("The same for the preview of the animation editor")
		.translation("ucm.configuration.preview_window_bounds")
		.defineListAllowEmpty("preview_window_bounds", List.of(), () -> 0, value -> value instanceof Integer);

	public static final ModConfigSpec.BooleanValue AUTO_SCALE_WARNING = BUILDER
		.comment("The editors warn once when the GUI scale is on Auto, since they may not fit then")
		.translation("ucm.configuration.auto_scale_warning")
		.define("auto_scale_warning", true);

	public static final ModConfigSpec.BooleanValue TUTORIAL_BUTTON = BUILDER
		.comment("The ? menu of the editors has a Tutorial entry")
		.translation("ucm.configuration.tutorial_button")
		.define("tutorial_button", true);

	static final ModConfigSpec SPEC = BUILDER.build();

	private UCMClientConfig() {
	}
}
