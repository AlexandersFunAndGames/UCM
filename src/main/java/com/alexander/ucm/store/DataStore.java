package com.alexander.ucm.store;

import com.alexander.ucm.Constants;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.platform.PlatformHelper;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class DataStore {
	private static final Set<DataStore> RESYNC = Collections.newSetFromMap(new IdentityHashMap<>());
	private static final Set<DataStore> TIMED_CHUNKS = Collections.newSetFromMap(new IdentityHashMap<>());

	private final Object holder;
	private final Map<ResourceLocation, Entry> entries = new HashMap<>();
	private final Map<ResourceLocation, CompoundTag> raw = new HashMap<>();
	private final List<TimedModifier> modifiers = new ArrayList<>();
	private int generation = DataKey.generation();
	private int timed;
	private boolean spawned;
	private final EnumSet<DataKey.Sync> dropped = EnumSet.noneOf(DataKey.Sync.class);
	@Nullable
	private DataKey pending;

	public DataStore(Object holder) {
		this.holder = holder;
	}

	@Nullable
	public Entry get(DataKey key) {
		refresh();
		Entry entry = entries.get(key.id());
		if (entry == null) {
			CompoundTag saved = raw.remove(key.id());
			return saved == null ? null : decode(key, saved);
		}
		if (entry.key == key) return entry;
		if (entry.key.type().equals(key.type())) {
			entry.key = key;
			return entry;
		}
		entries.remove(key.id());
		if (entry.ticks >= 0) timed--;
		// still the same type, only its file changed
		if (entry.key.type().toString().equals(key.type().toString())) {
			if (holder instanceof LevelChunk chunk) chunk.setUnsaved(true);
			resyncLater(key);
			CompoundTag saved = encode(entry, registries().createSerializationContext(NbtOps.INSTANCE));
			return saved == null ? null : decode(key, saved);
		}
		changed(entry.key);
		Constants.LOGGER.warn("Dropped stored data {}, it holds a {} but the key is a {} now", key.id(), entry.key.type(), key.type());
		return null;
	}

	public List<Entry> entries() {
		refresh();
		return List.copyOf(entries.values());
	}

	public void set(DataKey key, Object value, int ticks) {
		Entry old = get(key);
		if (old != null && old.ticks >= 0) timed--;
		entries.put(key.id(), new Entry(key, value, ticks));
		if (ticks >= 0) startTimer();
		if (old == null || old.ticks >= 0 || ticks >= 0 || !old.value.equals(value)) changed(key);
		fire(Triggers.DATA_SET, Triggers.WORLD_DATA_SET, key, old != null);
	}

	private void startTimer() {
		timed++;
		if (holder instanceof LevelChunk) TIMED_CHUNKS.add(this);
	}

	public boolean remove(DataKey key) {
		Entry entry = get(key);
		if (entry == null) return false;
		entries.remove(key.id());
		if (entry.ticks >= 0) timed--;
		changed(key);
		fire(Triggers.DATA_REMOVED, Triggers.WORLD_DATA_REMOVED, key, false);
		return true;
	}

	public void timeModifier(Holder<Attribute> attribute, ResourceLocation id, int ticks) {
		modifiers.removeIf(modifier -> modifier.attribute.equals(attribute) && modifier.id.equals(id));
		if (ticks >= 0) modifiers.add(new TimedModifier(attribute, id, ticks));
	}

	public void tick() {
		refresh();
		if (!modifiers.isEmpty()) tickModifiers();
		if (timed == 0) return;
		List<Entry> expired = null;
		for (Entry entry : entries.values()) {
			if (entry.ticks >= 0 && --entry.ticks <= 0) {
				if (expired == null) expired = new ArrayList<>();
				expired.add(entry);
			}
		}
		if (expired == null) return;
		for (Entry entry : expired) {
			// an event from an earlier expiry already replaced it
			if (!entries.remove(entry.key.id(), entry)) continue;
			timed--;
			changed(entry.key);
			fire(Triggers.DATA_REMOVED, Triggers.WORLD_DATA_REMOVED, entry.key, true);
		}
	}

	public static void tickChunks() {
		TIMED_CHUNKS.removeIf(store -> {
			store.tick();
			return !store.hasTimer();
		});
	}

	private boolean hasTimer() {
		return timed > 0 || raw.values().stream().anyMatch(saved -> saved.getInt("ticks") >= 0);
	}

	public void chunkLoaded() {
		if (hasTimer()) TIMED_CHUNKS.add(this);
	}

	// the time left only changed in memory until now
	public void chunkUnloaded() {
		if (TIMED_CHUNKS.remove(this)) ((LevelChunk) holder).setUnsaved(true);
	}

	private void tickModifiers() {
		modifiers.removeIf(modifier -> {
			if (--modifier.ticks > 0) return false;
			AttributeInstance instance = ((LivingEntity) holder).getAttribute(modifier.attribute);
			if (instance != null) instance.removeModifier(modifier.id);
			return true;
		});
	}

	public boolean markSpawned() {
		if (spawned) return false;
		spawned = true;
		return true;
	}

	public DataStore copy(Object holder) {
		DataStore copy = new DataStore(holder);
		copy.spawned = spawned;
		copy.generation = generation;
		entries.values().forEach(copy::copyEntry);
		raw.forEach((id, saved) -> copy.raw.put(id, saved.copy()));
		return copy;
	}

	public DataStore keptOnDeath(Object holder) {
		DataStore copy = new DataStore(holder);
		copy.spawned = spawned;
		copy.generation = generation;
		for (Entry entry : entries.values()) {
			if (entry.key.keepOnDeath()) copy.copyEntry(entry);
		}
		raw.forEach((id, saved) -> {
			if (saved.getBoolean("keep_on_death")) copy.raw.put(id, saved.copy());
		});
		return copy;
	}

	private void copyEntry(Entry entry) {
		entries.put(entry.key.id(), new Entry(entry.key, entry.value, entry.ticks));
		if (entry.ticks >= 0) timed++;
	}

	public boolean syncs(DataKey.Sync sync) {
		refresh();
		for (Entry entry : entries.values()) {
			if (entry.key.sync() == sync) return true;
		}
		return false;
	}

	public Object holder() {
		return holder;
	}

	public void writeFull() {
		pending = null;
	}

	public void write(RegistryFriendlyByteBuf buf, DataKey.Sync sync) {
		RegistryOps<Tag> ops = buf.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		boolean full = pending == null || pending.sync() != sync;
		buf.writeBoolean(full);
		if (!full) {
			buf.writeVarInt(1);
			buf.writeResourceLocation(pending.id());
			Entry entry = entries.get(pending.id());
			buf.writeNbt(entry == null ? null : encode(entry, ops));
			return;
		}
		List<Entry> synced = entries.values().stream().filter(entry -> entry.key.sync() == sync).toList();
		buf.writeVarInt(synced.size());
		for (Entry entry : synced) {
			buf.writeResourceLocation(entry.key.id());
			buf.writeNbt(encode(entry, ops));
		}
	}

	public void read(RegistryFriendlyByteBuf buf) {
		if (buf.readBoolean()) {
			entries.clear();
			raw.clear();
			timed = 0;
		}
		for (int i = buf.readVarInt(); i > 0; i--) {
			ResourceLocation id = buf.readResourceLocation();
			CompoundTag saved = buf.readNbt();
			Entry old = entries.remove(id);
			if (old != null && old.ticks >= 0) timed--;
			if (saved == null) raw.remove(id);
			else raw.put(id, saved);
		}
	}

	@Nullable
	public CompoundTag save(HolderLookup.Provider registries) {
		RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
		CompoundTag data = new CompoundTag();
		entries.forEach((id, entry) -> {
			if (!entry.key.save()) return;
			CompoundTag saved = encode(entry, ops);
			if (saved != null) data.put(id.toString(), saved);
		});
		raw.forEach((id, saved) -> data.put(id.toString(), saved));
		if (data.isEmpty() && modifiers.isEmpty() && !spawned) return null;
		CompoundTag tag = new CompoundTag();
		if (!data.isEmpty()) tag.put("data", data);
		if (!modifiers.isEmpty()) {
			ListTag list = new ListTag();
			for (TimedModifier modifier : modifiers) {
				CompoundTag saved = new CompoundTag();
				saved.putString("attribute", modifier.attribute.getRegisteredName());
				saved.putString("id", modifier.id.toString());
				saved.putInt("ticks", modifier.ticks);
				list.add(saved);
			}
			tag.put("modifiers", list);
		}
		if (spawned) tag.putBoolean("spawned", true);
		return tag;
	}

	public static DataStore load(Object holder, CompoundTag tag) {
		DataStore store = new DataStore(holder);
		store.spawned = tag.getBoolean("spawned");
		// chunks can load off the server thread, their first read decodes
		boolean later = holder instanceof ChunkAccess;
		if (later) store.generation = -1;
		CompoundTag data = tag.getCompound("data");
		for (String name : data.getAllKeys()) {
			ResourceLocation id = ResourceLocation.tryParse(name);
			if (id == null || !(data.get(name) instanceof CompoundTag saved)) {
				Constants.LOGGER.warn("Dropped stored data '{}', it isn't a valid entry", name);
				continue;
			}
			DataKey key = later ? null : DataKey.active(id);
			if (key == null) store.raw.put(id, saved);
			else store.decode(key, saved);
		}
		for (Tag element : tag.getList("modifiers", Tag.TAG_COMPOUND)) {
			CompoundTag saved = (CompoundTag) element;
			ResourceLocation attributeId = ResourceLocation.tryParse(saved.getString("attribute"));
			ResourceLocation id = ResourceLocation.tryParse(saved.getString("id"));
			Optional<Holder.Reference<Attribute>> attribute = attributeId == null
				? Optional.empty() : BuiltInRegistries.ATTRIBUTE.getHolder(attributeId);
			if (attribute.isEmpty() || id == null) {
				Constants.LOGGER.warn("Dropped the timer of modifier '{}' on '{}', it isn't valid anymore",
					saved.getString("id"), saved.getString("attribute"));
				continue;
			}
			store.modifiers.add(new TimedModifier(attribute.get(), id, saved.getInt("ticks")));
		}
		return store;
	}

	private void refresh() {
		if (generation == DataKey.generation()) return;
		generation = DataKey.generation();
		for (Entry entry : List.copyOf(entries.values())) {
			DataKey key = DataKey.active(entry.key.id());
			if (key != null) {
				get(key);
				continue;
			}
			entries.remove(entry.key.id());
			if (entry.ticks >= 0) timed--;
			CompoundTag saved = encode(entry, registries().createSerializationContext(NbtOps.INSTANCE));
			if (saved != null) raw.put(entry.key.id(), saved);
			resyncLater(entry.key);
		}
		for (ResourceLocation id : List.copyOf(raw.keySet())) {
			DataKey key = DataKey.active(id);
			if (key == null) continue;
			if (decode(key, raw.remove(id)) == null && holder instanceof LevelChunk chunk) chunk.setUnsaved(true);
		}
	}

	// can run mid attachment write
	private void resyncLater(DataKey key) {
		if (key.sync() == DataKey.Sync.NONE || level().isClientSide) return;
		dropped.add(key.sync());
		RESYNC.add(this);
	}

	private void changed(DataKey key) {
		if (holder instanceof LevelChunk chunk) chunk.setUnsaved(true);
		if (key.sync() == DataKey.Sync.NONE) return;
		pending = key;
		PlatformHelper.getInstance().syncData(holder, this, key.sync());
		pending = null;
	}

	private void fire(Trigger onEntity, Trigger onWorld, DataKey key, boolean flag) {
		int budget = PlatformHelper.getInstance().stepBudget();
		if (holder instanceof Entity entity) onEntity.fire(entity, key.id(), flag, budget);
		else if (holder instanceof MinecraftServer server) onWorld.fire(server, key.id(), flag, budget);
	}

	@Nullable
	private CompoundTag encode(Entry entry, RegistryOps<Tag> ops) {
		Optional<Tag> value = entry.key.codec().encodeStart(ops, entry.value).result();
		if (value.isEmpty()) {
			Constants.LOGGER.warn("Couldn't save stored data {}, {} isn't a valid {}", entry.key.id(), entry.value, entry.key.type());
			return null;
		}
		CompoundTag saved = new CompoundTag();
		saved.putString("type", entry.key.type().toString());
		saved.put("value", value.get());
		saved.putInt("ticks", entry.ticks);
		if (entry.key.keepOnDeath()) saved.putBoolean("keep_on_death", true);
		return saved;
	}

	@Nullable
	private Entry decode(DataKey key, CompoundTag saved) {
		String type = saved.getString("type");
		if (!type.equals(key.type().toString())) {
			Constants.LOGGER.warn("Dropped stored data {}, it was saved as a {} but the key is a {} now", key.id(), type, key.type());
			return null;
		}
		Optional<Object> value = Optional.empty();
		if (saved.contains("value")) value = key.codec().parse(registries().createSerializationContext(NbtOps.INSTANCE), saved.get("value")).result();
		if (value.isEmpty()) {
			Constants.LOGGER.warn("Dropped stored data {}, its saved value isn't a valid {}", key.id(), key.type());
			return null;
		}
		Entry entry = new Entry(key, value.get(), saved.getInt("ticks"));
		entries.put(key.id(), entry);
		if (entry.ticks >= 0) startTimer();
		return entry;
	}

	private HolderLookup.Provider registries() {
		// the server has no overworld yet while this loads
		return holder instanceof MinecraftServer server ? server.registryAccess() : level().registryAccess();
	}

	private Level level() {
		return switch (holder) {
			case Entity entity -> entity.level();
			case LevelChunk chunk -> chunk.getLevel();
			case MinecraftServer server -> server.overworld();
			default -> (Level) holder;
		};
	}

	public static void resyncDropped() {
		if (RESYNC.isEmpty()) return;
		List<DataStore> stores = List.copyOf(RESYNC);
		RESYNC.clear();
		for (DataStore store : stores) {
			if (!(store.holder instanceof Entity entity && entity.isRemoved())) {
				for (DataKey.Sync sync : store.dropped) PlatformHelper.getInstance().syncData(store.holder, store, sync);
			}
			store.dropped.clear();
		}
	}

	public static void forgetAll() {
		RESYNC.clear();
		TIMED_CHUNKS.clear();
	}

	private static final class TimedModifier {
		private final Holder<Attribute> attribute;
		private final ResourceLocation id;
		private int ticks;

		private TimedModifier(Holder<Attribute> attribute, ResourceLocation id, int ticks) {
			this.attribute = attribute;
			this.id = id;
			this.ticks = ticks;
		}
	}

	public static final class Entry {
		private DataKey key;
		private final Object value;
		private int ticks;

		Entry(DataKey key, Object value, int ticks) {
			this.key = key;
			this.value = value;
			this.ticks = ticks;
		}

		public DataKey key() {
			return key;
		}

		public Object value() {
			return value;
		}

		public int ticks() {
			return ticks;
		}
	}
}
