package com.alexander.ucm.variable_data.list;

import java.util.List;
import java.util.Optional;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.string.StringNewVariableData;
import com.google.common.collect.Lists;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet.Named;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;

public class ListTagContentsVariableData extends VariableData {

	public final VariableData level;
	public final VariableData registry;
	public final VariableData tag;
	
	public ListTagContentsVariableData(VariableData level, VariableData registry, VariableData tag) {
		this.level = level;
		this.registry = registry;
		this.tag = tag;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		tag.put("Registry", registry.save());
		tag.put("Tag", this.tag.save());
		return tag;
	}
	
	public static ListTagContentsVariableData load(CompoundTag tag) {
		return new ListTagContentsVariableData(VariableData.fromReg(tag.getCompound("Level")), VariableData.fromReg(tag.getCompound("Registry")), VariableData.fromReg(tag.getCompound("Tag")));
	}
	
	@Override
	public Object get() {
		ResourceKey<Registry<Object>> regKey = ResourceKey.createRegistryKey(ResourceLocation.parse(registry.getFlex()));
		Registry<Object> reg = level.<Level>getFlex().registryAccess().registryOrThrow(regKey);
		Optional<Named<Object>> tag = reg.getTag(TagKey.create(regKey, ResourceLocation.parse(this.tag.getFlex())));
		
		List<VariableData> list = Lists.newArrayList();
		
		if (tag.isPresent()) {
			for (Holder<Object> o : tag.get()) {
				list.add(new StringNewVariableData(reg.getKey(o.get()).toString()));
			}	
		}
		
		return list;
	}
	
	@Override
	public VariableData crystalise() {
		return new ListNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LIST_TAG_CONTENTS.get();
	}

}
