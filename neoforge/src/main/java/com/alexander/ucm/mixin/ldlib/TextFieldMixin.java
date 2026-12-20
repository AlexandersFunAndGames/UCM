package com.alexander.ucm.mixin.ldlib;

import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TextField.class, remap = false)
public abstract class TextFieldMixin {
	@Shadow
	private float displayOffset;

	// an offset from a narrow layout pass stays while the cursor is visible and cuts off the first digit
	@Inject(method = "updateDisplayOffset", at = @At("TAIL"))
	private void ucm$startAtTheLeft(CallbackInfo ci) {
		TextField field = (TextField) (Object) this;
		if (displayOffset == 0 || field.getContentWidth() <= 0 || !Themes.isEditor(field)) return;
		float scale = field.getTextFieldStyle().fontSize() / field.getFont().lineHeight;
		if (field.getFont().getSplitter().stringWidth(field.getStyledLine()) * scale <= field.getContentWidth()) displayOffset = 0;
	}
}
