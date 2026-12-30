package com.alexander.ucm.store;

import com.alexander.ucm.Constants;
import com.alexander.ucm.platform.PlatformHelper;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

public final class ItemData {
	private static final String KEY = Constants.id("data").toString();

	@Nullable
	public static DataStore.Entry get(ItemStack stack, DataKey key) {
		CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
		if (custom == null || !custom.contains(KEY)) return null;
		CompoundTag saved = custom.getUnsafe().getCompound(KEY).getCompound(key.id().toString());
		long now = now();
		if (!saved.getString("type").equals(key.type().toString()) || !saved.contains("value") || expired(saved, now)) return null;
		int left = saved.contains("until") ? (int) Math.min(saved.getLong("until") - now, Integer.MAX_VALUE) : -1;
		return key.codec().parse(ops(), saved.get("value")).result().map(value -> new DataStore.Entry(key, value, left)).orElse(null);
	}

	// false when the value can't be written down
	public static boolean set(ItemStack stack, DataKey key, Object value, int ticks) {
		Optional<Tag> encoded = key.codec().encodeStart(ops(), value).result();
		if (encoded.isEmpty()) return false;
		CompoundTag saved = new CompoundTag();
		saved.putString("type", key.type().toString());
		saved.put("value", encoded.get());
		if (ticks >= 0) saved.putLong("until", now() + ticks);
		update(stack, data -> data.put(key.id().toString(), saved));
		return true;
	}

	public static void remove(ItemStack stack, DataKey key) {
		update(stack, data -> data.remove(key.id().toString()));
	}

	// the custom data other mods and packs own, without our entry
	public static CompoundTag foreign(ItemStack stack) {
		CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
		tag.remove(KEY);
		return tag;
	}

	public static void setForeign(ItemStack stack, CompoundTag foreign) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
			Tag ours = tag.get(KEY);
			List.copyOf(tag.getAllKeys()).forEach(tag::remove);
			tag.merge(foreign);
			tag.remove(KEY);
			if (ours != null) tag.put(KEY, ours);
		});
	}

	private static void update(ItemStack stack, Consumer<CompoundTag> change) {
		long now = now();
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
			CompoundTag data = tag.getCompound(KEY);
			data.getAllKeys().removeIf(id -> expired(data.getCompound(id), now));
			change.accept(data);
			if (data.isEmpty()) tag.remove(KEY);
			else tag.put(KEY, data);
		});
	}

	private static boolean expired(CompoundTag saved, long now) {
		return saved.contains("until") && saved.getLong("until") <= now;
	}

	private static long now() {
		return PlatformHelper.getInstance().getCurrentServer().overworld().getGameTime();
	}

	private static RegistryOps<Tag> ops() {
		return PlatformHelper.getInstance().getCurrentServer().registryAccess().createSerializationContext(NbtOps.INSTANCE);
	}

	private ItemData() {
	}
}
