package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.alexander.ucm.variable_data.number.NumNewVariableData;

import net.minecraft.nbt.CompoundTag;

public class ForCountVariableData extends VariableData {

	public final VariableData times;
	public final VariableData doFor;
	public final VariableData countKey;
	public final VariableData breakKey;
	
	public ForCountVariableData(VariableData times, VariableData doFor, VariableData countKey, VariableData breakKey) {
		this.times = times;
		this.doFor = doFor;
		this.countKey = countKey;
		this.breakKey = breakKey;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Times", times.save());
		tag.put("DoFor", doFor.save());
		tag.put("CountKey", countKey.save());
		tag.put("BreakKey", breakKey.save());
		return tag;
	}
	
	public static ForCountVariableData load(CompoundTag tag) {
		return new ForCountVariableData(VariableData.fromReg(tag.getCompound("Times")), VariableData.fromReg(tag.getCompound("DoFor")), VariableData.fromReg(tag.getCompound("CountKey")), VariableData.fromReg(tag.getCompound("BreakKey")));
	}
	
	@Override
	public Object get() {
		Object currentResult = null;
		String s = breakKey.getFlex();
		for (int i = 0; i < times.<Number>getFlex().intValue(); i++) {
			KeyedData.add(new KeyedData(countKey.getFlex(), new NumNewVariableData(i)));
			currentResult = doFor.getFlex();
			if (KeyedData.get(s) != null) {
				KeyedData.remove(s);
				break;
			}
		}
		
		return currentResult;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.FOR_COUNT.get();
	}

}