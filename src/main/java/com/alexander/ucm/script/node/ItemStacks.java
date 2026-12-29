package com.alexander.ucm.script.node;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ITEM_STACK;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.LIVING;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.PLAYER;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.TEXT;
import static com.alexander.ucm.script.ValueType.VEC3;

final class ItemStacks {
	private static final Map<String, EquipmentSlot> HANDS = Map.of("main", EquipmentSlot.MAINHAND, "off", EquipmentSlot.OFFHAND);
	private static final Map<String, EquipmentSlot> SLOTS = Arrays.stream(EquipmentSlot.values())
		.collect(Collectors.toMap(EquipmentSlot::getName, Function.identity()));
	// unbreaking rolls once per point
	private static final double MAX_WEAR = 100_000;

	static void register(BiConsumer<String, NodeType> r) {
		r.accept("item", NodeType.value(ITEM_STACK).in("item", IdKind.ITEM_ID).in("count", NUMBER, 1).build(ItemStacks::item));
		r.accept("held_item", NodeType.value(ITEM_STACK).in("of", LIVING).optional("hand", IdKind.HAND)
			.build(a -> equipped(a, "hand", HANDS)));
		r.accept("equipped", NodeType.value(ITEM_STACK).in("of", LIVING).in("slot", IdKind.SLOT)
			.build(a -> equipped(a, "slot", SLOTS)));
		r.accept("inventory", NodeType.value(ValueType.list(ITEM_STACK)).in("of", PLAYER).build(ItemStacks::inventory));
		r.accept("item_is", NodeType.value(BOOLEAN).in("stack", ITEM_STACK).in("item", IdKind.ITEM).build(ItemStacks::itemIs));
		r.accept("item_material", NodeType.value(STRING).in("stack", ITEM_STACK).build(a -> {
			ValueNode<?> stack = a.value("stack");
			return (ValueNode<String>) c -> {
				ResourceLocation material = Materials.of((ItemStack) stack.eval(c));
				return material == null ? "" : material.toString();
			};
		}));
		r.accept("copy_item", NodeType.value(ITEM_STACK).in("stack", ITEM_STACK).build(a -> {
			ValueNode<?> stack = a.value("stack");
			return (ValueNode<ItemStack>) c -> ((ItemStack) stack.eval(c)).copy();
		}));
		r.accept("give_item", NodeType.action().in("to", LIVING).in("stack", ITEM_STACK).side(Side.SERVER).build(ItemStacks::give));
		r.accept("set_equipped", NodeType.action().in("of", LIVING).in("slot", IdKind.SLOT).in("stack", ITEM_STACK)
			.side(Side.SERVER).build(ItemStacks::setEquipped));
		r.accept("drop_item", NodeType.action().in("level", LEVEL).in("at", VEC3).in("stack", ITEM_STACK)
			.side(Side.SERVER).build(ItemStacks::drop));
		r.accept("use_up", NodeType.action().in("stack", ITEM_STACK).in("count", NUMBER, 1).side(Side.SERVER).build(ItemStacks::useUp));
		r.accept("damage_item", NodeType.action().in("stack", ITEM_STACK).in("amount", NUMBER, 1).in("by", LIVING)
			.side(Side.SERVER).build(ItemStacks::damage));
		r.accept("set_cooldown", NodeType.action().in("player", PLAYER).in("item", IdKind.ITEM_ID).in("seconds", NUMBER)
			.side(Side.SERVER).build(ItemStacks::cooldown));
	}

