package com.alexander.ucm.variable_data.list;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.string.StringNewVariableData;
import com.google.common.collect.Lists;
import com.mojang.datafixers.util.Pair;

import net.minecraft.core.HolderSet.Named;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;

public class ListTagNamesVariableData extends VariableData {

	public final VariableData level;
	public final VariableData registry;
	
	public ListTagNamesVariableData(VariableData level, VariableData registry) {
		this.level = level;
		this.registry = registry;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		tag.put("Registry", registry.save());
		return tag;
	}
	
	public static ListTagNamesVariableData load(CompoundTag tag) {
		return new ListTagNamesVariableData(VariableData.fromReg(tag.getCompound("Level")), VariableData.fromReg(tag.getCompound("Registry")));
	}
	
	@Override
	public Object get() {
		ResourceKey<Registry<Object>> regKey = ResourceKey.createRegistryKey(ResourceLocation.parse(registry.getFlex()));
		Registry<Object> reg = level.<Level>getFlex().registryAccess().registryOrThrow(regKey);
		List<Pair<TagKey<Object>, Named<Object>>> tags = reg.getTags().toList();
		
		List<VariableData> list = Lists.newArrayList();
		
		tags.forEach(t -> {
			list.add(new StringNewVariableData(t.getFirst().location().toString()));
		});
		
		return list;
	}
	
	@Override
	public VariableData crystalise() {
		return new ListNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LIST_TAG_NAMES.get();
	}

}
