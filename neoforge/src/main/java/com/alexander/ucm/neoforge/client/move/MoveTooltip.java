package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.PackKeys;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;

public final class MoveTooltip {
	public static void add(ItemTooltipEvent event) {
		// creative search builds tooltips off thread, without a player
		if (event.getEntity() == null) return;
		ItemStack stack = event.getItemStack(), off = event.getEntity().getOffhandItem();
		Weapon weapon = ClientMoves.moves().weapon(stack, stack == off ? event.getEntity().getMainHandItem() : off);
		boolean twoHanded = weapon != null && weapon.twoHanded();
		List<Attack> attacks = UCMClientConfig.ATTACK_TOOLTIPS.get() ? ClientAttacks.attacks().listed(stack) : List.of();
		if (!twoHanded && attacks.isEmpty()) return;
		List<Component> lines = event.getToolTip();
		lines.add(Component.empty());
		if (twoHanded) lines.add(Component.translatable("ucm.tooltip.two_handed").withStyle(ChatFormatting.GRAY));
		if (attacks.isEmpty()) return;
		lines.add(Component.translatable("ucm.tooltip.attacks").withStyle(ChatFormatting.GRAY));
		for (Attack attack : attacks) lines.add(line(attack));
	}

	private static Component line(Attack attack) {
		MutableComponent line = CommonComponents.space().append(attack.name());
		Move.Trigger input = attack.input();
		if (input == null) return line;
		// same names as the input picker in the editor
		if (input.key() == null) {
			return line.append(CommonComponents.space()).append(Component.translatable("ucm.editor.attacks.input." + input.name()).withStyle(ChatFormatting.GRAY));
		}
		String key = PackKeys.name(input.name());
		// a pack key this client doesn't have only has its id
		if (key.equals(input.name())) return line;
		return line.append(CommonComponents.space()).append(Component.literal(key).withStyle(ChatFormatting.GRAY));
	}

	private MoveTooltip() {
	}
}
