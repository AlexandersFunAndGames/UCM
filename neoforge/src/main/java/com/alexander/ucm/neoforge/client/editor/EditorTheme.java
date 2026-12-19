package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.UCMClientConfig;
import net.minecraft.resources.ResourceLocation;

public enum EditorTheme {
	DARK("dusk", 0xFFE7EAF2, 0xFFFFC94D, 0xFF222733, 0xFF38415A, 0xFF39465E, 0xFFA63A22, 0xFFFF5C5C, 0x7C9CFF,
		0xFF171A21, 0xFF7070, 0x60E060, 0x86A0FF),
	LIGHT("paper", 0xFF1B1E24, 0xFF8A4B00, 0xFFD3D8E1, 0xFFB4C3E6, 0xFF4F6079, 0xFFA63A22, 0xFFD01F1F, 0x2F55B8,
		0xFFE9ECF1, 0xB02020, 0x1E6E1E, 0x2F55B8);

	public final ResourceLocation sheet;
	public final int text, selected, lane, pickedLane, phase, hitPhase, playhead, trail, back;
	private final int[] axes;

	EditorTheme(String sheet, int text, int selected, int lane, int pickedLane, int phase, int hitPhase, int playhead, int trail, int back, int... axes) {
		this.sheet = ResourceLocation.fromNamespaceAndPath("ldlib2", "lss/" + sheet + ".lss");
		this.text = text;
		this.selected = selected;
		this.lane = lane;
		this.pickedLane = pickedLane;
		this.phase = phase;
		this.hitPhase = hitPhase;
		this.playhead = playhead;
		this.trail = trail;
		this.back = back;
		this.axes = axes;
	}

	public int axis(int axis) {
		return axes[axis];
	}

	public static EditorTheme current() {
		return UCMClientConfig.EDITOR_THEME.get();
	}
}
