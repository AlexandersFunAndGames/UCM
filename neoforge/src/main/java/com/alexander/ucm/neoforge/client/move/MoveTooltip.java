package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.UCMClientConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

public final class MoveTooltip {
	public static void add(ItemTooltipEvent event) {
		UCMClientConfig.AttackTooltip mode = UCMClientConfig.ATTACK_TOOLTIP.get();
		if (event.getEntity() == null || mode == UCMClientConfig.AttackTooltip.OFF) return;
		ItemStack stack = event.getItemStack(), off = event.getEntity().getOffhandItem();
		Weapon weapon = ClientMoves.moves().weapon(stack, stack == off ? event.getEntity().getMainHandItem() : off);
		if (weapon == null || !weapon.hasMoves() && !weapon.twoHanded()) return;
		List<Component> lines = event.getToolTip();
		lines.add(Component.empty());
		if (weapon.twoHanded()) lines.add(Component.translatable("ucm.tooltip.two_handed").withStyle(ChatFormatting.GRAY));
		if (!weapon.hasMoves()) return;
		if (mode == UCMClientConfig.AttackTooltip.HOLD_SHIFT && !Screen.hasShiftDown()) {
			lines.add(Component.translatable("ucm.tooltip.hold_shift").withStyle(ChatFormatting.DARK_GRAY));
			return;
		}
		combo(lines, "attack", weapon.attacks());
		combo(lines, "sprint", weapon.sprint());
		combo(lines, "jump", weapon.jump());
		combo(lines, "air", weapon.air());
		combo(lines, "sneak", weapon.sneak());
		new TreeMap<>(weapon.keys()).forEach((number, move) -> {
			KeyMapping key = LocalMoves.KEYS[number - 1];
			Component bound = key.isUnbound() ? Component.translatable("ucm.tooltip.unbound", Component.translatable(key.getName())) : key.getTranslatedKeyMessage();
			lines.add(Component.translatable("ucm.tooltip.key", bound, move.title()).withStyle(ChatFormatting.GRAY));
		});
	}

	private static void combo(List<Component> lines, String state, List<Move> moves) {
		if (moves.isEmpty()) return;
		List<Component> names = new ArrayList<>();
		for (int i = 0, run = 1; i < moves.size(); i++, run++) {
			Component name = moves.get(i).title();
			if (i + 1 < moves.size() && name.equals(moves.get(i + 1).title())) continue;
			names.add(run == 1 ? name : Component.translatable("ucm.tooltip.run", name, run));
			run = 0;
		}
		lines.add(Component.translatable("ucm.tooltip." + state, ComponentUtils.formatList(names, Component.literal(", "))).withStyle(ChatFormatting.GRAY));
	}

	private MoveTooltip() {
	}
}
