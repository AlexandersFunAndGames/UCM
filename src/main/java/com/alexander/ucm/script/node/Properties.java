package com.alexander.ucm.script.node;

import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.Node;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.VEC3;

final class Properties {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("get", NodeType.value(ANY).id("property", IdKind.PROPERTY).in("of", ANY)
			.output(a -> property(a).type())
			.build(Properties::get));
		r.accept("set", NodeType.action().id("property", IdKind.PROPERTY).in("of", ANY).in("value", ANY)
			.build(Properties::set));
	}

	private static Property property(Args a) {
		ResourceLocation id = a.id("property");
		Property property = ScriptRegistries.PROPERTIES.get(id);
		if (property == null) throw a.error("property", "unknown property '" + id + "'");
		return property;
	}

	private static Node get(Args a) {
		Property property = property(a);
		ValueNode<?> of = a.value("of", property.owner());
		Where where = a.where();
		if (property.type() == NUMBER) return (NumberNode) c -> property.getNumber(owner(of, c, where));
		if (property.type() == BOOLEAN) return (BoolNode) c -> property.getBool(owner(of, c, where));
		return (ValueNode<Object>) c -> property.get(owner(of, c, where));
	}

	private static ActionNode set(Args a) {
		Property property = property(a);
		if (!property.settable()) throw a.error("property", a.name("property") + " can only be read, not set");
		ValueNode<?> of = a.value("of", property.owner());
		Where where = a.where();
		String name = a.name("property");
		double limit = property.limit();
		if (property.type() == NUMBER) {
			NumberNode value = a.number("value");
			return c -> {
				double v = value.eval(c);
				check(name, v, limit, where);
				Object o = owner(of, c, where);
				check(property.refusal(o, v), where);
				property.setNumber(o, v);
			};
		}
		ValueNode<?> value = a.value("value", property.type());
		List<String> names = property.names();
		if (names != null) {
			String literal = a.literal("value");
			if (literal != null && !names.contains(literal))
				throw a.error("value", "unknown " + name + " '" + literal + "', it takes " + String.join(", ", names));
			return c -> {
				Object v = value.eval(c);
				if (!(v instanceof String s) || !names.contains(s))
					throw new ScriptException("unknown " + name + " '" + v + "', it takes " + String.join(", ", names), where);
				property.set(owner(of, c, where), v);
			};
		}
		if (property.type() == VEC3) return c -> {
			Vec3 v = (Vec3) value.eval(c);
			check(name, v.x, limit, where);
			check(name, v.y, limit, where);
			check(name, v.z, limit, where);
			property.set(owner(of, c, where), v);
		};
		return c -> {
			Object o = owner(of, c, where);
			Object v = value.eval(c);
			check(property.refusal(o, v), where);
			property.set(o, v);
		};
	}

	private static void check(@Nullable String refused, Where where) {
		if (refused != null) throw new ScriptException(refused, where);
	}

	private static void check(String name, double v, double limit, Where where) {
		if (!Double.isFinite(v)) throw new ScriptException("can't set " + name + " to " + v, where);
		if (Math.abs(v) > limit) throw new ScriptException("can't set " + name + " to " + v + ", the limit is " + limit, where);
	}

	private static Object owner(ValueNode<?> of, Ctx c, Where where) {
		Object owner = of.eval(c);
		if (owner == null) throw new ScriptException("there's nothing to read the property of", where);
		return owner;
	}
}
