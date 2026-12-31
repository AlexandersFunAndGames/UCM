package com.alexander.ucm.neoforge.client.editor.anim;

import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class WornArmor extends Browser {
	private record Piece(ItemStack stack, Component name, String searched, EquipmentSlot slot) {
	}

	private record Outfit(String id, Component name, String searched, ItemStack shown, Map<EquipmentSlot, ItemStack> pieces) {
	}

	private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
	private static final Map<EquipmentSlot, IGuiTexture> EMPTY = Map.of(EquipmentSlot.HEAD, empty("helmet"), EquipmentSlot.CHEST, empty("chestplate"),
		EquipmentSlot.LEGS, empty("leggings"), EquipmentSlot.FEET, empty("boots"));
	// null is the player. a slot that isn't in here has its own armor
	private static final Map<EntityType<?>, Map<EquipmentSlot, ItemStack>> PICKED = new HashMap<>();
	private static List<Piece> pieces = List.of();
	private static List<Outfit> outfits = List.of();
	@Nullable
	private static Language sortedIn;

	private final AnimationScreen screen;

	WornArmor(AnimationScreen screen) {
		super(64, 60);
		this.screen = screen;
		button.setId("armor");
		button.noText().style(s -> s.tooltips(Component.translatable("ucm.animator.armor.tooltip")));
		button.layout(l -> l.widthPercent(100).height(20).paddingAll(2).gapAll(1).flexDirection(FlexDirection.ROW));
		for (EquipmentSlot slot : SLOTS) {
			button.addChild(new HeldItem.Icon(() -> screen.preview().entity() instanceof LivingEntity living ? living.getItemBySlot(slot) : ItemStack.EMPTY, EMPTY.get(slot))
				.layout(l -> l.width(16).height(16).flexShrink(0)));
		}
		layout(l -> l.width(71)).addChild(button);
	}

	static ItemStack player(EquipmentSlot slot, ItemStack own) {
		return PICKED.getOrDefault(null, Map.of()).getOrDefault(slot, own);
	}

	static void dress(LivingEntity mob, EntityType<?> type) {
		PICKED.getOrDefault(type, Map.of()).forEach(mob::setItemSlot);
	}

	void refresh() {
		setDisplay(!(screen.preview() instanceof PreviewMob mob) || mob.showsArmor());
	}

	@Override
	protected int nameLines() {
		return 2;
	}

	@Override
	protected void take(Tile tile) {
		tile.pick().run();
		// moves the mark
		redraw();
		search.focus();
	}

	@Override
	protected List<Category> categories() {
		load();
		return List.of(new Category("sets", Component.translatable("ucm.animator.armor.sets"), () -> Stream.concat(choices(SLOTS), outfits()).toList()),
			slot("head", EquipmentSlot.HEAD), slot("chest", EquipmentSlot.CHEST), slot("legs", EquipmentSlot.LEGS), slot("feet", EquipmentSlot.FEET),
			new Category(ALL, Component.translatable("ucm.animator.armor.all"),
				() -> Stream.of(choices(SLOTS), outfits(), pieces.stream().map(this::tile)).flatMap(tiles -> tiles).toList()));
	}

	private Category slot(String key, EquipmentSlot slot) {
		return new Category(key, Component.translatable("ucm.animator.armor." + key),
			() -> Stream.concat(choices(List.of(slot)), pieces.stream().filter(piece -> piece.slot() == slot).map(this::tile)).toList());
	}

	// mine and none, for one slot or all four
	private Stream<Tile> choices(List<EquipmentSlot> slots) {
		EquipmentSlot shown = slots.size() == 1 ? slots.getFirst() : EquipmentSlot.CHEST;
		Tile none = tile("minecraft:air", Component.translatable("ucm.animator.armor.none"), "", wears(slots, Map.of()),
			() -> ItemStack.EMPTY, shown, () -> wear(slots, Map.of()));
		if (screen.mob() != null) {
			Map<EquipmentSlot, ItemStack> had = had();
			// armor the mob was made with, so it can get it back
			ItemStack first = slots.stream().map(had::get).filter(Objects::nonNull).findFirst().orElse(null);
			if (first == null) return Stream.of(none);
			Tile back = tile(id(first), Component.translatable("ucm.animator.armor.mob"), "", wears(slots, had), () -> first, shown, () -> wear(slots, had));
			return Stream.of(back, none);
		}
		LocalPlayer self = Minecraft.getInstance().player;
		boolean current = slots.stream().allMatch(slot -> picked(slot) == null);
		Tile own = tile(id(self.getItemBySlot(shown)), Component.translatable("ucm.animator.armor.own"), "", current,
			() -> self.getItemBySlot(shown), shown, () -> PICKED.getOrDefault(null, new EnumMap<>(EquipmentSlot.class)).keySet().removeAll(slots));
		return Stream.of(own, none);
	}

	private Stream<Tile> outfits() {
		return outfits.stream().map(outfit -> tile(outfit.id(), outfit.name(), outfit.searched(), wears(SLOTS, outfit.pieces()),
			outfit::shown, EquipmentSlot.CHEST, () -> wear(SLOTS, outfit.pieces())));
	}

	private Tile tile(Piece piece) {
		Map<EquipmentSlot, ItemStack> on = Map.of(piece.slot(), piece.stack());
		List<EquipmentSlot> slots = List.of(piece.slot());
		return tile(id(piece.stack()), piece.name(), piece.searched(), wears(slots, on), piece::stack, piece.slot(), () -> wear(slots, on));
	}

	private Tile tile(String id, Component name, String searched, boolean current, Supplier<ItemStack> stack, EquipmentSlot slot, Runnable pick) {
		return new Tile(id, name, List.of(), (name.getString() + " " + searched).toLowerCase(Locale.ROOT), current,
			() -> new HeldItem.Icon(stack, EMPTY.get(slot)), pick);
	}

	private Map<EquipmentSlot, ItemStack> had() {
		return screen.preview() instanceof PreviewMob mob ? mob.armor() : Map.of();
	}

	// mobs keep what they had until something is picked
	@Nullable
	private ItemStack picked(EquipmentSlot slot) {
		ItemStack own = screen.mob() == null ? null : had().getOrDefault(slot, ItemStack.EMPTY);
		return PICKED.getOrDefault(screen.mob(), Map.of()).getOrDefault(slot, own);
	}

	private boolean wears(List<EquipmentSlot> slots, Map<EquipmentSlot, ItemStack> on) {
		return slots.stream().allMatch(slot -> {
			ItemStack picked = picked(slot);
			return picked != null && ItemStack.isSameItemSameComponents(picked, on.getOrDefault(slot, ItemStack.EMPTY));
		});
	}

	// slots with nothing in on are cleared
	private void wear(List<EquipmentSlot> slots, Map<EquipmentSlot, ItemStack> on) {
		Map<EquipmentSlot, ItemStack> picked = PICKED.computeIfAbsent(screen.mob(), mob -> new EnumMap<>(EquipmentSlot.class));
		slots.forEach(slot -> picked.put(slot, on.getOrDefault(slot, ItemStack.EMPTY)));
	}

	// a resource or language reload makes a new Language
	private static void load() {
		if (sortedIn == Language.getInstance()) return;
		sortedIn = Language.getInstance();
		LocalPlayer self = Minecraft.getInstance().player;
		List<Piece> found = new ArrayList<>();
		Map<Holder<ArmorMaterial>, Map<EquipmentSlot, Piece>> materials = new LinkedHashMap<>();
		for (Item item : BuiltInRegistries.ITEM) {
			ItemStack stack = item.getDefaultInstance();
			for (EquipmentSlot slot : SLOTS) {
				if (stack.isEmpty() || !stack.canEquip(slot, self)) continue;
				Component name = stack.getHoverName();
				Piece piece = new Piece(stack, name, (name.getString() + " " + id(stack)).toLowerCase(Locale.ROOT), slot);
				found.add(piece);
				if (item instanceof ArmorItem armor) materials.computeIfAbsent(armor.getMaterial(), m -> new EnumMap<>(EquipmentSlot.class)).putIfAbsent(slot, piece);
			}
		}
		found.sort(Comparator.comparing(piece -> piece.name().getString()));
		pieces = found;
		outfits = materials.entrySet().stream().map(entry -> outfit(entry.getKey(), entry.getValue()))
			.sorted(Comparator.comparing(outfit -> outfit.name().getString())).toList();
	}

	// named by the words its pieces share, like Diamond
	private static Outfit outfit(Holder<ArmorMaterial> material, Map<EquipmentSlot, Piece> set) {
		Piece first = set.containsKey(EquipmentSlot.CHEST) ? set.get(EquipmentSlot.CHEST) : set.values().iterator().next();
		List<String> shared = new ArrayList<>(List.of(first.name().getString().split(" ")));
		set.values().forEach(piece -> shared.retainAll(List.of(piece.name().getString().split(" "))));
		Component name = set.size() == 1 || shared.isEmpty() ? first.name() : Component.translatable("ucm.animator.armor.set", String.join(" ", shared));
		Map<EquipmentSlot, ItemStack> stacks = new EnumMap<>(EquipmentSlot.class);
		set.forEach((slot, piece) -> stacks.put(slot, piece.stack()));
		String searched = set.values().stream().map(Piece::searched).collect(Collectors.joining(" "));
		return new Outfit(material.unwrapKey().map(key -> key.location().toString()).orElse(id(first.stack())),
			name, searched, first.stack(), stacks);
	}

	private static String id(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}

	private static IGuiTexture empty(String piece) {
		return SpriteTexture.of(ResourceLocation.withDefaultNamespace("textures/item/empty_armor_slot_" + piece + ".png"));
	}
}
