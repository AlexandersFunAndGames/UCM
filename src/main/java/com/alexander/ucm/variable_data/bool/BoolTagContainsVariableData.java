package com.alexander.ucm.variable_data.bool;

import java.util.Optional;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet.Named;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;

public class BoolTagContainsVariableData extends VariableData {

	public final VariableData level;
	public final VariableData registry;
	public final VariableData tag;
	public final VariableData data;
	
	public BoolTagContainsVariableData(VariableData level, VariableData registry, VariableData tag, VariableData data) {
		this.level = level;
		this.registry = registry;
		this.tag = tag;
		this.data = data;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		tag.put("Registry", registry.save());
		tag.put("Tag", this.tag.save());
		tag.put("Data", data.save());
		return tag;
	}
	
	public static BoolTagContainsVariableData load(CompoundTag tag) {
		return new BoolTagContainsVariableData(VariableData.fromReg(tag.getCompound("Level")), VariableData.fromReg(tag.getCompound("Registry")), VariableData.fromReg(tag.getCompound("Tag")), VariableData.fromReg(tag.getCompound("Data")));
	}
	
	@Override
	public Object get() {
		ResourceKey<Registry<Object>> regKey = ResourceKey.createRegistryKey(ResourceLocation.parse(registry.getFlex()));
		Registry<Object> reg = level.<Level>getFlex().registryAccess().registryOrThrow(regKey);
		Optional<Named<Object>> tag = reg.getTag(TagKey.create(regKey, ResourceLocation.parse(this.tag.getFlex())));
		
		Object getFlex = data.getFlex();
		
		if (tag.isPresent()) {
			for (Holder<Object> o : tag.get()) {
				if (reg.getKey(o.get()).toString().equals(getFlex)) {
					return true;
				}
			}	
		}
		
		return false;
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_TAG_CONTAINS.get();
	}

}
