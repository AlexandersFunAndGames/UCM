package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

final class HeldItem extends SearchList {
	private static final ItemStack SWORD = new ItemStack(Items.IRON_SWORD);
	@Nullable
	private static ItemStack picked;
	private static boolean chosen;
	@Nullable
	private static ItemStack standIn;
	@Nullable
	private static ItemStack offStandIn;

	private final AnimationScreen screen;
	private List<ItemStack> items = List.of();

	HeldItem(AnimationScreen screen) {
		this.screen = screen;
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.item.tooltip")));
		button.layout(l -> l.widthPercent(100));
		layout(l -> l.width(84)).addChild(button);
	}

	static ItemStack player() {
		if (picked != null) return picked;
		return standIn == null ? Minecraft.getInstance().player.getMainHandItem() : standIn;
	}

	static ItemStack off() {
		return offStandIn == null ? Minecraft.getInstance().player.getOffhandItem() : offStandIn;
	}

	static ItemStack mob() {
		return chosen ? player() : SWORD;
	}

	void refresh() {
		standIn = null;
		offStandIn = null;
		if (screen.mob() == null) fillHands();
		setDisplay(screen.mob() == null || screen.preview().bones().contains("right_item"));
		ItemStack shown = screen.mob() == null ? player() : mob();
		name(shown.isEmpty() ? Component.translatable("ucm.animator.item.empty") : shown.getHoverName());
	}

	private void fillHands() {
		Moves open = screen.drafts.open();
		Weapon weapon = shownWith(open);
		if (weapon != null && !chosen && !weapon.matches(player())) standIn = first(weapon.items());
		offStandIn = otherHand(open, weapon);
		Weapon used = open.weapon(player(), off());
		if (used != null && used.twoHanded()) offStandIn = ItemStack.EMPTY;
	}

	@Nullable
	private Weapon shownWith(Moves open) {
		ItemStack main = player(), off = off();
		Comparator<Weapon> listed = Comparator.comparing(w -> !w.id().equals(screen.entry().weapon()));
		return screen.drafts.weapons().stream().filter(this::hasAttack)
			.min(Comparator.comparing((Weapon w) -> !w.matches(main)).thenComparing(listed).thenComparing(w -> !open.fits(w, off)).thenComparing(Weapon::id)).orElse(null);
	}

	@Nullable
	private ItemStack otherHand(Moves open, @Nullable Weapon weapon) {
		if (weapon != null && !open.fits(weapon, off())) return stacks(weapon.offhand()).filter(stack -> open.fits(weapon, stack)).findFirst().orElse(null);
		return (weapon == null || weapon.offhand() == null) && off().isEmpty() && hitsWithOff() ? player().copy() : null;
	}

	private boolean hitsWithOff() {
		return screen.attack() != null && screen.attack().move().phases().stream().flatMap(phase -> phase.hits().stream()).anyMatch(hit -> hit.hand() == InteractionHand.OFF_HAND);
	}

	@Nullable
	static ItemStack first(Weapon.Items items) {
		return stacks(items).findFirst().orElse(null);
	}

	static Stream<ItemStack> stacks(Weapon.Items items) {
		Stream<Item> plain = Stream.concat(items.ids().stream(), items.tags().stream().flatMap(tag -> StreamSupport.stream(BuiltInRegistries.ITEM.getTagOrEmpty(tag).spliterator(), false)).map(Holder::value));
		return Stream.concat(plain.map(Item::getDefaultInstance), special(items));
	}

	private static Stream<ItemStack> special(Weapon.Items items) {
		return items.special().stream().flatMap(each -> stacks(each.of()).peek(stack -> stack.applyComponents(each.components())));
	}

	static void own() {
		picked = null;
		chosen = false;
	}

	private void pick(@Nullable ItemStack stack) {
		picked = stack;
		chosen = true;
		screen.refreshValues();
	}

	static List<ItemStack> all() {
		return BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR).map(Item::getDefaultInstance).sorted(Comparator.comparing(stack -> stack.getHoverName().getString())).toList();
	}

	@Override
	void show() {
		items = all();
		super.show();
	}

	@Override
	protected void fill() {
		Inventory inventory = Minecraft.getInstance().player.getInventory();
		Component own = Component.translatable("ucm.animator.item.own");
		if (matches(own.getString())) row(own, id(inventory.getSelected()), picked == null && (chosen || screen.mob() == null && standIn == null), 2, () -> pick(null));
		rows("ucm.animator.item.hotbar", IntStream.range(0, Inventory.getSelectionSize()).mapToObj(inventory::getItem).filter(stack -> !stack.isEmpty()).map(ItemStack::copy));
		List<Weapon> weapons = screen.drafts.weapons().stream().filter(this::hasAttack).toList();
		List<ItemStack> special = new ArrayList<>();
		weapons.stream().flatMap(weapon -> special(weapon.items())).filter(stack -> special.stream().noneMatch(each -> ItemStack.isSameItemSameComponents(each, stack))).forEach(special::add);
		rows("ucm.animator.item.weapon", Stream.concat(special.stream(), items.stream().filter(stack -> weapons.stream().anyMatch(weapon -> weapon.matches(stack)))));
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
		ItemStack current = picked == null ? standIn : picked;
		found.stream().limit(MOST).forEach(stack -> row(stack.getHoverName(), id(stack), current != null && ItemStack.isSameItemSameComponents(current, stack), 8, () -> pick(stack)));
		if (found.size() > MOST) note("ucm.animator.search.more");
	}

	private static String id(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}
}
