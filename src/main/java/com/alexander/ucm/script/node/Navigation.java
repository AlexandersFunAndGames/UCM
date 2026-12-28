package com.alexander.ucm.script.node;

import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.Where;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.MOB;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.VEC3;

final class Navigation {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("move_to", NodeType.action().in("of", MOB).in("to", VEC3).in("speed", NUMBER, 1).side(Side.SERVER).build(a -> {
			ValueNode<?> of = a.value("of"), to = a.value("to");
			NumberNode speed = a.number("speed");
			Where where = a.where();
			return (ActionNode) c -> {
				Mob mob = (Mob) of.eval(c);
				if (mob == null) throw new ScriptException("there's no mob to move", where);
				Vec3 pos = (Vec3) to.eval(c);
				double s = speed.eval(c);
				if (!Double.isFinite(s)) throw new ScriptException("speed can't be " + s, where);
				mob.getNavigation().moveTo(pos.x, pos.y, pos.z, s);
			};
		}));
		r.accept("stop_moving", NodeType.action().in("of", MOB).side(Side.SERVER).build(a -> {
			ValueNode<?> of = a.value("of");
			Where where = a.where();
			return (ActionNode) c -> {
				Mob mob = (Mob) of.eval(c);
				if (mob == null) throw new ScriptException("there's no mob to stop", where);
				mob.getNavigation().stop();
			};
		}));
		r.accept("has_path", NodeType.value(BOOLEAN).in("of", MOB).build(a -> {
			ValueNode<?> of = a.value("of");
			return (BoolNode) c -> of.eval(c) instanceof Mob mob && mob.getNavigation().isInProgress();
		}));
	}
}
