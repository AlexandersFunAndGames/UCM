package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.UCMClientConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.TranslatableEnum;

import java.util.List;
import java.util.Locale;

// the client config loads this class, no LDLib2 types here
public enum EditorTheme implements TranslatableEnum {
	MINECRAFT(List.of("ldlib2:lss/mc.lss", "ucm:lss/minecraft.lss"), "minecraft:default", 0xFFFFFFFF, 0xFFFFFF55, 0xFF5A5A5A, 0xFF3A3A3A,
		0xFF46627F, 0xFFA63A22, 0xFF75508C, 0xFFFFFFFF, 0x55FFFF, 0xD88CFF, 0x535353,
		new Syntax(0x55FFFF, 0x55FF55, 0xFFFF55, 0xFF77FF, 0xFF8C1A, 0xAAAAAA), Kinds.ON_DARK, 0x464646, 0x686868, 0xFF000000, 0xAA0000, 0x0A5C0A, 0x2A3FA8),
	DEEPSLATE(List.of("ldlib2:lss/mc.lss", "ucm:lss/minecraft.lss", "ucm:lss/minecraft_deepslate.lss"), "minecraft:default",
		0xFFFFFFFF, 0xFFFFFF55, 0xFF38383E, 0xFF6A6A72, 0xFF46627F, 0xFFA63A22, 0xFF7E5C96, 0xFFFFFFFF, 0x55FFFF, 0xD88CFF, 0xAAAAAA,
		new Syntax(0x55FFFF, 0x55FF55, 0xFFFF55, 0xFF77FF, 0xFF8C1A, 0xAAAAAA), Kinds.ON_DARK, 0x46464C, 0x68686F, 0xFF000000, 0xFF8A8A, 0x7CE660, 0x8FB0FF),
	DARK(List.of("ldlib2:lss/dusk.lss", "ucm:lss/dusk_ucm.lss"), "ldlib2:jetbrains_mono_bold", 0xFFE7EAF2, 0xFFFFC94D, 0xFF222733, 0xFF38415A,
		0xFF39465E, 0xFFA63A22, 0xFF66508A, 0xFFFF5C5C, 0x7C9CFF, 0xC79BFF, 0x8A93AA,
		new Syntax(0x7FB4FF, 0x98D982, 0xF0E070, 0xD49BFF, 0xFF9A4D, 0x8A93AA), Kinds.ON_DARK, 0x3A4050, 0x565F74, 0xFF171A21, 0xFF7070, 0x60E060, 0x86A0FF),
	LIGHT(List.of("ldlib2:lss/paper.lss", "ucm:lss/paper_ucm.lss"), "ldlib2:jetbrains_mono_bold", 0xFF1B1E24, 0xFF8A4B00, 0xFFD3D8E1, 0xFFB4C3E6,
		0xFF4F6079, 0xFFA63A22, 0xFF83649E, 0xFFD01F1F, 0x2F55B8, 0x8A3FD0, 0x5A6270,
		new Syntax(0x1F4FB8, 0x1E6E1E, 0x776300, 0x8A2BB0, 0xC04A00, 0x5A6270), Kinds.ON_LIGHT, 0xC0C5CE, 0x9AA1AE, 0xFFE9ECF1, 0xB02020, 0x1E6E1E, 0x2F55B8);

	private static EditorTheme taken;

	public static final int ERROR = 0xFF3030;

	public final List<ResourceLocation> sheets;
	public final ResourceLocation font;
	public final int text, selected, lane, pickedLane, phase, hitPhase, along, playhead, trail, moved, grid, gridMajor, back;
	public final int faded;
	public final Syntax syntax;
	public final Kinds kinds;
	private final int[] axes;

	EditorTheme(List<String> sheets, String font, int text, int selected, int lane, int pickedLane, int phase, int hitPhase,
			int along, int playhead, int trail, int moved, int faded, Syntax syntax, Kinds kinds, int grid, int gridMajor,
			int back, int... axes) {
		this.sheets = sheets.stream().map(ResourceLocation::parse).toList();
		this.font = ResourceLocation.parse(font);
		this.text = text;
		this.selected = selected;
		this.lane = lane;
		this.pickedLane = pickedLane;
		this.phase = phase;
		this.hitPhase = hitPhase;
		this.along = along;
		this.playhead = playhead;
		this.trail = trail;
		this.moved = moved;
		this.faded = faded;
		this.syntax = syntax;
		this.kinds = kinds;
		this.grid = grid;
		this.gridMajor = gridMajor;
		this.back = back;
		this.axes = axes;
	}

	public record Syntax(int key, int string, int variable, int number, int keyword, int punctuation) {
	}

	public record Kinds(int event, int function, int data, int table, int goal, int ai, int attack, int animation, int override,
			int key, int tag, int texture, int sound, int lang, int damage,
			int type, int query, int particle, int effect, int state, int weapon, int other) {
		static final Kinds ON_DARK = new Kinds(0xFFE566, 0x9FDCFF, 0xA8FF8C, 0xB4C850, 0xFFC27A, 0xFFB3EC, 0xFFABA0, 0xCFC2FF,
				0x7FF5D4, 0x8FA0FF, 0xDD85FF, 0xFF8FB8, 0x5FD0E0, 0xB4C0D0, 0xFF6E6E, 0xF2F2F2, 0xFF66DD, 0xFF8C1A, 0x3CE6A0, 0xE8B0B8, 0xC8D8FF, 0xD2B48C),
			ON_LIGHT = new Kinds(0x7A5C00, 0x1F5FBF, 0x2E7018, 0x5A6600, 0xA04800, 0x9A207A, 0xB02020, 0x5A35C0,
				0x006B60, 0x263A9E, 0x8A12B8, 0xB0185A, 0x00667A, 0x4A5568, 0x7A0C2E, 0x2A2E36, 0xA800A0, 0xC85000, 0x00794A, 0x8C4A5A, 0x3A5585, 0x73533A);

		public int of(String folder) {
			return switch (folder) {
				case "events" -> event;
				case "functions" -> function;
				case "data" -> data;
				case "tables" -> table;
				case "types" -> type;
				case "queries" -> query;
				case "particles" -> particle;
				case "effects" -> effect;
				case "states" -> state;
				case "weapons" -> weapon;
				case "goals" -> goal;
				case "ai" -> ai;
				case "attacks" -> attack;
				case "animations" -> animation;
				case "overrides" -> override;
				case "keys" -> key;
				case "tags" -> tag;
				case "textures" -> texture;
				case "sounds" -> sound;
				case "lang" -> lang;
				case "damage_type" -> damage;
				default -> other;
			};
		}
	}

	public int axis(int axis) {
		return axes[axis];
	}

	public int errorText() {
		return axes[0];
	}

	public int fadedOnList() {
		return this == MINECRAFT ? 0xD0D0D0 : faded;
	}

	@Override
	public Component getTranslatedName() {
		return Component.translatable("ucm.editor.theme." + name().toLowerCase(Locale.ROOT));
	}

	public static EditorTheme current() {
		return taken;
	}

	// read once per editor, or a config change only half applies
	public static void take() {
		taken = UCMClientConfig.EDITOR_THEME.get();
	}
}
