package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class WhileVariableData extends VariableData {

	public final VariableData condition;
	public final VariableData doo;
	
	public WhileVariableData(VariableData condition, VariableData doo) {
		this.condition = condition;
		this.doo = doo;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Condition", condition.save());
		tag.put("Do", doo.save());
		return tag;
	}
	
	public static WhileVariableData load(CompoundTag tag) {
		return new WhileVariableData(VariableData.fromReg(tag.getCompound("Condition")), VariableData.fromReg(tag.getCompound("Do")));
	}
	
	@Override
	public Object get() {
		while (condition.<Boolean>getFlex()) {
			doo.getFlex();
		}
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.WHILE.get();
	}

}