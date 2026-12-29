package com.alexander.ucm.script.node;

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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;

import javax.annotation.Nullable;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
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
			instance(entity, attribute, where).addOrReplacePermanentModifier(new AttributeModifier(id, value, operation));
			DataStore store = ticks >= 0 ? PlatformHelper.getInstance().dataStore(entity) : PlatformHelper.getInstance().existingDataStore(entity);
			if (store != null) store.timeModifier(attribute, id, ticks);
		};
	}

	private static Holder<Attribute> attribute(Args a) {
		ResourceLocation id = ResourceLocation.tryParse(a.name("attribute"));
		Holder<Attribute> attribute = attribute(a.name("attribute"));
		if (attribute == null) throw a.error("attribute", "unknown attribute '" + id + "'");
		if (a.type("of") == PLAYER && !DefaultAttributes.getSupplier(EntityType.PLAYER).hasAttribute(attribute))
			throw a.error("attribute", "players don't have " + id);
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
