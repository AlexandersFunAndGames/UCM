package com.alexander.ucm.mixin;

import com.alexander.ucm.ai.AiEdit;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSkeleton.class)
public abstract class AbstractSkeletonMixin {
	@Inject(method = "reassessWeaponGoal", at = @At("TAIL"))
	private void ucm$reapplyAiEdits(CallbackInfo ci) {
		AiEdit.reapply((AbstractSkeleton) (Object) this);
	}
}
