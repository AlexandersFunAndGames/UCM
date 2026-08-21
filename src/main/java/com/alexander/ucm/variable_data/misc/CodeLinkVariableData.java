package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

public class CodeLinkVariableData extends VariableData {

	public Object object;
	
	public CodeLinkVariableData(Object object) {
		this.object = object;
	}
	
	@Override
	public Object get() {
		return object;
	}
	
	@Override
	public void set(VariableData setTo) {
		object = setTo.getFlex();
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NULL.get();
	}

}