	// ItemStack.EMPTY is shared, refuses keeps the setters off it
	static void properties(BiConsumer<String, Property> p) {
		p.accept("id", Property.of(ITEM_STACK, STRING, (ItemStack s) -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), null));
		p.accept("count", Property.number(ITEM_STACK, ItemStack::getCount, (ItemStack s, double count) -> s.setCount((int) count))
			.refuses((ItemStack s, Double count) -> {
				if (s.isEmpty()) return "there's no item to count";
				if (count < 0) return "count can't be below 0";
				return count <= s.getMaxStackSize() ? null : tooMany(s.getItem(), s.getMaxStackSize());
			}));
		p.accept("max_count", Property.number(ITEM_STACK, ItemStack::getMaxStackSize, null));
		p.accept("damage", Property.number(ITEM_STACK, ItemStack::getDamageValue, (ItemStack s, double damage) -> s.setDamageValue((int) damage))
			.refuses((ItemStack s, Double damage) -> {
				if (s.isEmpty()) return "there's no item to damage";
				return s.isDamageableItem() ? null : BuiltInRegistries.ITEM.getKey(s.getItem()) + " has no durability to damage";
			}));
		p.accept("max_damage", Property.number(ITEM_STACK, ItemStack::getMaxDamage, null));
		p.accept("item_name", Property.of(ITEM_STACK, TEXT, ItemStack::getHoverName, null));
		p.accept("item_custom_name", Property.of(ITEM_STACK, TEXT, (ItemStack s) -> s.get(DataComponents.CUSTOM_NAME), (ItemStack s, Component name) -> s.set(DataComponents.CUSTOM_NAME, name))
			.refuses((ItemStack s, Component name) -> s.isEmpty() ? "there's no item to name" : null));
		p.accept("is_empty", Property.bool(ITEM_STACK, ItemStack::isEmpty, null));
		p.accept("enchanted", Property.bool(ITEM_STACK, (ItemStack s) -> s.isEnchanted()
			|| !s.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty(), null));
	}

	private static String tooMany(Item item, int max) {
		return "a stack of " + BuiltInRegistries.ITEM.getKey(item) + " holds at most " + max;
	}

	private static ValueNode<ItemStack> item(Args a) {
		ValueNode<Item> item = itemId(a);
		NumberNode count = a.number("count");
		Where where = a.where();
		return c -> {
			Item i = item.eval(c);
			double n = count.eval(c);
			if (!(n >= 0)) throw new ScriptException("count can't be " + n, where);
			int max = i.getDefaultMaxStackSize();
			if (n > max) throw new ScriptException(tooMany(i, max), where);
			return new ItemStack(i, (int) n);
		};
	}

	private static ValueNode<Item> itemId(Args a) {
		ValueNode<?> item = a.nullable("item", STRING);
		String literal = a.literal("item");
		if (literal != null && byId(literal) == null) throw a.error("item", "unknown item '" + literal + "'");
		Where where = a.where();
		return c -> {
			Object id = item.eval(c);
			Item found = byId(String.valueOf(id));
			if (found == null) throw new ScriptException("unknown item '" + id + "'", where);
			return found;
		};
	}

	@Nullable
	private static Item byId(String text) {
		ResourceLocation id = ResourceLocation.tryParse(text);
		return id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
	}

	private static ValueNode<EquipmentSlot> slot(Args a, String input, Map<String, EquipmentSlot> names) {
		if (!a.has(input)) return c -> EquipmentSlot.MAINHAND;
		ValueNode<?> value = a.nullable(input, STRING);
		String literal = a.literal(input);
		if (literal != null && !names.containsKey(literal)) throw a.error(input, "unknown " + input + " '" + literal + "'");
		Where where = a.where();
		return c -> {
			Object name = value.eval(c);
			EquipmentSlot slot = names.get(String.valueOf(name));
			if (slot == null) throw new ScriptException("unknown " + input + " '" + name + "'", where);
			return slot;
		};
	}

	// the hands are swapped during an off hand hit
	private static EquipmentSlot physical(LivingEntity e, EquipmentSlot slot) {
		if (slot.getType() != EquipmentSlot.Type.HAND) return slot;
		InteractionHand hand = slot == EquipmentSlot.MAINHAND ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
		return LivingEntity.getSlotForHand(Hits.slot(e, hand));
	}

	private static LivingEntity living(Object of, Where where) {
		if (of instanceof LivingEntity living) return living;
		throw new ScriptException("there's nobody there", where);
	}

	private static Player player(Object of, Where where) {
		if (of instanceof Player player) return player;
		throw new ScriptException("there's no player", where);
	}

	private static ValueNode<ItemStack> equipped(Args a, String input, Map<String, EquipmentSlot> names) {
		ValueNode<?> of = a.value("of");
		ValueNode<EquipmentSlot> slot = slot(a, input, names);
		Where where = a.where();
		return c -> {
			LivingEntity e = living(of.eval(c), where);
			return e.getItemBySlot(physical(e, slot.eval(c)));
		};
	}

	private static ValueNode<List<ItemStack>> inventory(Args a) {
		ValueNode<?> of = a.value("of");
		Where where = a.where();
		return c -> {
			Inventory inventory = player(of.eval(c), where).getInventory();
			List<ItemStack> stacks = new ArrayList<>();
			for (int i = 0; i < inventory.getContainerSize(); i++) {
				ItemStack stack = inventory.getItem(i);
				if (!stack.isEmpty()) stacks.add(stack);
			}
			return stacks;
		};
	}

	private static BoolNode itemIs(Args a) {
		ValueNode<?> stack = a.value("stack");
		Predicate<Holder<Item>> item = a.idOrTag("item", BuiltInRegistries.ITEM);
		return c -> item.test(((ItemStack) stack.eval(c)).getItemHolder());
	}

	private static ActionNode give(Args a) {
		ValueNode<?> to = a.value("to"), stack = a.value("stack");
		Where where = a.where();
		return c -> {
			LivingEntity e = living(to.eval(c), where);
			ItemStack given = ((ItemStack) stack.eval(c)).copy();
			if (given.isEmpty()) return;
			if (e instanceof Player player) player.getInventory().add(given);
			// does nothing when it all fit
			e.spawnAtLocation(given);
		};
	}

	private static ActionNode setEquipped(Args a) {
		ValueNode<?> of = a.value("of"), stack = a.value("stack");
		ValueNode<EquipmentSlot> slot = slot(a, "slot", SLOTS);
		Where where = a.where();
		return c -> {
			LivingEntity e = living(of.eval(c), where);
			EquipmentSlot s = slot.eval(c);
			if (s == EquipmentSlot.BODY && !(e instanceof Mob)) throw new ScriptException("only mobs have a body slot", where);
			e.setItemSlot(physical(e, s), ((ItemStack) stack.eval(c)).copy());
		};
	}

	private static ActionNode drop(Args a) {
		ValueNode<?> level = a.value("level"), at = a.value("at"), stack = a.value("stack");
		Map<String, Where> wheres = a.wheres();
		return c -> {
			Level l = (Level) level.eval(c);
			Vec3 pos = Effects.finite("at", (Vec3) at.eval(c), wheres);
			ItemStack dropped = ((ItemStack) stack.eval(c)).copy();
			if (dropped.isEmpty() || !l.hasChunk(SectionPos.blockToSectionCoord(pos.x), SectionPos.blockToSectionCoord(pos.z))) return;
			ItemEntity entity = new ItemEntity(l, pos.x, pos.y, pos.z, dropped);
			entity.setDefaultPickUpDelay();
			l.addFreshEntity(entity);
		};
	}

	private static ActionNode useUp(Args a) {
		ValueNode<?> stack = a.value("stack");
		NumberNode count = a.number("count");
		Where where = a.where();
		return c -> {
			ItemStack s = (ItemStack) stack.eval(c);
			double n = count.eval(c);
			if (!(n >= 0)) throw new ScriptException("count can't be " + n, where);
			if (!s.isEmpty()) s.shrink((int) Math.min(n, s.getCount()));
		};
	}

	private static ActionNode damage(Args a) {
		ValueNode<?> stack = a.value("stack"), by = a.value("by");
		NumberNode amount = a.number("amount");
		Where where = a.where();
		return c -> {
			ItemStack s = (ItemStack) stack.eval(c);
			double n = amount.eval(c);
			LivingEntity e = living(by.eval(c), where);
			if (!(n >= 0)) throw new ScriptException("amount can't be " + n, where);
			if (s.isEmpty()) return;
			ItemStack before = s.copy();
			EquipmentSlot worn = Arrays.stream(EquipmentSlot.values()).filter(slot -> e.getItemBySlot(slot) == s).findFirst().orElse(null);
			s.hurtAndBreak((int) Math.min(n, MAX_WEAR), (ServerLevel) e.level(), e, item -> {
				if (worn == null) return;
				e.onEquippedItemBroken(item, worn);
				if (e instanceof Player player && worn.getType() == EquipmentSlot.Type.HAND) {
					InteractionHand hand = worn == EquipmentSlot.MAINHAND ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
					PlatformHelper.getInstance().itemBroke(player, before, hand);
				}
			});
		};
	}

	private static ActionNode cooldown(Args a) {
		ValueNode<?> player = a.value("player");
		ValueNode<Item> item = itemId(a);
		NumberNode seconds = a.number("seconds");
		Where where = a.where();
		return c -> {
			Player p = player(player.eval(c), where);
			Item i = item.eval(c);
			double s = seconds.eval(c);
			if (!(s >= 0)) throw new ScriptException("seconds can't be " + s, where);
			int ticks = (int) (Math.min(s, Scripts.MAX_SECONDS) * 20);
			if (ticks == 0) p.getCooldowns().removeCooldown(i);
			else p.getCooldowns().addCooldown(i, ticks);
		};
	}
}
