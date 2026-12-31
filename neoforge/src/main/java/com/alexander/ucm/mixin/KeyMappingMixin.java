package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.EditorKeys;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
	// neoforge calls an equal key a clash even when the contexts never meet
	@Inject(method = "same", at = @At("HEAD"), cancellable = true)
	private void ucm$keepEditorKeysApart(KeyMapping other, CallbackInfoReturnable<Boolean> cir) {
		KeyMapping self = (KeyMapping) (Object) this;
		if ((self.getKeyConflictContext() == EditorKeys.CONTEXT) != (other.getKeyConflictContext() == EditorKeys.CONTEXT)) cir.setReturnValue(false);
	}
}
