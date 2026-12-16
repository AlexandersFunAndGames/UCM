package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class EntityMixin {
	@ModifyReturnValue(method = "fireImmune", at = @At("RETURN"))
	private boolean ucm$fireImmune(boolean original) {
		return Behavior.FIRE_IMMUNE.apply((Entity) (Object) this, original);
	}

	@WrapOperation(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isPushable()Z"))
	private boolean ucm$pushable(Entity entity, Operation<Boolean> original) {
		return Behavior.PUSHABLE.apply(entity, original.call(entity));
	}

	// LocalPlayer overrides canSpawnSprintParticle, wrap the caller instead
	@WrapOperation(method = "baseTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;canSpawnSprintParticle()Z"))
	private boolean ucm$sprintParticles(Entity entity, Operation<Boolean> original) {
		return Behavior.SPRINT_PARTICLES.apply(entity, original.call(entity));
	}

	// getPercentFrozen divides by this
	@ModifyReturnValue(method = "getTicksRequiredToFreeze", at = @At("RETURN"))
	private int ucm$ticksToFreeze(int original) {
		return Math.max(1, (int) Behavior.TICKS_TO_FREEZE.apply((Entity) (Object) this, original));
	}

	@ModifyReturnValue(method = "getBlockJumpFactor", at = @At("RETURN"))
	private float ucm$blockJumpFactor(float original) {
		return (float) Behavior.BLOCK_JUMP_FACTOR.apply((Entity) (Object) this, original);
	}
}
