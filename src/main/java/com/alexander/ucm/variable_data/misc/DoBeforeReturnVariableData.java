package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class DoBeforeReturnVariableData extends VariableData {

	public final VariableData doo;
	public final VariableData returnn;
	
	public DoBeforeReturnVariableData(VariableData doo, VariableData returnn) {
		this.doo = doo;
		this.returnn = returnn;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Do", doo.save());
		tag.put("Return", returnn.save());
		return tag;
	}
	
	public static DoBeforeReturnVariableData load(CompoundTag tag) {
		return new DoBeforeReturnVariableData(VariableData.fromReg(tag.getCompound("Do")), VariableData.fromReg(tag.getCompound("Return")));
	}
	
	@Override
	public Object get() {
		doo.getFlex();
		return returnn.getFlex();
	}
	
	@Override
	public VariableData crystalise() {
		return returnn.crystalise();
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.DO_BEFORE_RETURN.get();
	}

}