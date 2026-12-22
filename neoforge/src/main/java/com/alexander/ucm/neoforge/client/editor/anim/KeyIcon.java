package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Easing;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

enum KeyIcon {
	LINEAR, IN, OUT, IN_OUT, SMOOTH, STEP;

	final ResourceLocation sprite, picked;

	KeyIcon() {
		String name = ordinal() == 0 ? "editor/keyframe" : "editor/keyframe_" + name().toLowerCase(Locale.ROOT);
		sprite = Constants.id(name);
		picked = Constants.id(name + "_selected");
	}

	static KeyIcon of(Easing easing) {
		return switch (easing) {
			case LINEAR -> LINEAR;
			case STEP -> STEP;
			case CATMULLROM -> SMOOTH;
			default -> switch (easing.shape()) {
				case IN -> IN;
				case OUT -> OUT;
				case IN_OUT -> IN_OUT;
			};
		};
	}
}
