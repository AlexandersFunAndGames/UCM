package com.alexander.ucm.data.ucm_universal_keyed_data;

import java.util.List;

import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.google.common.collect.Lists;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

public class UCMUniversalKeyedData {
	
	public static final Codec<UCMUniversalKeyedData> CODEC = RecordCodecBuilder.create(builder -> builder
			.group(KeyedData.CODEC.listOf().fieldOf("keyed_data").forGetter(data -> data.data))
			.apply(builder, UCMUniversalKeyedData::new));

	public final List<KeyedData> data;
	
	public UCMUniversalKeyedData(List<KeyedData> data) {
		this.data = data;
	}
	
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		if (!data.isEmpty()) {
			tag.put("Data", new ListTag());
			data.forEach(o -> {
				CompoundTag t = new CompoundTag();
				t.put("Data", o.save());
				tag.getList("Data", 10).add(t);
			});
		}
		return tag;
	}
	
	public static UCMUniversalKeyedData load(CompoundTag tag) {
		List<KeyedData> l = Lists.newArrayList();
		if (tag.contains("Data")) {
			for (int i = 0; i < tag.getList("Data", 10).size(); i++) {
				l.add(KeyedData.load(tag.getList("Data", 10).getCompound(i).getCompound("Data")));
			}
		}
		return new UCMUniversalKeyedData(l);
	}
}