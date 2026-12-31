package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.editor.model.Slot.Literal;
import com.alexander.ucm.editor.model.Slot.Raw;
import com.alexander.ucm.editor.model.Slot.Var;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NodeType.InputKind;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonPrimitive;

import javax.annotation.Nullable;

final class TypedSlot {
	static String text(@Nullable Slot slot) {
		return switch (slot) {
			case Var var -> "$" + var.name();
			case Literal literal when literal.value().isString() -> {
				String value = literal.value().getAsString();
				yield value.startsWith("$") ? "$" + value : value;
			}
			case Literal literal -> literal.value().toString();
			case Raw raw when raw.json() instanceof JsonPrimitive p && p.isString() -> p.getAsString();
			case null, default -> "";
		};
	}

	@Nullable
	static Slot of(NodeType.Input input, String typed) {
		if (input.kind() == InputKind.NAME || input.kind() == InputKind.ID) {
			if (typed.isEmpty()) return null;
			return typed.startsWith("$") ? new Raw(new JsonPrimitive(typed)) : new Literal(new JsonPrimitive(typed));
		}
		return parse(typed, input.type());
	}

	@Nullable
	private static Slot parse(String text, ValueType type) {
		if (text.isEmpty()) return null;
		if (text.startsWith("$$")) return new Literal(new JsonPrimitive(text.substring(1)));
		if (text.startsWith("$") && Parser.isName(text.substring(1))) return new Var(text.substring(1));
		if (type == ValueType.STRING || type == ValueType.TEXT || type == ValueType.ENTITY_ID) return new Literal(new JsonPrimitive(text));
		if (text.equals("true") || text.equals("false")) return new Literal(new JsonPrimitive(Boolean.parseBoolean(text)));
		return new Literal(BlockView.number(text));
	}

	private TypedSlot() {
	}
}
