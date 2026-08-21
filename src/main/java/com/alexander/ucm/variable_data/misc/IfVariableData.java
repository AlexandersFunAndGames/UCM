package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class IfVariableData extends VariableData {

	public final VariableData condition;
	public final VariableData then;	
	public final VariableData elze;	
	
	public IfVariableData(VariableData condition, VariableData then, VariableData elze) {
		this.condition = condition;
		this.then = then;
		this.elze = elze;	
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Condition", condition.save());
		tag.put("Then", then.save());	
		tag.put("Else", elze.save());
		return tag;
	}
	
	public static IfVariableData load(CompoundTag tag) {
		return new IfVariableData(VariableData.fromReg(tag.getCompound("Condition")), VariableData.fromReg(tag.getCompound("Then")), VariableData.fromReg(tag.getCompound("Else")));
	}
	
	@Override
	public Object get() {
		if (condition.<Boolean>getFlex()) {
			return then.getFlex();
		} else {
			return elze.getFlex();
		}
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.IF.get();
	}

}