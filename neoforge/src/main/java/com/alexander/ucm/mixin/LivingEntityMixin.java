package com.alexander.ucm.mixin;

import com.alexander.ucm.move.Stunnable;
import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements Stunnable {
	@Unique
	private long ucm$stunnedUntil;

	@Override
	public long ucm$stunnedUntil() {
		return ucm$stunnedUntil;
	}

	@Override
	public void ucm$setStunnedUntil(long until) {
		ucm$stunnedUntil = until;
	}

	@ModifyExpressionValue(method = "tickDeath", at = @At(value = "CONSTANT", args = "intValue=20"))
	private int ucm$deathDuration(int original) {
		return (int) Behavior.DEATH_DURATION.apply((LivingEntity) (Object) this, original);
	}

	@ModifyReturnValue(method = "isInvertedHealAndHarm", at = @At("RETURN"))
	private boolean ucm$invertedHealAndHarm(boolean original) {
		return Behavior.INVERTED_HEAL_AND_HARM.apply((LivingEntity) (Object) this, original);
	}

	// the swing animation divides by this
	@ModifyReturnValue(method = "getCurrentSwingDuration", at = @At("RETURN"))
	private int ucm$swingDuration(int original) {
		return Math.max(1, (int) Behavior.SWING_DURATION.apply((LivingEntity) (Object) this, original));
	}
}
