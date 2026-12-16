package com.alexander.ucm.script;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

public final class ScriptFunction {
	private final ResourceLocation id;
	private final Map<String, ValueType> params;
	@Nullable
	private final ValueType returns;
	private int[] slots;
	private int frameSize;
	private ActionNode body;
	@Nullable
	private Node result;

	public ScriptFunction(ResourceLocation id, Map<String, ValueType> params, @Nullable ValueType returns) {
		this.id = id;
		this.params = params;
		this.returns = returns;
	}

	public ResourceLocation id() {
		return id;
	}

	public Map<String, ValueType> params() {
		return params;
	}

	@Nullable
	public ValueType returns() {
		return returns;
	}

	public void define(int[] slots, int frameSize, ActionNode body, @Nullable Node result) {
		this.slots = slots;
		this.frameSize = frameSize;
		this.body = body;
		this.result = result;
	}

	public Node callNode(List<Node> args, Where where) {
		Bind[] binds = new Bind[args.size()];
		for (int i = 0; i < binds.length; i++) {
			binds[i] = bind(args.get(i), i);
		}
		if (returns == null) return (ActionNode) c -> c.leave(enter(c, binds, where));
		if (returns == ValueType.NUMBER) return (NumberNode) c -> {
			Frame caller = enter(c, binds, where);
			double r = ((NumberNode) result).eval(c);
			c.leave(caller);
			return r;
		};
		if (returns == ValueType.BOOLEAN) return (BoolNode) c -> {
			Frame caller = enter(c, binds, where);
			boolean r = ((BoolNode) result).eval(c);
			c.leave(caller);
			return r;
		};
		return (ValueNode<?>) c -> {
			Frame caller = enter(c, binds, where);
			Object r = ((ValueNode<?>) result).eval(c);
			c.leave(caller);
			return r;
		};
	}

	// slots are read at run time, callers can compile before this body
	private Bind bind(Node arg, int index) {
		if (arg instanceof NumberNode n) return (caller, callee) -> callee.num[slots[index]] = n.eval(caller);
		if (arg instanceof BoolNode b) return (caller, callee) -> callee.num[slots[index]] = b.eval(caller) ? 1 : 0;
		ValueNode<?> v = (ValueNode<?>) arg;
		return (caller, callee) -> callee.obj[slots[index]] = v.eval(caller);
	}

	private Frame enter(Ctx c, Bind[] binds, Where where) {
		Frame callee = new Frame(frameSize);
		for (Bind bind : binds) {
			bind.write(c, callee);
		}
		Frame caller = c.enter(callee, where);
		body.run(c);
		return caller;
	}

	@Nullable
	public Object invoke(Ctx c, Object... args) {
		Frame callee = new Frame(frameSize);
		int i = 0;
		for (ValueType type : params.values()) {
			Ctx.set(callee, slots[i], type, args[i]);
			i++;
		}
		Frame caller = c.enter(callee, new Where(id.withPrefix("functions/"), ""));
		body.run(c);
		Object r = null;
		if (result instanceof NumberNode n) r = n.eval(c);
		else if (result instanceof BoolNode b) r = b.eval(c);
		else if (result instanceof ValueNode<?> v) r = v.eval(c);
		c.leave(caller);
		return r;
	}

	@FunctionalInterface
	private interface Bind {
		void write(Ctx caller, Frame callee);
	}
}
