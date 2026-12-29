package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class HeldItem extends SearchList {
	private record Listed(ItemStack stack, String name, String searched) {
	}

	private static final ItemStack SWORD = new ItemStack(Items.IRON_SWORD);
	@Nullable
	private static ItemStack picked;
	private static boolean chosen;
	@Nullable
	private static ItemStack offStandIn;
	private static List<Listed> all = List.of();
	@Nullable
	private static Language sortedIn;

	private final AnimationScreen screen;

	HeldItem(AnimationScreen screen) {
		this.screen = screen;
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.item.tooltip")));
		button.layout(l -> l.widthPercent(100));
		layout(l -> l.width(84)).addChild(button);
	}

	static ItemStack player() {
		return picked == null ? Minecraft.getInstance().player.getMainHandItem() : picked;
	}

	static ItemStack off() {
		return offStandIn == null ? Minecraft.getInstance().player.getOffhandItem() : offStandIn;
	}

	static ItemStack mob() {
		return chosen ? player() : SWORD;
	}

	void refresh() {
		offStandIn = null;
		if (screen.mob() == null) {
			Weapon used = ClientMoves.moves().weapon(player(), off());
			if (used != null && used.twoHanded()) offStandIn = ItemStack.EMPTY;
		}
		setDisplay(screen.mob() == null || screen.preview().bones().contains("right_item"));
		ItemStack shown = screen.mob() == null ? player() : mob();
		name(shown.isEmpty() ? Component.translatable("ucm.animator.item.empty") : shown.getHoverName());
	}

	private void pick(@Nullable ItemStack stack) {
		picked = stack;
		chosen = true;
		screen.refreshValues();
	}

	// a resource or language reload makes a new Language
	private static List<Listed> all() {
		if (sortedIn != Language.getInstance()) {
			sortedIn = Language.getInstance();
			all = BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR).map(item -> listed(item.getDefaultInstance()))
				.sorted(Comparator.comparing(Listed::name))
				.toList();
		}
		return all;
	}

	private static Listed listed(ItemStack stack) {
		String name = stack.getHoverName().getString();
		return new Listed(stack, name, (name + " " + id(stack)).toLowerCase(Locale.ROOT));
	}

	@Override
	protected void fill() {
		Inventory inventory = Minecraft.getInstance().player.getInventory();
		Component own = Component.translatable("ucm.animator.item.own");
		if (matches(own.getString())) row(own, id(inventory.getSelected()), picked == null && (chosen || screen.mob() == null), 2, () -> pick(null));
		Stream<Listed> hotbar = IntStream.range(0, Inventory.getSelectionSize()).mapToObj(inventory::getItem)
			.filter(stack -> !stack.isEmpty()).map(stack -> listed(stack.copy()));
		rows("ucm.animator.item.hotbar", hotbar);
		if (search.getText().isBlank()) note("ucm.animator.item.type");
		else rows("ucm.animator.item.all", all().stream());
	}

	private void rows(String group, Stream<Listed> items) {
		List<ItemStack> found = items.filter(item -> matchesLower(item.searched())).map(Listed::stack).toList();
		if (found.isEmpty()) return;
		header(Component.translatable(group));
		found.stream().limit(MOST).forEach(stack -> {
			boolean current = picked != null && ItemStack.isSameItemSameComponents(picked, stack);
			row(stack.getHoverName(), id(stack), current, 8, () -> pick(stack));
		});
		if (found.size() > MOST) note("ucm.animator.search.more");
	}

	private static String id(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}
}
