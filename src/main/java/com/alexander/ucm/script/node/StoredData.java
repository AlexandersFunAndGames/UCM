package com.alexander.ucm.script.node;

import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.Node;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.NUMBER;

final class StoredData {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("data", NodeType.value(ANY).id("key", IdKind.DATA_KEY).in("of", ANY).side(Side.SERVER)
			.output(a -> a.dataKey("key").type())
			.build(StoredData::data));
		r.accept("has_data", NodeType.value(BOOLEAN).id("key", IdKind.DATA_KEY).in("of", ANY).side(Side.SERVER).build(a -> {
			DataKey key = a.dataKey("key");
			ValueNode<Object> holder = holder(a);
			return (BoolNode) c -> entry(holder, key, c) != null;
		}));
		r.accept("store", NodeType.action().id("key", IdKind.DATA_KEY).in("of", ANY).in("value", ANY).optional("duration", NUMBER).side(Side.SERVER)
			.build(StoredData::store));
		r.accept("remove_data", NodeType.action().id("key", IdKind.DATA_KEY).in("of", ANY).side(Side.SERVER).build(a -> {
			DataKey key = a.dataKey("key");
			ValueNode<Object> holder = holder(a);
			return (ActionNode) c -> {
				DataStore store = PlatformHelper.getInstance().existingDataStore(holder.eval(c));
				if (store != null) store.remove(key);
			};
		}));
		r.accept("data_time_left", NodeType.value(NUMBER).id("key", IdKind.DATA_KEY).in("of", ANY).side(Side.SERVER).build(a -> {
			DataKey key = a.dataKey("key");
			ValueNode<Object> holder = holder(a);
			return (NumberNode) c -> {
				DataStore.Entry entry = entry(holder, key, c);
				if (entry == null) return 0;
				return entry.ticks() < 0 ? -1 : entry.ticks() / 20.0;
			};
		}));
		r.accept("world", NodeType.value(LEVEL).side(Side.SERVER).build(a -> {
			Where where = a.where();
			return (ValueNode<Level>) c -> {
				MinecraftServer server = PlatformHelper.getInstance().getCurrentServer();
				if (server == null) throw new ScriptException("there's no world loaded", where);
				return server.overworld();
			};
		}));
	}

	private static Node data(Args a) {
		DataKey key = a.dataKey("key");
		ValueNode<Object> holder = holder(a);
		if (key.type() == NUMBER) return (NumberNode) c -> (Double) value(holder, key, c);
		if (key.type() == BOOLEAN) return (BoolNode) c -> (Boolean) value(holder, key, c);
		return (ValueNode<Object>) c -> value(holder, key, c);
	}

	private static ActionNode store(Args a) {
		DataKey key = a.dataKey("key");
		ValueNode<Object> holder = holder(a);
		ValueNode<?> value = storable(a, key);
		if (key.sync() == DataKey.Sync.SELF && a.type("of") == LEVEL)
			throw a.error(key.id() + " syncs to \"self\", which only works on players, not the world");
		if (!a.has("duration")) return c -> PlatformHelper.getInstance().dataStore(holder.eval(c)).set(key, value.eval(c), -1);
		NumberNode duration = a.number("duration");
		Where where = a.where();
		return c -> {
			double seconds = duration.eval(c);
			if (!(seconds > 0)) throw new ScriptException("duration has to be above 0, got " + seconds, where);
			PlatformHelper.getInstance().dataStore(holder.eval(c)).set(key, value.eval(c), (int) Math.ceil(seconds * 20));
		};
	}

	private static ValueNode<?> storable(Args a, DataKey key) {
		ValueNode<?> value = a.value("value", key.type());
		Where where = a.where("value");
		return c -> {
			Object v = value.eval(c);
			if (v == null) throw new ScriptException("there's no value to store", where);
			if (hasEmpty(v)) throw new ScriptException("the " + (v instanceof Map ? "map" : "list") + " has an empty entry, so it can't be stored", where);
			return v;
		};
	}

	private static boolean hasEmpty(@Nullable Object value) {
		Collection<?> inside = value instanceof Map<?, ?> map ? map.values() : value instanceof List<?> list ? list : List.of();
		return value == null || inside.stream().anyMatch(StoredData::hasEmpty);
	}

	private static ValueNode<Object> holder(Args a) {
		ValueNode<?> of = a.value("of");
		ValueType type = a.type("of");
		Where where = a.where();
		if (ENTITY.accepts(type)) return c -> {
			Object entity = of.eval(c);
			if (entity == null) throw new ScriptException("there's no entity to use the stored data of", where);
			return entity;
		};
		if (type == LEVEL) return c -> {
			Level level = (Level) of.eval(c);
			if (level == null) throw new ScriptException("there's no world to use the stored data of", where);
			return level.getServer().overworld();
		};
		throw a.error("of", "needs an entity or a world, but this is " + type.words());
	}

	@Nullable
	private static DataStore.Entry entry(ValueNode<Object> holder, DataKey key, Ctx c) {
		DataStore store = PlatformHelper.getInstance().existingDataStore(holder.eval(c));
		return store == null ? null : store.get(key);
	}

	private static Object value(ValueNode<Object> holder, DataKey key, Ctx c) {
		DataStore.Entry entry = entry(holder, key, c);
		return entry == null ? key.fallback() : entry.value();
	}
}
