package com.alexander.ucm.script.node;

import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.Node;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.script.compile.Compiler;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.VEC3;

final class Flow {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("if", NodeType.action().in("condition", BOOLEAN).actions("then").optionalActions("else").build(a -> {
			BoolNode condition = a.bool("condition");
			ActionNode then = a.actions("then");
			if (!a.has("else")) return (ActionNode) c -> {
				if (condition.eval(c)) then.run(c);
			};
			ActionNode otherwise = a.actions("else");
			return (ActionNode) c -> {
				if (condition.eval(c)) then.run(c);
				else otherwise.run(c);
			};
		}));
		r.accept("repeat", NodeType.action().in("count", NUMBER).optionalName("index").actions("do").build(a -> {
			NumberNode count = a.number("count");
			Where where = a.where();
			a.push();
			int index = a.declare("index", NUMBER);
			ActionNode body = a.actions("do");
			a.pop();
			return (ActionNode) c -> {
				int n = (int) count.eval(c);
				for (int i = 0; i < n; i++) {
					c.step(where);
					if (index >= 0) c.num(index, i);
					body.run(c);
				}
			};
		}));
		r.accept("for_each", NodeType.action().in("list", ValueType.list(ANY)).name("element").optionalName("index").actions("do").build(a -> {
			ValueNode<?> list = a.value("list");
			ValueType element = a.type("list").element();
			Where where = a.where();
			a.push();
			int slot = a.declare("element", element);
			int index = a.declare("index", NUMBER);
			ActionNode body = a.actions("do");
			a.pop();
			return (ActionNode) c -> {
				List<?> items = (List<?>) list.eval(c);
				for (int i = 0; i < items.size(); i++) {
					c.step(where);
					c.set(slot, element, items.get(i));
					if (index >= 0) c.num(index, i);
					body.run(c);
				}
			};
		}));
		r.accept("while", NodeType.action().in("condition", BOOLEAN).actions("do").build(a -> {
			BoolNode condition = a.bool("condition");
			ActionNode body = a.actions("do");
			Where where = a.where();
			return (ActionNode) c -> {
				while (condition.eval(c)) {
					c.step(where);
					body.run(c);
				}
			};
		}));
		r.accept("let", NodeType.action().name("name").in("value", ANY).build(a -> assign(a, a.type("value"), -1)));
		r.accept("set_var", NodeType.action().name("name").in("value", ANY).build(a -> {
			Compiler.Var target = a.variable("name");
			if (target.readOnly()) throw a.error("name", "$" + a.name("name") + " can only be read, not changed");
			return assign(a, target.type(), target.slot());
		}));
		r.accept("cancel", NodeType.action().build(a -> {
			if (!a.canCancel()) throw a.error("this trigger can't be cancelled");
			return (ActionNode) Ctx::cancel;
		}));
		r.accept("select", NodeType.value(ANY).in("condition", BOOLEAN).in("then", ANY).in("else", ANY)
			.output(a -> ValueType.common(a.type("then"), a.type("else")))
			.build(Flow::select));
		r.accept("do_then", NodeType.value(ANY).actions("do").in("then", ANY).sees("then").acts()
			.output(a -> a.type("then"))
			.build(Flow::doThen));
		r.accept("value", NodeType.value(ANY).in("value", ANY)
			.output(a -> a.type("value"))
			.build(a -> a.node("value", a.expected())));
		r.accept("call", NodeType.value(ANY).id("function", IdKind.FUNCTION).args("args").acts()
			.output(a -> a.function("function").returns())
			.build(Flow::call));
		r.accept("command", NodeType.value(NUMBER).in("command", STRING).optional("as", ENTITY).optional("level", LEVEL).optional("at", VEC3).side(Side.SERVER).acts()
			.build(Flow::command));
	}

	// slot -1 declares after compiling the value, so let x = $x reads the outer x
	private static ActionNode assign(Args a, ValueType type, int slot) {
		if (type == NUMBER) {
			NumberNode value = a.number("value");
			int target = slot < 0 ? a.declare("name", type) : slot;
			return c -> c.num(target, value.eval(c));
		}
		if (type == BOOLEAN) {
			BoolNode value = a.bool("value");
			int target = slot < 0 ? a.declare("name", type) : slot;
			return c -> c.num(target, value.eval(c) ? 1 : 0);
		}
		ValueNode<?> value = a.nullable("value", type);
		int target = slot < 0 ? a.declare("name", type) : slot;
		return c -> c.obj(target, value.eval(c));
	}

	private static Node select(Args a) {
		BoolNode condition = a.bool("condition");
		ValueType type = ValueType.common(a.type("then"), a.type("else"));
		if (type == NUMBER) {
			NumberNode then = a.number("then"), otherwise = a.number("else");
			return (NumberNode) c -> condition.eval(c) ? then.eval(c) : otherwise.eval(c);
		}
		if (type == BOOLEAN) {
			BoolNode then = a.bool("then"), otherwise = a.bool("else");
			return (BoolNode) c -> condition.eval(c) ? then.eval(c) : otherwise.eval(c);
		}
		ValueNode<?> then = a.value("then"), otherwise = a.value("else");
		return (ValueNode<Object>) c -> condition.eval(c) ? then.eval(c) : otherwise.eval(c);
	}

	// "then" is compiled in the same scope, it can read what "do" declared
	private static Node doThen(Args a) {
		a.push();
		ActionNode first = a.statements("do");
		Node then = a.node("then", a.expected());
		a.pop();
		if (then instanceof NumberNode number) return (NumberNode) c -> {
			first.run(c);
			return number.eval(c);
		};
		if (then instanceof BoolNode bool) return (BoolNode) c -> {
			first.run(c);
			return bool.eval(c);
		};
		ValueNode<?> value = (ValueNode<?>) then;
		return (ValueNode<Object>) c -> {
			first.run(c);
			return value.eval(c);
		};
	}

	private static NumberNode command(Args a) {
		ValueNode<?> command = a.value("command");
		ValueNode<?> as = a.has("as") ? a.value("as") : null;
		ValueNode<?> level = a.has("level") ? a.value("level") : null;
		ValueNode<?> at = a.has("at") ? a.value("at") : null;
		Where where = a.where();
		return c -> {
			CommandSourceStack source;
			if (as == null) {
				source = PlatformHelper.getInstance().getCurrentServer().createCommandSourceStack();
			} else {
				Entity e = (Entity) as.eval(c);
				if (e == null) throw new ScriptException("there's no entity to run the command as", where);
				source = e.createCommandSourceStack();
			}
			if (level != null) source = source.withLevel((ServerLevel) level.eval(c));
			if (at != null) source = source.withPosition((Vec3) at.eval(c));
			int[] result = {0};
			source = source.withPermission(2).withSuppressedOutput().withCallback((success, value) -> result[0] = value);
			source.getServer().getCommands().performPrefixedCommand(source, (String) command.eval(c));
			return result[0];
		};
	}

	private static Node call(Args a) {
		ScriptFunction function = a.function("function");
		Map<String, Expr> given = new HashMap<>(a.map("args"));
		List<Node> args = new ArrayList<>();
		function.params().forEach((name, type) -> {
			if (given.remove(name) == null) throw a.error("missing argument '" + name + "' for " + function.id());
			args.add(a.arg("args", name, type));
		});
		if (!given.isEmpty()) throw a.error(function.id() + " has no argument '" + given.keySet().iterator().next() + "'");
		return function.callNode(args, a.where());
	}
}
