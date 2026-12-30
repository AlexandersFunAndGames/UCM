package com.alexander.ucm.script.node;

import com.alexander.ucm.mixin.AttributeInstanceAccessor;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.store.DataStore;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ITEM_STACK;
import static com.alexander.ucm.script.ValueType.LIVING;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.PLAYER;

public final class Modifiers {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("add_modifier", NodeType.action().in("of", LIVING).id("attribute", IdKind.ATTRIBUTE).id("modifier").in("amount", NUMBER).id("operation", IdKind.OPERATION)
			.optional("duration", NUMBER).side(Side.SERVER)
			.build(Modifiers::add));
		r.accept("remove_modifier", NodeType.action().in("of", LIVING).id("attribute", IdKind.ATTRIBUTE).id("modifier").side(Side.SERVER).build(a -> {
			Holder<Attribute> attribute = attribute(a);
			ResourceLocation id = a.id("modifier");
			ValueNode<?> of = a.value("of");
			Where where = a.where();
			return (ActionNode) c -> {
				LivingEntity entity = entity(of, c, where);
				instance(entity, attribute, where).removeModifier(id);
				DataStore store = PlatformHelper.getInstance().existingDataStore(entity);
				if (store != null) store.timeModifier(attribute, id, -1);
			};
		}));
		r.accept("has_modifier", NodeType.value(BOOLEAN).in("of", LIVING).id("attribute", IdKind.ATTRIBUTE).id("modifier").side(Side.SERVER).build(a -> {
			Holder<Attribute> attribute = attribute(a);
			ResourceLocation id = a.id("modifier");
			ValueNode<?> of = a.value("of");
			Where where = a.where();
			return (BoolNode) c -> instance(entity(of, c, where), attribute, where).hasModifier(id);
		}));
		r.accept("attribute", NodeType.value(NUMBER).in("of", LIVING).id("attribute", IdKind.ATTRIBUTE).side(Side.SERVER).build(a -> {
			Holder<Attribute> attribute = attribute(a);
			ValueNode<?> of = a.value("of");
			Where where = a.where();
			return (NumberNode) c -> instance(entity(of, c, where), attribute, where).getValue();
		}));
		r.accept("add_item_modifier", NodeType.action().in("item", ITEM_STACK).id("attribute", IdKind.ATTRIBUTE).id("modifier").in("amount", NUMBER)
			.id("operation", IdKind.OPERATION).optional("slot", IdKind.SLOT_GROUP).side(Side.SERVER).build(Modifiers::addToItem));
		r.accept("remove_item_modifier", NodeType.action().in("item", ITEM_STACK).id("attribute", IdKind.ATTRIBUTE).optionalId("modifier")
			.side(Side.SERVER).build(Modifiers::removeFromItem));
		r.accept("item_modifier", NodeType.value(NUMBER).in("item", ITEM_STACK).id("attribute", IdKind.ATTRIBUTE).id("modifier").build(a -> {
			Holder<Attribute> attribute = known(a);
			ResourceLocation id = a.id("modifier");
			ValueNode<?> item = a.value("item");
			return (NumberNode) c -> {
				for (ItemAttributeModifiers.Entry entry : shown((ItemStack) item.eval(c)).modifiers()) {
					if (entry.matches(attribute, id)) return entry.modifier().amount();
				}
				return 0;
			};
		}));
	}

	private static ActionNode add(Args a) {
		Holder<Attribute> attribute = attribute(a);
		ResourceLocation id = a.id("modifier");
		AttributeModifier.Operation operation = operation(a);
		NumberNode amount = a.number("amount");
		NumberNode duration = a.has("duration") ? a.number("duration") : null;
		ValueNode<?> of = a.value("of");
		Where where = a.where();
		return c -> {
			LivingEntity entity = entity(of, c, where);
			double value = amount.eval(c);
			if (!Double.isFinite(value)) throw new ScriptException("modifier amount can't be " + value, where);
			int ticks = -1;
			if (duration != null) {
				double seconds = duration.eval(c);
				if (!(seconds > 0)) throw new ScriptException("duration has to be above 0, got " + seconds, where);
				ticks = (int) Math.ceil(seconds * 20);
			}
			AttributeInstance instance = instance(entity, attribute, where);
			AttributeModifier modifier = new AttributeModifier(id, value, operation);
			// replacing it with the same one still sends the attribute again
			AttributeModifier saved = ((AttributeInstanceAccessor) instance).ucm$permanentModifiers().get(id);
			if (!modifier.equals(saved) || !modifier.equals(instance.getModifier(id))) instance.addOrReplacePermanentModifier(modifier);
			DataStore store = ticks >= 0 ? PlatformHelper.getInstance().dataStore(entity) : PlatformHelper.getInstance().existingDataStore(entity);
			if (store != null) store.timeModifier(attribute, id, ticks);
		};
	}

	private static ActionNode addToItem(Args a) {
		Holder<Attribute> attribute = known(a);
		ResourceLocation id = a.id("modifier");
		AttributeModifier.Operation operation = operation(a);
		NumberNode amount = a.number("amount");
		ValueNode<?> item = a.value("item");
		ValueNode<?> slot = a.has("slot") ? a.value("slot") : null;
		String literal = a.literal("slot");
		if (literal != null && slotGroup(literal) == null) throw a.error("slot", "unknown slot '" + literal + "'");
		Where where = a.where();
		return c -> {
			ItemStack stack = (ItemStack) item.eval(c);
			double value = amount.eval(c);
			if (!Double.isFinite(value)) throw new ScriptException("modifier amount can't be " + value, where);
			EquipmentSlotGroup group = EquipmentSlotGroup.MAINHAND;
			if (slot != null) {
				String name = (String) slot.eval(c);
				group = slotGroup(name);
				if (group == null) throw new ScriptException("unknown slot '" + name + "'", where);
			}
			if (stack.isEmpty()) return;
			stack.set(DataComponents.ATTRIBUTE_MODIFIERS,
				shown(stack).withModifierAdded(attribute, new AttributeModifier(id, value, operation), group));
		};
	}

	@Nullable
	private static EquipmentSlotGroup slotGroup(String name) {
		for (EquipmentSlotGroup group : EquipmentSlotGroup.values()) {
			if (group.getSerializedName().equals(name)) return group;
		}
		return null;
	}

	private static ActionNode removeFromItem(Args a) {
		Holder<Attribute> attribute = known(a);
		ResourceLocation id = a.has("modifier") ? a.id("modifier") : null;
		ValueNode<?> item = a.value("item");
		return c -> {
			ItemStack stack = (ItemStack) item.eval(c);
			ItemAttributeModifiers shown = shown(stack);
			List<ItemAttributeModifiers.Entry> kept = new ArrayList<>(shown.modifiers());
			List<ItemAttributeModifiers.Entry> removed = kept.stream()
				.filter(entry -> entry.attribute().equals(attribute) && (id == null || entry.modifier().is(id))).toList();
			if (removed.isEmpty()) return;
			kept.removeAll(removed);
			// an empty list shows the item's defaults again, so leave one that does nothing
			if (kept.isEmpty() && !PlatformHelper.getInstance().defaultModifiers(stack).modifiers().isEmpty()) {
				ItemAttributeModifiers.Entry last = removed.getFirst();
				kept.add(new ItemAttributeModifiers.Entry(attribute,
					new AttributeModifier(last.modifier().id(), 0, AttributeModifier.Operation.ADD_VALUE), last.slot()));
			}
			stack.set(DataComponents.ATTRIBUTE_MODIFIERS, new ItemAttributeModifiers(kept, shown.showInTooltip()));
		};
	}

	// without the changes other mods make on the fly, those would get saved twice
	private static ItemAttributeModifiers shown(ItemStack stack) {
		ItemAttributeModifiers own = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		return own.modifiers().isEmpty() ? PlatformHelper.getInstance().defaultModifiers(stack) : own;
	}

	private static Holder<Attribute> attribute(Args a) {
		Holder<Attribute> attribute = known(a);
		if (a.type("of") == PLAYER && !DefaultAttributes.getSupplier(EntityType.PLAYER).hasAttribute(attribute))
			throw a.error("attribute", "players don't have " + ResourceLocation.tryParse(a.name("attribute")));
		return attribute;
	}

	private static Holder<Attribute> known(Args a) {
		Holder<Attribute> attribute = attribute(a.name("attribute"));
		if (attribute == null) throw a.error("attribute", "unknown attribute '" + ResourceLocation.tryParse(a.name("attribute")) + "'");
		return attribute;
	}

	@Nullable
	public static Holder<Attribute> attribute(String name) {
		return BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.tryParse(name)).orElse(null);
	}

	private static AttributeModifier.Operation operation(Args a) {
		String name = a.name("operation");
		AttributeModifier.Operation operation = operation(name);
		if (operation == null) throw a.error("operation", unknownOperation(name));
		return operation;
	}

	@Nullable
	public static AttributeModifier.Operation operation(String name) {
		for (AttributeModifier.Operation operation : AttributeModifier.Operation.values()) {
			if (operation.getSerializedName().equals(name)) return operation;
		}
		return null;
	}

	public static String unknownOperation(String name) {
		return "unknown operation '" + name + "', use add_value, add_multiplied_base or add_multiplied_total";
	}

	private static LivingEntity entity(ValueNode<?> of, Ctx c, Where where) {
		LivingEntity entity = (LivingEntity) of.eval(c);
		if (entity == null) throw new ScriptException("there's no entity to use the attributes of", where);
		return entity;
	}

	private static AttributeInstance instance(LivingEntity entity, Holder<Attribute> attribute, Where where) {
		AttributeInstance instance = entity.getAttribute(attribute);
		if (instance == null) throw new ScriptException(entity.getType().toShortString() + " has no " + attribute.getRegisteredName() + " attribute", where);
		return instance;
	}
}
