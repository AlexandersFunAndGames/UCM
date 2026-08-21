package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;

public class MoveEntityVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData motion;
	
	public MoveEntityVariableData(VariableData entity, VariableData motion) {
		this.entity = entity;
		this.motion = motion;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Motion", motion.save());
		return tag;
	}
	
	public static MoveEntityVariableData load(CompoundTag tag) {
		return new MoveEntityVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Motion")));
	}
	
	@Override
	public Object get() {
		Entity e = entity.<Entity>getFlex();
		e.move(MoverType.SELF, motion.getFlex());
		
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.MOVE_ENTITY.get();
	}

}