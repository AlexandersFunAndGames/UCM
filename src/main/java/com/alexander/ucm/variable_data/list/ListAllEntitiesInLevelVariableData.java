package com.alexander.ucm.variable_data.list;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.misc.CodeLinkVariableData;
import com.google.common.collect.Lists;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

public class ListAllEntitiesInLevelVariableData extends VariableData {

	public final VariableData level;	
	
	public ListAllEntitiesInLevelVariableData(VariableData level) {
		this.level = level;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		return tag;
	}
	
	public static ListAllEntitiesInLevelVariableData load(CompoundTag tag) {
		return new ListAllEntitiesInLevelVariableData(VariableData.fromReg(tag.getCompound("Level")));
	}
	
	@Override
	public Object get() {
		List<VariableData> l = Lists.newArrayList();
		
		level.<ServerLevel>getFlex().getAllEntities().forEach(entity -> {
			l.add(new CodeLinkVariableData(entity));
		});
		
		return l;
	}
	
	@Override
	public VariableData crystalise() {
		return new ListNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LIST_ALL_ENTITIES_IN_LEVEL.get();
	}

}
