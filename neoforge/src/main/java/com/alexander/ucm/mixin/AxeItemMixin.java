package com.alexander.ucm.mixin;

import com.alexander.ucm.platform.PlatformHelper;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AxeItem.class)
public abstract class AxeItemMixin {
	@ModifyExpressionValue(method = "playerHasShieldUseIntent", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
	private static ItemStack ucm$noShield(ItemStack stack, UseOnContext context) {
		return PlatformHelper.getInstance().moves(context.getPlayer()).twoHanded(context.getPlayer()) ? ItemStack.EMPTY : stack;
	}
}
