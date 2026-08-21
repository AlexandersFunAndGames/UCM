package com.alexander.ucm.variable_data.bool.calc;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.bool.BoolNewVariableData;

import net.minecraft.nbt.CompoundTag;

public class BoolListContainsNoneVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	
	public BoolListContainsNoneVariableData(VariableData a, VariableData b) {
		this.a = a;
		this.b = b;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("A", a.save());
		tag.put("B", b.save());
		return tag;
	}
	
	public static BoolListContainsNoneVariableData load(CompoundTag tag) {
		return new BoolListContainsNoneVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")));
	}
	
	@Override
	public Object get() {
		for (VariableData d : b.<List<VariableData>>getFlex()) {
			if (a.<List<VariableData>>getFlex().contains(d)) {
				return false;
			}
		}
		return true;
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_LIST_CONTAINS_NONE.get();
	}

}
