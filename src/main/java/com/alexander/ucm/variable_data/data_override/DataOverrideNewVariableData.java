package com.alexander.ucm.variable_data.data_override;

import com.alexander.ucm.data.ucm_data_overrides.UCMDataOverride;
import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class DataOverrideNewVariableData extends VariableData {

	public UCMDataOverride value;
	
	public DataOverrideNewVariableData(UCMDataOverride value) {
		this.value = value;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Value", value.save());
		return tag;
	}
	
	public static DataOverrideNewVariableData load(CompoundTag tag) {
		return new DataOverrideNewVariableData(UCMDataOverride.load(tag.getCompound("Value")));
	}

	@Override
	public Object get() {
		return value;
	}
	
	@Override
	public void set(VariableData setTo) {
		value = setTo.getFlex();
	}
	
	@Override
	public VariableData crystalise() {
		return this;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.DATA_OVERRIDE_NEW.get();
	}

}