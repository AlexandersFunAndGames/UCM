package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.UCM;
import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class PrintDebugVariableData extends VariableData {

	public final VariableData toLog;
	
	public PrintDebugVariableData(VariableData toLog) {
		this.toLog = toLog;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("ToLog", toLog.save());
		return tag;
	}
	
	public static PrintDebugVariableData load(CompoundTag tag) {
		return new PrintDebugVariableData(VariableData.fromReg(tag.getCompound("ToLog")));
	}

	@Override
	public Object get() {
		Object o = toLog.getFlex();
		UCM.LOGGER.debug(o == null ? "null" : o.toString());
		return o;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.PRINT_DEBUG.get();
	}

}