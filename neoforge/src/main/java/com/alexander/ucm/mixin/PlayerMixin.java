package com.alexander.ucm.mixin;

import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Swappable;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;

@Mixin(Player.class)
public abstract class PlayerMixin implements Swappable {
	@Unique
	private boolean ucm$swapped;
	@Unique
	private final List<Runnable> ucm$waiting = new ArrayList<>();
	@Unique
	private final Deque<ItemStack> ucm$before = new ArrayDeque<>();

	@Override
	public boolean ucm$swapped() {
		return ucm$swapped;
	}

	@Override
	public void ucm$setSwapped(boolean swapped) {
		ucm$swapped = swapped;
	}

	@Override
	public List<Runnable> ucm$waiting() {
		return ucm$waiting;
	}

	@Override
	public Collection<ItemStack> ucm$before() {
		Player self = (Player) (Object) this;
		return self.level().isClientSide ? ucm$before : List.of(((LivingEntityAccessor) self).ucm$getLastHandItem(EquipmentSlot.MAINHAND));
	}

	// new attack modifiers arrive a round trip late, keep 20 ticks of items
	@Inject(method = "tick", at = @At("HEAD"))
	private void ucm$rememberItem(CallbackInfo ci) {
		Player self = (Player) (Object) this;
		if (!self.isLocalPlayer()) return;
		if (ucm$before.size() == 20) ucm$before.removeFirst();
		ucm$before.addLast(self.getMainHandItem().copy());
	}

	// vanilla empties this slot when the shield breaks
	@ModifyExpressionValue(method = "hurtCurrentlyUsedShield", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getUsedItemHand()Lnet/minecraft/world/InteractionHand;"))
	private InteractionHand ucm$shieldSlot(InteractionHand hand) {
		return Hits.slot((Player) (Object) this, hand);
	}

	// a script can put another item in the hand mid hit, vanilla would wipe it
	@WrapWithCondition(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setItemInHand(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;)V"))
	private boolean ucm$keepOtherItem(Player player, InteractionHand hand, ItemStack stack) {
		return !ucm$swapped || player.getItemInHand(hand).isEmpty();
	}

	// with swapped hands vanilla reports OFF_HAND for the weapon that broke
	@ModifyArg(method = "attack", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/event/EventHooks;onPlayerDestroyItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/InteractionHand;)V"), index = 2)
	private InteractionHand ucm$brokenWeapon(InteractionHand hand) {
		return ucm$swapped ? InteractionHand.MAIN_HAND : hand;
	}

	// the singleplayer client runs attack() on its own thread, only our attack's target counts
	@WrapOperation(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
	private boolean ucm$landed(Entity target, DamageSource source, float amount, Operation<Boolean> original) {
		boolean hurt = original.call(target, source, amount);
		Hits.landed(target, hurt);
		return hurt;
	}

	@WrapWithCondition(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setSprinting(Z)V"))
	private boolean ucm$keepSprint(Player player, boolean sprinting) {
		return Hits.slows(player);
	}

	@WrapWithCondition(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	private boolean ucm$keepSpeed(Player player, Vec3 speed) {
		return Hits.slows(player);
	}
}
