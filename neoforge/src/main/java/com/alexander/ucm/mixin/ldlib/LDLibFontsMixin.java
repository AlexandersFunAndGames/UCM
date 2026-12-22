package com.alexander.ucm.mixin.ldlib;

import com.llamalad7.mixinextras.sugar.Local;
import com.lowdragmc.lowdraglib2.gui.LDLibFonts;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// flex layout puts text on fractional pixels where glyphs drop or double a row, snap it
@Mixin(value = LDLibFonts.class, remap = false)
public class LDLibFontsMixin {
	@Unique
	private static final String DRAW = "drawText(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;Ljava/lang/Object;Ljava/util/function/Supplier;FFIZ)I";

	@ModifyVariable(method = DRAW, at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static float ucm$snapX(float x, @Local(argsOnly = true) GuiGraphics graphics) {
		Matrix4f pose = graphics.pose().last().pose();
		return ucm$snaps(pose) ? ucm$snap(x, pose.m00(), pose.m30()) : x;
	}

	@ModifyVariable(method = DRAW, at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private static float ucm$snapY(float y, @Local(argsOnly = true) GuiGraphics graphics) {
		Matrix4f pose = graphics.pose().last().pose();
		return ucm$snaps(pose) ? ucm$snap(y, pose.m11(), pose.m31()) : y;
	}

	@Unique
	private static boolean ucm$snaps(Matrix4f pose) {
		// ModularUI.active() is only set for separate windows
		ModularUI ui = UISurface.current().isMainWindow() ? ModularUI.of(Minecraft.getInstance().screen) : ModularUI.active();
		if (ui == null || !ui.ui.rootElement.hasClass("ucm_editor")) return false;
		boolean axisAligned = pose.m01() == 0 && pose.m10() == 0 && pose.m02() == 0 && pose.m20() == 0 && pose.m12() == 0 && pose.m21() == 0;
		float line = 9 * pose.m00() * (float) UISurface.current().guiScale();
		return axisAligned && pose.m00() > 0 && pose.m00() == pose.m11() && Math.abs(line - Math.round(line)) <= 0.02f;
	}

	@Unique
	private static float ucm$snap(float value, float scale, float translate) {
		float gui = (float) UISurface.current().guiScale();
		return (Math.round((scale * value + translate) * gui) / gui - translate) / scale;
	}
}
