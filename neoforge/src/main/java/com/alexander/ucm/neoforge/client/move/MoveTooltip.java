package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.move.Weapon;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

public final class MoveTooltip {
	public static void add(ItemTooltipEvent event) {
		// creative search builds tooltips off thread, without a player
		if (event.getEntity() == null) return;
		ItemStack stack = event.getItemStack(), off = event.getEntity().getOffhandItem();
		Weapon weapon = ClientMoves.moves().weapon(stack, stack == off ? event.getEntity().getMainHandItem() : off);
		if (weapon == null || !weapon.twoHanded()) return;
		event.getToolTip().add(Component.empty());
		event.getToolTip().add(Component.translatable("ucm.tooltip.two_handed").withStyle(ChatFormatting.GRAY));
	}

	private MoveTooltip() {
	}
}
