package com.alexander.ucm.variable_data.entity;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

public class EntityLocalPlayerVariableData extends VariableData {
	
	public static EntityLocalPlayerVariableData load(CompoundTag tag) {
		return new EntityLocalPlayerVariableData();
	}
	
	@Override
	public Object get() {
		return Minecraft.getInstance().player;
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ENTITY_LOCAL_PLAYER.get();
	}

}
