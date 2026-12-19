package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class HeldItem extends SearchList {
	private static final ItemStack SWORD = new ItemStack(Items.IRON_SWORD);
	@Nullable
	private static ItemStack picked;
	private static boolean chosen;

	private final AnimationScreen screen;
	private List<ItemStack> items = List.of();

	HeldItem(AnimationScreen screen) {
		this.screen = screen;
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.item.tooltip")));
		button.layout(l -> l.widthPercent(100));
		layout(l -> l.width(84)).addChild(button);
	}

	static ItemStack player() {
		return picked == null ? Minecraft.getInstance().player.getMainHandItem() : picked;
	}

	static ItemStack mob() {
		return chosen ? player() : SWORD;
	}

	void refresh() {
		setDisplay(screen.mob() == null || screen.preview().bones().contains("right_item"));
		ItemStack shown = screen.mob() == null ? player() : mob();
		name(shown.isEmpty() ? Component.translatable("ucm.animator.item.empty") : shown.getHoverName());
	}

	private void pick(@Nullable ItemStack stack) {
		picked = stack;
		chosen = true;
		refresh();
		screen.refreshValues();
	}

	@Override
	void show() {
		items = BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR).map(Item::getDefaultInstance).sorted(Comparator.comparing(stack -> stack.getHoverName().getString())).toList();
		super.show();
	}

	@Override
	protected void fill() {
		Inventory inventory = Minecraft.getInstance().player.getInventory();
		Component own = Component.translatable("ucm.animator.item.own");
		if (matches(own.getString())) row(own, id(inventory.getSelected()), picked == null && (chosen || screen.mob() == null), 2, () -> pick(null));
		rows("ucm.animator.item.hotbar", IntStream.range(0, Inventory.getSelectionSize()).mapToObj(inventory::getItem).filter(stack -> !stack.isEmpty()).map(ItemStack::copy));
		List<Weapon> weapons = ClientMoves.moves().weapons().stream().filter(this::hasAttack).toList();
		rows("ucm.animator.item.weapon", items.stream().filter(stack -> weapons.stream().anyMatch(weapon -> weapon.matches(stack))));
		if (search.getText().isBlank()) note("ucm.animator.item.type");
		else rows("ucm.animator.item.all", items.stream());
	}

	private boolean hasAttack(Weapon weapon) {
		Entry open = screen.entry();
		return open != null && open.move() != null && Stream.of(weapon.attacks(), weapon.sprint(), weapon.jump(), weapon.air(), weapon.sneak(), weapon.keys().values())
			.flatMap(Collection::stream).map(Move::id).anyMatch(open.move()::equals);
	}

	private void rows(String group, Stream<ItemStack> stacks) {
		List<ItemStack> found = stacks.filter(stack -> matches(stack.getHoverName().getString() + " " + id(stack))).toList();
		if (found.isEmpty()) return;
		header(Component.translatable(group));
		found.stream().limit(MOST).forEach(stack -> row(stack.getHoverName(), id(stack), picked != null && ItemStack.isSameItemSameComponents(picked, stack), 8, () -> pick(stack)));
		if (found.size() > MOST) note("ucm.animator.search.more");
	}

	private static String id(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}
}
