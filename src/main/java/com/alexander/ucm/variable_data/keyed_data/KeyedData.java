package com.alexander.ucm.variable_data.keyed_data;

import java.util.List;
import java.util.function.Supplier;

import com.alexander.ucm.data.ucm_universal_keyed_data.UCMUniversalKeyedDataRegistry;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.string.StringNewVariableData;
import com.google.common.collect.Lists;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.nbt.CompoundTag;

public record KeyedData(String key, VariableData data) {
	
	private static ThreadLocal<List<KeyedData>> CURRENT_KEYED_DATA = ThreadLocal.withInitial(() -> Lists.newArrayList());
	
	private static ThreadLocal<List<KeyedData>> LAST_KEYED_DATA = ThreadLocal.withInitial(() -> Lists.newArrayList());
	
	public static final Codec<KeyedData> CODEC = RecordCodecBuilder.create(instance -> instance
			.group(Codec.STRING.fieldOf("key").forGetter(data -> data.key),
					VariableData.CODEC.fieldOf("data").forGetter(data -> data.data))
			.apply(instance, KeyedData::new));
	
	public static <T> T performTask(VariableData task, VariableData keyedData) {
		return runWithKeys(() -> { return task.getFlex(); }, keyedData);
	}
	
	@SuppressWarnings("unchecked")
	public static <T> T runWithKeys(Supplier<T> something, VariableData keyedData) {
		System.out.print("\r\nCURRENT SIZE RUNNING: " + current().size());
		List<KeyedData> prevKeyedData = Lists.newArrayList();
    	prevKeyedData.addAll(KeyedData.current());
    	
    	if (keyedData.getFlex() instanceof List dl) {
    		for (VariableData varData : (List<VariableData>)dl) {
    			KeyedData.add(varData.getFlex());
    		}
		} else {
			KeyedData.add(keyedData.getFlex());
		}
    	
    	try {    		
    		return something.get();
    	} finally {
    		LAST_KEYED_DATA.set(Lists.newArrayList(KeyedData.current()));
    		KeyedData.set(prevKeyedData);
    	}
	}
	
	public static VariableData get(String key) {
		System.out.print("\r\nCURRENT SIZE: " + current().size());
		System.out.print("\r\nSEARCHING FOR: " + key);
		
		if (key != null && !key.isEmpty() && !current().isEmpty()) {
			for (KeyedData data : current()) {
				System.out.print("\r\n" + data.key);
				if (data.key.equalsIgnoreCase(key)) {
					return data.data;
				}
			}
		}
		return null;
	}
	
	public static VariableData getLast(String key) {
		if (key != null && !key.isEmpty() && !last().isEmpty()) {
			for (KeyedData data : last()) {
				if (data.key.equalsIgnoreCase(key)) {
					return data.data;
				}
			}
		}
		return null;
	}
	
	public static List<KeyedData> current() {
		return CURRENT_KEYED_DATA.get();
	}
	
	public static List<KeyedData> last() {
		return LAST_KEYED_DATA.get();
	}
	
	public static void reset() {
		CURRENT_KEYED_DATA.set(Lists.newArrayList(UCMUniversalKeyedDataRegistry.allData()));
	}
	
	public static void set(List<KeyedData> data) {
		KeyedData.CURRENT_KEYED_DATA.set(data);
	}
	
	public static void add(KeyedData data) {
		remove(data.key);
		KeyedData.CURRENT_KEYED_DATA.get().add(data);
	}
	
	public static void remove(String key) {
		KeyedData.CURRENT_KEYED_DATA.get().removeIf(d -> { return d.key.equals(key); });
	}
	
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putString("Key", key);
		tag.put("Data", data.save());
		return tag;
	}
	
	public static KeyedData load(CompoundTag tag) {
		return new KeyedData(tag.getString("Key"), VariableData.fromReg(tag.getCompound("Data")));
	}
	
	public static KeyedDataNewVariableData variable(KeyedData data) {
		return new KeyedDataNewVariableData(new StringNewVariableData(data.key), data.data);
	}
}