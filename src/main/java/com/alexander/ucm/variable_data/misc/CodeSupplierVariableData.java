package com.alexander.ucm.variable_data.misc;

import java.util.function.Supplier;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

public class CodeSupplierVariableData extends VariableData {

	public Supplier<Object> supplier;
	
	public CodeSupplierVariableData(Supplier<Object> supplier) {
		this.supplier = supplier;
	}
	
	@Override
	public Object get() {
		return supplier.get();
	}
	
	@Override
	public void set(VariableData setTo) {
		supplier = () -> setTo.getFlex();
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NULL.get();
	}

}