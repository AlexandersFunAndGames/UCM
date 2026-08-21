package com.alexander.ucm.data.ucm_data_overrides;

import com.alexander.ucm.variable_data.VariableData;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

public class UCMDataOverrideGroup {
	
	public static final Codec<UCMDataOverrideGroup> CODEC = RecordCodecBuilder.create(builder -> builder
			.group(ResourceLocation.CODEC.fieldOf("target").forGetter(data -> data.targetFile),
					VariableData.CODEC.fieldOf("overrides").forGetter(data -> data.overrides))
			.apply(builder, UCMDataOverrideGroup::new));

	public final ResourceLocation targetFile;
	public final VariableData overrides;
	
	public UCMDataOverrideGroup(ResourceLocation targetFile, VariableData overrides) {
		this.targetFile = targetFile;
		this.overrides = overrides;
	}
	
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putString("TargetFile", targetFile.toString());
		tag.put("Overrides", overrides.save());
		return tag;
	}
	
	public static UCMDataOverrideGroup load(CompoundTag tag) {
		return new UCMDataOverrideGroup(ResourceLocation.parse(tag.getString("TargetFile")), VariableData.fromReg(tag.getCompound("Overrides")));
	}
}