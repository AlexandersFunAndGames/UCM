package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.EditorClient;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Unique
	private boolean ucm$clicked;

	@Inject(method = "onPress", at = @At("HEAD"))
	private void ucm$startClick(CallbackInfo ci) {
		ucm$clicked = true;
	}

	@Inject(method = "onPress", at = @At("RETURN"))
	private void ucm$endClick(CallbackInfo ci) {
		ucm$clicked = false;
	}

	// the game thinks it has focus while the editor's window does, a respawn would grab the mouse
	@Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
	private void ucm$leaveMouse(CallbackInfo ci) {
		if (EditorClient.windowFocused && !ucm$clicked) ci.cancel();
	}
}
