package com.alexander.ucm.mixin.ldlib;

import com.alexander.ucm.neoforge.client.editor.Themes;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

// with nothing to scroll ldlib divides by zero and jumps to the end
// priority 900 runs before Ember's Questing's mixin, which always returns
@Mixin(value = ScrollerView.class, remap = false, priority = 900)
public abstract class ScrollerViewMixin {
	@Shadow
	@Final
	public UIElement viewPort;

	@Shadow
	public abstract float getContainerWidth();

	@Shadow
	public abstract float getContainerHeight();

	@ModifyReturnValue(method = "horizontalClamp", at = @At("RETURN"))
	private float ucm$scrollX(float step) {
		return ucm$scroll(step, getContainerWidth() - viewPort.getContentWidth());
	}

	@ModifyReturnValue(method = "verticalClamp", at = @At("RETURN"))
	private float ucm$scrollY(float step) {
		return ucm$scroll(step, getContainerHeight() - viewPort.getContentHeight());
	}

	@Unique
	private float ucm$scroll(float step, float hidden) {
		if (!Themes.isEditor(viewPort)) return step;
		if (hidden <= 0) return 0;
		return step * (KeyState.isAltDown() ? 7.5F : 2.5F);
	}
}
