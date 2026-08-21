package com.alexander.ucm.variable_data.misc;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.alexander.ucm.variable_data.number.NumNewVariableData;

import net.minecraft.nbt.CompoundTag;

public class ForEachVariableData extends VariableData {

	public final VariableData list;
	public final VariableData doFor;
	public final VariableData elementKey;
	public final VariableData indexKey;
	public final VariableData breakKey;
	
	public ForEachVariableData(VariableData list, VariableData doFor, VariableData elementKey, VariableData indexKey, VariableData breakKey) {
		this.list = list;
		this.doFor = doFor;
		this.elementKey = elementKey;
		this.indexKey = indexKey;
		this.breakKey = breakKey;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("List", list.save());
		tag.put("DoFor", doFor.save());
		tag.put("ElementKey", elementKey.save());
		tag.put("IndexKey", indexKey.save());
		tag.put("BreakKey", breakKey.save());
		return tag;
	}
	
	public static ForEachVariableData load(CompoundTag tag) {
		return new ForEachVariableData(VariableData.fromReg(tag.getCompound("List")), VariableData.fromReg(tag.getCompound("DoFor")), VariableData.fromReg(tag.getCompound("ElementKey")), VariableData.fromReg(tag.getCompound("IndexKey")), VariableData.fromReg(tag.getCompound("BreakKey")));
	}
	
	@Override
	public Object get() {
		List<VariableData> l = list.<List<VariableData>>getFlex();
		Object currentResult = null;
		String s = breakKey.getFlex();
		for (int i = 0; i < l.size(); i++) {
			KeyedData.add(new KeyedData(elementKey.getFlex(), l.get(i)));
			KeyedData.add(new KeyedData(indexKey.getFlex(), new NumNewVariableData(i)));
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
		return VariableDataTypeInit.FOR_EACH.get();
	}

}