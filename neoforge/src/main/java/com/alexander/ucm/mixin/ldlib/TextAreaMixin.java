package com.alexander.ucm.mixin.ldlib;

import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Cursor;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextArea;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = TextArea.class, remap = false)
public abstract class TextAreaMixin {
	@Shadow
	@Final
	protected List<String> lines;
	@Shadow
	private int selStartLine;
	@Shadow
	private int selStartCol;
	@Shadow
	private int selEndLine;
	@Shadow
	private int selEndCol;
	@Shadow
	private float scrollY;
	@Shadow
	@Final
	public UIElement contentView;

	@Shadow
	public abstract float lineHeight();

	// deleting text mid drag leaves the selection start past the end, and that crashes
	@Inject(method = "setSelection", at = @At("TAIL"))
	private void ucm$clampSelection(Cursor from, Cursor to, CallbackInfo ci) {
		if (lines.isEmpty()) return;
		selStartLine = Mth.clamp(selStartLine, 0, lines.size() - 1);
		selStartCol = Mth.clamp(selStartCol, 0, lines.get(selStartLine).length());
		selEndLine = Mth.clamp(selEndLine, 0, lines.size() - 1);
		selEndCol = Mth.clamp(selEndCol, 0, lines.get(selEndLine).length());
	}

	// 2 is the gap above the first line
	@Inject(method = "getCursorUnderMouse", at = @At("RETURN"), cancellable = true)
	private void ucm$pastTheEnds(double mouseX, double mouseY, CallbackInfoReturnable<Cursor> cir) {
		if (lines.isEmpty() || !Themes.isEditor(contentView)) return;
		float y = (float) (mouseY - contentView.getContentY() + scrollY) - 2;
		if (y < 0) cir.setReturnValue(new Cursor(0, 0));
		else if (y >= lines.size() * lineHeight()) cir.setReturnValue(new Cursor(lines.size() - 1, lines.getLast().length()));
	}
}
