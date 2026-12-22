package com.alexander.ucm.mixin.dummmmmmy;

import com.alexander.ucm.move.Liftable;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mehvahdjukaar.dummmmmmy.common.TargetDummyEntity")
public abstract class TargetDummyMixin extends Mob implements Liftable {
	@Unique
	private boolean ucm$lifted;
	@Unique
	private long ucm$liftedAt;
	@Unique
	private double ucm$fall;

	protected TargetDummyMixin(EntityType<? extends Mob> type, Level level) {
		super(type, level);
	}

	@Override
	public void ucm$lift() {
		ucm$lifted = true;
		ucm$liftedAt = level().getGameTime();
		ucm$fall = 0;
		// without this a dummy only syncs its position every 40 ticks
		hasImpulse = true;
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void ucm$drop(CallbackInfo ci) {
		if (!ucm$lifted || level().getGameTime() - ucm$liftedAt <= 1) return;
		ucm$fall += 0.08;
		move(MoverType.SELF, new Vec3(0, -ucm$fall, 0));
		hasImpulse = true;
		if (onGround()) ucm$lifted = false;
	}

	// a dummy breaks with no block under its center, one can land on an edge or fence
	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isEmptyBlock(Lnet/minecraft/core/BlockPos;)Z"))
	private boolean ucm$stayWhole(Level level, BlockPos pos, Operation<Boolean> original) {
		return !ucm$lifted && original.call(level, pos) && level.noCollision(this, getBoundingBox().move(0, -1.0E-5, 0));
	}
}
