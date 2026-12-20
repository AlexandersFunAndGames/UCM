package com.alexander.ucm.mixin.ldlib;

import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 1100 runs after Ember's Questing, at z-index 0 dialogs cover the list
@Mixin(value = Selector.class, remap = false, priority = 1100)
public abstract class SelectorMixin {
	@Shadow
	@Final
	public UIElement dialog;

	@Inject(method = "show", at = @At("TAIL"))
	private void ucm$liftList(CallbackInfo ci) {
		UIElement root = dialog.getParent();
		if (root == null || !Themes.isEditor(dialog)) return;
		int top = 1;
		for (UIElement child : root.getChildren()) {
			if (child != dialog && child.isDisplayed()) top = Math.max(top, child.getStyle().zIndex());
		}
		int depth = top + 1;
		dialog.style(s -> s.zIndex(depth));
	}
}
