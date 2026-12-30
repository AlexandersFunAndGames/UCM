package com.alexander.ucm.script;

import com.alexander.ucm.script.compile.Args;
import com.google.gson.JsonPrimitive;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class NodeType {
	private final Side side;
	private final boolean action;
	private final boolean acts;
	private final List<Input> inputs;
	private final OutputRule rule;
	private final ValueType declared;
	private final Set<String> seeing;
	private final Map<String, ValueType> locals;
	private final Factory factory;

	private NodeType(Builder builder, Factory factory) {
		side = builder.side;
		action = builder.action;
		acts = action || builder.acts;
		inputs = List.copyOf(builder.inputs);
		rule = builder.rule;
		declared = builder.declared;
		seeing = Set.copyOf(builder.seeing);
		locals = Map.copyOf(builder.locals);
		this.factory = factory;
	}

	public static Builder value(ValueType output) {
		return new Builder(output);
	}

	public static Builder action() {
		return new Builder(null);
	}

	public Side side() {
		return side;
	}

	public boolean isAction() {
		return action;
	}

	public boolean acts() {
		return acts;
	}

	public List<Input> inputs() {
		return inputs;
	}

	@Nullable
	public Input input(String name) {
		for (Input input : inputs) {
			if (input.name.equals(name)) return input;
		}
		return null;
	}

	// whether this input can read the block's own variables
	public boolean sees(String input) {
		Input in = input(input);
		return in != null && (in.kind == InputKind.ACTIONS || seeing.contains(input));
	}

	// variables the block declares under a fixed name
	public Map<String, ValueType> locals() {
		return locals;
	}

	@Nullable
	public ValueType declaredOutput() {
		return declared;
	}

	@Nullable
	public ValueType output(Args args) {
		return rule.type(args);
	}

	public Node create(Args args) {
		return factory.create(args);
	}

	public enum InputKind {
		VALUE,
		ACTIONS,
		NAME,
		ID,
		ARGS
	}

	public record Input(String name, InputKind kind, ValueType type, boolean required, @Nullable JsonPrimitive fallback, @Nullable IdKind ids) {
	}

	@FunctionalInterface
	public interface Factory {
		Node create(Args args);
	}

	@FunctionalInterface
	public interface OutputRule {
		@Nullable
		ValueType type(Args args);
	}

	public static final class Builder {
		private final List<Input> inputs = new ArrayList<>();
		private final boolean action;
		private final ValueType declared;
		private final List<String> seeing = new ArrayList<>();
		private final Map<String, ValueType> locals = new HashMap<>();
		private boolean acts;
		private Side side = Side.COMMON;
		private OutputRule rule;

		private Builder(@Nullable ValueType output) {
			action = output == null;
			declared = output;
			rule = args -> output;
		}

		public Builder in(String name, ValueType type) {
			return add(name, InputKind.VALUE, type, true, null, null);
		}

		public Builder in(String name, ValueType type, Number fallback) {
			return add(name, InputKind.VALUE, type, false, new JsonPrimitive(fallback), null);
		}

		public Builder in(String name, ValueType type, boolean fallback) {
			return add(name, InputKind.VALUE, type, false, new JsonPrimitive(fallback), null);
		}

		public Builder in(String name, IdKind ids) {
			return add(name, InputKind.VALUE, ValueType.STRING, true, null, ids);
		}

		public Builder optional(String name, ValueType type) {
			return add(name, InputKind.VALUE, type, false, null, null);
		}

		public Builder optional(String name, IdKind ids) {
			return add(name, InputKind.VALUE, ValueType.STRING, false, null, ids);
		}

		public Builder actions(String name) {
			return add(name, InputKind.ACTIONS, ValueType.ANY, true, null, null);
		}

		public Builder optionalActions(String name) {
			return add(name, InputKind.ACTIONS, ValueType.ANY, false, null, null);
		}

		public Builder name(String name) {
			return add(name, InputKind.NAME, ValueType.STRING, true, null, null);
		}

		public Builder optionalName(String name) {
			return add(name, InputKind.NAME, ValueType.STRING, false, null, null);
		}

		public Builder optionalName(String name, String fallback) {
			return add(name, InputKind.NAME, ValueType.STRING, false, new JsonPrimitive(fallback), null);
		}

		public Builder id(String name, IdKind ids) {
			return add(name, InputKind.ID, ValueType.STRING, true, null, ids);
		}

		public Builder id(String name) {
			return add(name, InputKind.ID, ValueType.STRING, true, null, null);
		}

		public Builder optionalId(String name) {
			return add(name, InputKind.ID, ValueType.STRING, false, null, null);
		}

		public Builder args(String name) {
			return add(name, InputKind.ARGS, ValueType.ANY, false, null, null);
		}

		public Builder sees(String input) {
			seeing.add(input);
			return this;
		}

		public Builder local(String variable, ValueType type) {
			locals.put(variable, type);
			return this;
		}

		public Builder side(Side side) {
			this.side = side;
			return this;
		}

		public Builder acts() {
			acts = true;
			return this;
		}

		public Builder output(OutputRule rule) {
			this.rule = rule;
			return this;
		}

		public NodeType build(Factory factory) {
			return new NodeType(this, factory);
		}

		private Builder add(String name, InputKind kind, ValueType type, boolean required, @Nullable JsonPrimitive fallback, @Nullable IdKind ids) {
			inputs.add(new Input(name, kind, type, required, fallback, ids));
			return this;
		}
	}
}
