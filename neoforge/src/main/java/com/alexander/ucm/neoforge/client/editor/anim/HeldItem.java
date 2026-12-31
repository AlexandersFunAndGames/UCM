package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.alexander.ucm.neoforge.client.move.ClientAttacks;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

final class HeldItem extends Browser {
	private record Listed(ItemStack stack, Component name, String searched) {
	}

	private static final IGuiTexture HAND = Themes.sprite("empty_hand");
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
	private ItemStack shown = ItemStack.EMPTY;

	HeldItem(AnimationScreen screen) {
		super(64, 60);
		this.screen = screen;
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.item.tooltip")));
		// the theme's padding leaves the icon no room
		button.layout(l -> l.widthPercent(100).height(20).paddingAll(2).gapAll(2));
		button.addChildAt(new Icon(() -> shown).layout(l -> l.width(16).height(16).flexShrink(0)), 0);
		layout(l -> l.width(120)).addChild(button);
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
		shown = screen.mob() == null ? player() : mob();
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
				.sorted(Comparator.comparing(item -> item.name().getString()))
				.toList();
		}
		return all;
	}

	private static Listed listed(ItemStack stack) {
		Component name = stack.getHoverName();
		return new Listed(stack, name, (name.getString() + " " + id(stack)).toLowerCase(Locale.ROOT));
	}

	@Override
	protected int nameLines() {
		return 2;
	}

	@Override
	protected List<Category> categories() {
		return List.of(new Category("suggested", Component.translatable("ucm.animator.browser.suggested"), this::suggested),
			new Category("weapons", Component.translatable("ucm.animator.item.weapons"), this::weapons),
			new Category(ALL, Component.translatable("ucm.animator.item.all"), this::everything));
	}

	// a search also finds your own item and no item
	private List<Tile> everything() {
		Stream<Tile> every = all().stream().map(this::tile);
		return (search.getText().isBlank() ? every : Stream.concat(choices(), every)).toList();
	}

	private Stream<Tile> choices() {
		Inventory inventory = Minecraft.getInstance().player.getInventory();
		return Stream.of(
			tile(Component.translatable("ucm.animator.item.own"), inventory.getSelected(), picked == null && (chosen || screen.mob() == null), () -> pick(null)),
			tile(Component.translatable("ucm.animator.item.empty"), ItemStack.EMPTY, picked != null && picked.isEmpty(), () -> pick(ItemStack.EMPTY)));
	}

	private List<Tile> suggested() {
		Inventory inventory = Minecraft.getInstance().player.getInventory();
		// the held one is already first
		Stream<Tile> hotbar = IntStream.range(0, Inventory.getSelectionSize()).filter(slot -> slot != inventory.selected).mapToObj(inventory::getItem)
			.filter(stack -> !stack.isEmpty()).map(stack -> tile(listed(stack.copy())));
		return Stream.concat(choices(), hotbar).toList();
	}

	private List<Tile> weapons() {
		Stream<Weapon.Items> asked = Stream.concat(
			ClientMoves.moves().weapons().stream().flatMap(weapon -> Stream.of(weapon.items(), weapon.offhand())),
			ClientAttacks.attacks().attacks().values().stream().flatMap(attack -> Stream.of(attack.holding(), attack.offhand())));
		return asked.filter(Objects::nonNull).flatMap(HeldItem::stacks)
			.collect(Collectors.toMap(stack -> List.of(stack.getItem(), stack.getComponentsPatch()), Function.identity(), (a, b) -> a)).values().stream()
			.map(HeldItem::listed).sorted(Comparator.comparing(item -> item.name().getString())).map(this::tile).toList();
	}

	static Stream<ItemStack> stacks(Weapon.Items items) {
		Stream<Item> tagged = items.tags().stream()
			.flatMap(tag -> StreamSupport.stream(BuiltInRegistries.ITEM.getTagOrEmpty(tag).spliterator(), false)).map(Holder::value);
		Stream<ItemStack> special = items.special().stream().flatMap(each -> stacks(each.of()).peek(stack -> stack.applyComponents(each.components())));
		return Stream.concat(Stream.concat(items.ids().stream(), tagged).map(Item::getDefaultInstance), special);
	}

	private Tile tile(Listed item) {
		boolean current = picked != null && ItemStack.isSameItemSameComponents(picked, item.stack());
		return new Tile(id(item.stack()), item.name(), List.of(), item.searched(), current, () -> new Icon(() -> item.stack()), () -> pick(item.stack()));
	}

	private Tile tile(Component name, ItemStack stack, boolean current, Runnable pick) {
		String searched = (name.getString() + " " + stack.getHoverName().getString() + " " + id(stack)).toLowerCase(Locale.ROOT);
		return new Tile(id(stack), name, List.of(), searched, current, () -> new Icon(() -> stack), pick);
	}

	private static String id(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}

	static final class Icon extends UIElement {
		private final Supplier<ItemStack> stack;
		private final IGuiTexture empty;

		Icon(Supplier<ItemStack> stack) {
			this(stack, HAND);
		}

		Icon(Supplier<ItemStack> stack, IGuiTexture empty) {
			this.stack = stack;
			this.empty = empty;
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			int size = Math.min(32, (int) Math.min(getContentWidth(), getContentHeight()) / 16 * 16);
			int x = (int) (getContentX() + (getContentWidth() - size) / 2), y = (int) (getContentY() + (getContentHeight() - size) / 2);
			if (stack.get().isEmpty()) {
				context.drawTexture(empty, x, y, size, size);
				return;
			}
			PoseStack pose = context.graphics.pose();
			pose.pushPose();
			pose.translate(x, y, 0);
			pose.scale(size / 16F, size / 16F, 1);
			// items draw 150 in front, that goes through a popup on top. only the pose, or blocks lose their shading
			pose.last().pose().scale(1, 1, 1 / 200F);
			context.graphics.renderItem(stack.get(), 0, 0);
			pose.popPose();
		}
	}
}
