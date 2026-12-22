package com.alexander.ucm.mixin;

import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Swappable;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.EventHooks;
import org.spongepowered.asm.mixin.Mixin;

import javax.annotation.Nullable;

@Mixin(EventHooks.class)
public abstract class EventHooksMixin {
	// mods refill the hand on this event, hold it back while hands are swapped for an off hand hit
	@WrapMethod(method = "onPlayerDestroyItem")
	private static void ucm$afterTheHit(Player player, ItemStack stack, @Nullable InteractionHand hand, Operation<Void> original) {
		Swappable hands = (Swappable) player;
		if (hand == null || !hands.ucm$swapped()) {
			original.call(player, stack, hand);
			return;
		}
		InteractionHand real = Hits.slot(player, hand);
		hands.ucm$waiting().add(() -> original.call(player, stack, real));
	}
}
