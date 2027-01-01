package com.alexander.ucm.mixin.irons_artifice;

import com.alexander.ucm.neoforge.compat.irons_artifice.GunModels;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.redspace.irons_artifice.client.ClientHelper;
import io.redspace.irons_artifice.item.GunItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientHelper.class, remap = false)
public abstract class ClientHelperMixin {
	@WrapOperation(method = "handleGunAnimationPacket", at = @At(value = "INVOKE",
		target = "Lio/redspace/irons_artifice/client/ClientHelper;playClientGunAnimation(Lio/redspace/irons_artifice/item/GunItem;JLjava/lang/String;DDDD)V"))
	private static void ucm$playOurs(GunItem gun, long instance, String name, double speed, double offset, double skipAt, double skipTo,
		Operation<Void> original, @Local LivingEntity holder, @Local ItemStack stack) {
		GunModels.Play ours = GunModels.play(gun, instance, stack, name, speed, holder);
		if (ours == null) original.call(gun, instance, name, speed, offset, skipAt, skipTo);
		else original.call(gun, instance, ours.name(), ours.speed(), offset * ours.stretch(), skipAt * ours.stretch(), skipTo * ours.stretch());
	}

	// inside its own check, which keeps a held button from clicking every tick
	@Inject(method = "handleLocalDryFire", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getGameTime()J", ordinal = 1))
	private static void ucm$dryFire(CallbackInfo ci, @Local(argsOnly = true) Player player) {
		GunModels.dryFire(player);
	}
}
