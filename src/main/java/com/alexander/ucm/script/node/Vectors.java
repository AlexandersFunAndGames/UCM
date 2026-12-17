package com.alexander.ucm.script.node;

import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ValueNode;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;
import java.util.function.BinaryOperator;

import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.VEC3;

final class Vectors {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("vec3", NodeType.value(VEC3).in("x", NUMBER, 0).in("y", NUMBER, 0).in("z", NUMBER, 0).build(a -> {
			NumberNode x = a.number("x"), y = a.number("y"), z = a.number("z");
			return (ValueNode<Vec3>) c -> new Vec3(x.eval(c), y.eval(c), z.eval(c));
		}));
		r.accept("vec_add", binary(Vec3::add));
		r.accept("vec_subtract", binary(Vec3::subtract));
		r.accept("vec_scale", NodeType.value(VEC3).in("vec", VEC3).in("factor", NUMBER).build(a -> {
			ValueNode<?> vec = a.value("vec");
			NumberNode factor = a.number("factor");
			return (ValueNode<Vec3>) c -> ((Vec3) vec.eval(c)).scale(factor.eval(c));
		}));
		r.accept("normalize", NodeType.value(VEC3).in("vec", VEC3).build(a -> {
			ValueNode<?> vec = a.value("vec");
			return (ValueNode<Vec3>) c -> ((Vec3) vec.eval(c)).normalize();
		}));
		r.accept("length", NodeType.value(NUMBER).in("vec", VEC3).build(a -> {
			ValueNode<?> vec = a.value("vec");
			return (NumberNode) c -> ((Vec3) vec.eval(c)).length();
		}));
		r.accept("distance", NodeType.value(NUMBER).in("a", VEC3).in("b", VEC3).build(a -> {
			ValueNode<?> from = a.value("a"), to = a.value("b");
			return (NumberNode) c -> ((Vec3) from.eval(c)).distanceTo((Vec3) to.eval(c));
		}));
		r.accept("direction_to", binary((from, to) -> to.subtract(from).normalize()));
	}

	private static NodeType binary(BinaryOperator<Vec3> op) {
		return NodeType.value(VEC3).in("a", VEC3).in("b", VEC3).build(a -> {
			ValueNode<?> x = a.value("a"), y = a.value("b");
			return (ValueNode<Vec3>) c -> op.apply((Vec3) x.eval(c), (Vec3) y.eval(c));
		});
	}

	static void properties(BiConsumer<String, Property> p) {
		p.accept("x", Property.number(VEC3, (Vec3 v) -> v.x, null));
		p.accept("y", Property.number(VEC3, (Vec3 v) -> v.y, null));
		p.accept("z", Property.number(VEC3, (Vec3 v) -> v.z, null));
	}
}
