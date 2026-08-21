package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class LoadNBTIntoEntityVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData nbt;
	
	public LoadNBTIntoEntityVariableData(VariableData entity, VariableData nbt) {
		this.entity = entity;
		this.nbt = nbt;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("NBT", nbt.save());
		return tag;
	}
	
	public static LoadNBTIntoEntityVariableData load(CompoundTag tag) {
		return new LoadNBTIntoEntityVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("NBT")));
	}
	
	@Override
	public Object get() {
		Entity e = entity.<Entity>getFlex();
		CompoundTag tag = e.saveWithoutId(new CompoundTag());
		CompoundTag tag2 = nbt.getFlex();
		tag2.tags.forEach((n, t) -> {
			tag.tags.put(n, t);
		});
		e.load(tag);
		
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LOAD_NBT_INTO_ENTITY.get();
	}

}