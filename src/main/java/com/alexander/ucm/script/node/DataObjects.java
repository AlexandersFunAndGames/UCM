package com.alexander.ucm.script.node;

import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.store.DataKey;
import net.minecraft.nbt.CompoundTag;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.OBJECT;

final class DataObjects {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("new_object", NodeType.value(OBJECT).id("data_type", IdKind.DATA_TYPE).side(Side.SERVER)
			.output(a -> a.objectType("data_type"))
			.build(a -> {
				Map<String, Object> defaults = DataKey.defaults(a.objectType("data_type"));
				return (ValueNode<Map<?, ?>>) c -> defaults;
			}));
		r.accept("get_field", NodeType.value(ANY).in("of", OBJECT).id("field", IdKind.FIELD).side(Side.SERVER)
			.output(a -> field(a, "of", a.type("of")))
			.build(a -> {
				ValueNode<?> of = a.value("of");
				String field = a.name("field");
				return (ValueNode<Object>) c -> {
					Object value = ((Map<?, ?>) of.eval(c)).get(field);
					return value instanceof CompoundTag tag ? tag.copy() : value;
				};
			}));
		r.accept("with_field", NodeType.value(OBJECT).in("of", OBJECT).id("field", IdKind.FIELD).in("value", ANY).side(Side.SERVER)
			.output(a -> a.type("of"))
			.build(a -> {
				ValueNode<?> of = a.value("of"), value = StoredData.storable(a, field(a, "of", a.type("of")));
				String field = a.name("field");
				return (ValueNode<Map<?, ?>>) c -> with(of.eval(c), field, value.eval(c));
			}));
	}

	static ValueType field(Args a, String input, ValueType type) {
		if (!type.isObject()) throw a.error(input, "needs a value of one known data type, but this is " + type.words());
		ValueType field = type.inside(a.name("field"));
		if (field == null) throw a.error("field", type + " has no field '" + a.name("field") + "'"
			+ (type.fields().isEmpty() ? "" : ", only " + String.join(", ", type.fields().keySet())));
		return field;
	}

	static Map<?, ?> with(Object object, String field, Object value) {
		Map<Object, Object> values = new LinkedHashMap<>((Map<?, ?>) object);
		values.put(field, value);
		return values;
	}

	private DataObjects() {
	}
}
