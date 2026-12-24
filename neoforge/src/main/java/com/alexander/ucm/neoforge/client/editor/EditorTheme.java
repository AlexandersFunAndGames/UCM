package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.UCMClientConfig;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public enum EditorTheme {
	MINECRAFT(List.of("ldlib2:lss/mc.lss", "ucm:lss/minecraft.lss"), "minecraft:default", 0xFFFFFFFF, 0xFFFFFF55, 0xFF5A5A5A, 0xFF3A3A3A, 0xFF46627F, 0xFFA63A22, 0xFFFFFFFF, 0x55FFFF, 0xD88CFF, 0x535353,
		new Syntax(0x55FFFF, 0x55FF55, 0xFFFF55, 0xFF77FF, 0xFF8C1A, 0xAAAAAA), 0xFF000000, 0xAA0000, 0x0A5C0A, 0x2A3FA8),
	DEEPSLATE(List.of("ldlib2:lss/mc.lss", "ucm:lss/minecraft.lss", "ucm:lss/minecraft_deepslate.lss"), "minecraft:default", 0xFFFFFFFF, 0xFFFFFF55, 0xFF38383E, 0xFF6A6A72, 0xFF46627F, 0xFFA63A22, 0xFFFFFFFF,
		0x55FFFF, 0xD88CFF, 0xAAAAAA, new Syntax(0x55FFFF, 0x55FF55, 0xFFFF55, 0xFF77FF, 0xFF8C1A, 0xAAAAAA), 0xFF000000, 0xFF8A8A, 0x7CE660, 0x8FB0FF),
	DARK(List.of("ldlib2:lss/dusk.lss", "ucm:lss/dusk_ucm.lss"), "ldlib2:jetbrains_mono_bold", 0xFFE7EAF2, 0xFFFFC94D, 0xFF222733, 0xFF38415A, 0xFF39465E, 0xFFA63A22, 0xFFFF5C5C, 0x7C9CFF, 0xC79BFF, 0x8A93AA,
		new Syntax(0x7FB4FF, 0x98D982, 0xF0E070, 0xD49BFF, 0xFF9A4D, 0x8A93AA), 0xFF171A21, 0xFF7070, 0x60E060, 0x86A0FF),
	LIGHT(List.of("ldlib2:lss/paper.lss"), "ldlib2:jetbrains_mono_bold", 0xFF1B1E24, 0xFF8A4B00, 0xFFD3D8E1, 0xFFB4C3E6, 0xFF4F6079, 0xFFA63A22, 0xFFD01F1F, 0x2F55B8, 0x8A3FD0, 0x5A6270,
		new Syntax(0x1F4FB8, 0x1E6E1E, 0x776300, 0x8A2BB0, 0xC04A00, 0x5A6270), 0xFFE9ECF1, 0xB02020, 0x1E6E1E, 0x2F55B8);

	public static final int ERROR = 0xFF3030;

	public final List<ResourceLocation> sheets;
	public final ResourceLocation font;
	public final int text, selected, lane, pickedLane, phase, hitPhase, playhead, trail, moved, back;
	public final int faded;
	public final Syntax syntax;
	private final int[] axes;

	EditorTheme(List<String> sheets, String font, int text, int selected, int lane, int pickedLane, int phase, int hitPhase, int playhead, int trail, int moved, int faded, Syntax syntax, int back, int... axes) {
		this.sheets = sheets.stream().map(ResourceLocation::parse).toList();
		this.font = ResourceLocation.parse(font);
		this.text = text;
		this.selected = selected;
		this.lane = lane;
		this.pickedLane = pickedLane;
		this.phase = phase;
		this.hitPhase = hitPhase;
		this.playhead = playhead;
		this.trail = trail;
		this.moved = moved;
		this.faded = faded;
		this.syntax = syntax;
		this.back = back;
		this.axes = axes;
	}

	public record Syntax(int key, int string, int variable, int number, int keyword, int punctuation) {
	}

	public int axis(int axis) {
		return axes[axis];
	}

	public int errorText() {
		return axes[0];
	}

	EditorTheme next() {
		return values()[(ordinal() + 1) % values().length];
	}

	public static EditorTheme current() {
		return UCMClientConfig.EDITOR_THEME.get();
	}
}
