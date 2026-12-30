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
import com.alexander.ucm.store.ItemData;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.NBT;
import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.CHUNK;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.ITEM_STACK;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.VEC3;
import static com.alexander.ucm.script.ValueType.WORLD;

final class StoredData {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("data", NodeType.value(ANY).id("key", IdKind.DATA_KEY).in("of", ANY).side(Side.SERVER)
			.output(a -> a.dataKey("key").type())
			.build(StoredData::data));
		r.accept("has_data", NodeType.value(BOOLEAN).id("key", IdKind.DATA_KEY).in("of", ANY).side(Side.SERVER).build(a -> {
			DataKey key = a.dataKey("key");
			ValueNode<Object> holder = holder(a);
			return (BoolNode) c -> entry(holder.eval(c), key) != null;
		}));
		r.accept("store", NodeType.action().id("key", IdKind.DATA_KEY).in("of", ANY).in("value", ANY).optional("duration", NUMBER).side(Side.SERVER)
			.build(StoredData::store));
		r.accept("store_field", NodeType.action().id("key", IdKind.DATA_KEY).in("of", ANY).id("field", IdKind.FIELD).in("value", ANY).side(Side.SERVER)
			.build(StoredData::storeField));
		r.accept("remove_data", NodeType.action().id("key", IdKind.DATA_KEY).in("of", ANY).side(Side.SERVER).build(a -> {
			DataKey key = a.dataKey("key");
			ValueNode<Object> holder = holder(a);
			return (ActionNode) c -> {
				Object from = holder.eval(c);
				if (from instanceof ItemStack stack) {
					if (!stack.isEmpty()) ItemData.remove(stack, key);
					return;
				}
				DataStore store = PlatformHelper.getInstance().existingDataStore(from);
				if (store != null) store.remove(key);
			};
		}));
		r.accept("data_time_left", NodeType.value(NUMBER).id("key", IdKind.DATA_KEY).in("of", ANY).side(Side.SERVER).build(a -> {
			DataKey key = a.dataKey("key");
			ValueNode<Object> holder = holder(a);
			return (NumberNode) c -> {
				DataStore.Entry entry = entry(holder.eval(c), key);
				if (entry == null) return 0;
				return entry.ticks() < 0 ? -1 : entry.ticks() / 20.0;
			};
		}));
		r.accept("chunk_at", NodeType.value(CHUNK).in("level", LEVEL).in("at", VEC3).side(Side.SERVER).build(a -> {
			ValueNode<?> level = a.value("level"), at = a.value("at");
			return (ValueNode<LevelChunk>) c -> {
				ServerLevel l = (ServerLevel) level.eval(c);
				Vec3 pos = (Vec3) at.eval(c);
				return l.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.x), SectionPos.blockToSectionCoord(pos.z));
			};
		}));
		r.accept("level", NodeType.value(LEVEL).id("level", IdKind.LEVEL).side(Side.SERVER).build(a -> {
			ResourceKey<Level> id = ResourceKey.create(Registries.DIMENSION, a.vanillaId("level"));
			Where where = a.where();
			return (ValueNode<ServerLevel>) c -> {
				ServerLevel level = PlatformHelper.getInstance().getCurrentServer().getLevel(id);
				if (level == null) throw new ScriptException("there's no level " + id.location() + " in this world", where);
				return level;
			};
		}));
		r.accept("world", NodeType.value(WORLD).side(Side.SERVER).build(a -> {
			Where where = a.where();
			return (ValueNode<MinecraftServer>) c -> {
				MinecraftServer server = PlatformHelper.getInstance().getCurrentServer();
				if (server == null) throw new ScriptException("there's no world loaded", where);
				return server;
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
		ValueNode<?> value = storable(a, key.type());
		checkSync(a, key);
		Where where = a.where();
		if (!a.has("duration")) return c -> set(holder.eval(c), key, value.eval(c), -1, where);
		NumberNode duration = a.number("duration");
		return c -> {
			double seconds = duration.eval(c);
			if (!(seconds > 0)) throw new ScriptException("duration has to be above 0, got " + seconds, where);
			set(holder.eval(c), key, value.eval(c), (int) Math.ceil(seconds * 20), where);
		};
	}

	private static ActionNode storeField(Args a) {
		DataKey key = a.dataKey("key");
		ValueNode<Object> holder = holder(a);
		ValueNode<?> value = storable(a, DataObjects.field(a, "key", key.type()));
		checkSync(a, key);
		String field = a.name("field");
		Where where = a.where();
		return c -> {
			Object on = holder.eval(c), v = value.eval(c);
			DataStore.Entry old = entry(on, key);
			set(on, key, DataObjects.with(old == null ? key.fallback() : old.value(), field, v), old == null ? -1 : old.ticks(), where);
		};
	}

	private static void checkSync(Args a, DataKey key) {
		if (key.sync() == DataKey.Sync.SELF && !ENTITY.accepts(a.type("of")))
			throw a.error(key.id() + " syncs to \"self\", which only works on players, not on " + a.type("of").words());
	}

	private static void set(Object holder, DataKey key, Object value, int ticks, Where where) {
		if (!(holder instanceof ItemStack stack)) PlatformHelper.getInstance().dataStore(holder).set(key, value, ticks);
		else if (stack.isEmpty()) throw new ScriptException("there's no item to store this on", where);
		else if (!ItemData.set(stack, key, value, ticks)) throw new ScriptException("this value can't be saved on an item", where);
	}

	static ValueNode<?> storable(Args a, ValueType type) {
		ValueNode<?> value = type == STRING || type == NBT ? a.nullable("value", type) : a.value("value", type);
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
		if (type == ITEM_STACK) return c -> {
			Object stack = of.eval(c);
			if (stack == null) throw new ScriptException("there's no item to use the stored data of", where);
			return stack;
		};
		if (type == CHUNK) return c -> {
			// a variable can keep a chunk past its unload
			if (of.eval(c) instanceof LevelChunk chunk && loaded(chunk)) return chunk;
			throw new ScriptException("that chunk isn't loaded, so there's no stored data to use", where);
		};
		if (type == LEVEL || type == WORLD) return c -> {
			Object world = of.eval(c);
			if (world == null) throw new ScriptException("there's no world to use the stored data of", where);
			return world;
		};
		throw a.error("of", "needs an entity, an item, a chunk, a level or the whole world, but this is " + type.words());
	}

	private static boolean loaded(LevelChunk chunk) {
		ChunkPos pos = chunk.getPos();
		return ((ServerLevel) chunk.getLevel()).getChunkSource().getChunkNow(pos.x, pos.z) == chunk;
	}

	@Nullable
	private static DataStore.Entry entry(Object from, DataKey key) {
		if (from instanceof ItemStack stack) return ItemData.get(stack, key);
		DataStore store = PlatformHelper.getInstance().existingDataStore(from);
		return store == null ? null : store.get(key);
	}

	private static Object value(ValueNode<Object> holder, DataKey key, Ctx c) {
		DataStore.Entry entry = entry(holder.eval(c), key);
		return entry == null ? key.fallback() : entry.value();
	}
}
