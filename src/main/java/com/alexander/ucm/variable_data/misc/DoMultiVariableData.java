package com.alexander.ucm.variable_data.misc;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;

import net.minecraft.nbt.CompoundTag;

public class DoMultiVariableData extends VariableData {

	public final VariableData doo;
	public final VariableData breakKey;
	
	public DoMultiVariableData(VariableData doo, VariableData breakKey) {
		this.doo = doo;
		this.breakKey = breakKey;
	}	

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Do", doo.save());
		tag.put("BreakKey", breakKey.save());
		return tag;
	}
	
	public static DoMultiVariableData load(CompoundTag tag) {
		return new DoMultiVariableData(VariableData.fromReg(tag.getCompound("Do")), VariableData.fromReg(tag.getCompound("BreakKey")));
	}
	
	@Override
	public Object get() {
		List<VariableData> l = doo.<List<VariableData>>getFlex();
		Object currentResult = null;
		String s = breakKey.getFlex();
		for (VariableData data : l) {			
			currentResult = data.getFlex();
			if (KeyedData.get(s) != null) {
				KeyedData.remove(s);
				break;
			}
		}
		return currentResult;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.DO_MULTI.get();
	}

}