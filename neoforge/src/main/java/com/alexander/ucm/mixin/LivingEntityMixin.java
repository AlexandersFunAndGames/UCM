package com.alexander.ucm.mixin;

import com.alexander.ucm.move.Combatant;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Rewindable;
import com.alexander.ucm.move.Stunnable;
import com.alexander.ucm.move.Swappable;
import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements Stunnable, Rewindable, Combatant {
	@Unique
	private long ucm$stunnedUntil;
	@Unique
	private long ucm$foughtAt;
	@Unique
	private Vec3[] ucm$past;
	@Unique
	private int ucm$next;

	@Override
	public long ucm$stunnedUntil() {
		return ucm$stunnedUntil;
	}

	@Override
	public void ucm$setStunnedUntil(long until) {
		ucm$stunnedUntil = until;
	}

	@Override
	public long ucm$foughtAt() {
		return ucm$foughtAt;
	}

	@Override
	public void ucm$setFoughtAt(long time) {
		ucm$foughtAt = time;
	}

	@Override
	public Vec3 ucm$was(int ticks) {
		return ucm$past == null ? null : ucm$past[Math.floorMod(ucm$next - ticks, Hits.MAX_REWIND)];
	}

	@Override
	public void ucm$forgetPast() {
		ucm$past = null;
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void ucm$remember(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.level().isClientSide) return;
		if (ucm$past == null) ucm$past = new Vec3[Hits.MAX_REWIND];
		ucm$past[ucm$next] = self.position();
		ucm$next = (ucm$next + 1) % Hits.MAX_REWIND;
	}

	// clients don't know the server swapped hands, they'd break the wrong item
	@ModifyVariable(method = "onEquippedItemBroken", at = @At("HEAD"), argsOnly = true)
	private EquipmentSlot ucm$brokenHand(EquipmentSlot slot) {
		if (!(this instanceof Swappable hands) || !hands.ucm$swapped()) return slot;
		return slot == EquipmentSlot.MAINHAND ? EquipmentSlot.OFFHAND : slot == EquipmentSlot.OFFHAND ? EquipmentSlot.MAINHAND : slot;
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
