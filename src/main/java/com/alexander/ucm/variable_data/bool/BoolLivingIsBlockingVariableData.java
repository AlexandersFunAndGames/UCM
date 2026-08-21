package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public class BoolLivingIsBlockingVariableData extends VariableData {

	public final VariableData entity;
	
	public BoolLivingIsBlockingVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static BoolLivingIsBlockingVariableData load(CompoundTag tag) {
		return new BoolLivingIsBlockingVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<LivingEntity>getFlex().isBlocking();
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_LIVING_IS_BLOCKING.get();
	}

}
