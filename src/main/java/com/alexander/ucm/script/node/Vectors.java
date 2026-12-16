package com.alexander.ucm.script.node;

import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ValueNode;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.VEC3;

final class Vectors {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("vec3", NodeType.value(VEC3).in("x", NUMBER, 0).in("y", NUMBER, 0).in("z", NUMBER, 0).build(a -> {
			NumberNode x = a.number("x"), y = a.number("y"), z = a.number("z");
			return (ValueNode<Vec3>) c -> new Vec3(x.eval(c), y.eval(c), z.eval(c));
		}));
	}

	static void properties(BiConsumer<String, Property> p) {
		p.accept("x", Property.number(VEC3, (Vec3 v) -> v.x, null));
		p.accept("y", Property.number(VEC3, (Vec3 v) -> v.y, null));
		p.accept("z", Property.number(VEC3, (Vec3 v) -> v.z, null));
	}
}
