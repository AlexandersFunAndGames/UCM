package com.alexander.ucm.data.ucm_data_overrides;

import com.alexander.ucm.variable_data.VariableData;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

public class UCMDataOverride {
	
	public static final Codec<UCMDataOverride> CODEC = RecordCodecBuilder.create(builder -> builder
			.group(ResourceLocation.CODEC.fieldOf("type").forGetter(data -> data.type),
					Codec.INT.fieldOf("index").forGetter(data -> data.index),
					VariableData.CODEC.fieldOf("replacement").forGetter(data -> data.replacement),
					Codec.INT.optionalFieldOf("priority", 0).forGetter(data -> data.priority))
			.apply(builder, UCMDataOverride::new));

	public final ResourceLocation type;
	public final int index;
	public final VariableData replacement;
	public final int priority;
	
	public UCMDataOverride(ResourceLocation type, int index, VariableData replacement, int priority) {
		this.type = type;
		this.index = index;
		this.replacement = replacement;
		this.priority = priority;
	}
	
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putString("Type", type.toString());
		tag.putInt("Index", index);
		tag.put("Replacement", replacement.save());
		tag.putInt("Priority", priority);
		return tag;
	}
	
	public static UCMDataOverride load(CompoundTag tag) {
		return new UCMDataOverride(ResourceLocation.parse(tag.getString("Type")), tag.getInt("Index"), VariableData.fromReg(tag.getCompound("Replacement")), tag.getInt("Priority"));
	}
}