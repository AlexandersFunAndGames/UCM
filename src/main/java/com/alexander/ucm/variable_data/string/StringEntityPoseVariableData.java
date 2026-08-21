package com.alexander.ucm.variable_data.string;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;

public class StringEntityPoseVariableData extends VariableData {

	public final VariableData entity;
	
	public StringEntityPoseVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static StringEntityPoseVariableData load(CompoundTag tag) {
		return new StringEntityPoseVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().getPose().name();
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<Entity>getFlex().setPose(Enum.valueOf(Pose.class, setTo.getFlex()));
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_ENTITY_POSE.get();
	}

}
