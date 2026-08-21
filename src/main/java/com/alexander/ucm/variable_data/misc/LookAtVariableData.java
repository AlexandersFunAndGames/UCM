package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class LookAtVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData pos;
	
	public LookAtVariableData(VariableData entity, VariableData pos) {
		this.entity = entity;
		this.pos = pos;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Pos", pos.save());
		return tag;
	}
	
	public static LookAtVariableData load(CompoundTag tag) {
		return new LookAtVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Pos")));
	}
	
	@Override
	public Object get() {
		entity.<Entity>getFlex().lookAt(Anchor.EYES, pos.getFlex());
		
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LOOK_AT.get();
	}

}