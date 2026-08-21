package com.alexander.ucm.variable_data.list;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.alexander.ucm.variable_data.misc.CodeLinkVariableData;
import com.google.common.collect.Lists;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

public class ListEntitiesInBBVariableData extends VariableData {

	public final VariableData level;	
	public final VariableData bb;
	public final VariableData entity;
	public final VariableData condition;
	public final VariableData currentEntityKey;
	
	public ListEntitiesInBBVariableData(VariableData level, VariableData bb, VariableData entity, VariableData condition, VariableData currentEntityKey) {
		this.level = level;
		this.bb = bb;
		this.entity = entity;
		this.condition = condition;
		this.currentEntityKey = currentEntityKey;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		tag.put("BB", bb.save());
		tag.put("Entity", entity.save());
		tag.put("Condition", condition.save());
		tag.put("CurrentEntityKey", currentEntityKey.save());
		return tag;
	}
	
	public static ListEntitiesInBBVariableData load(CompoundTag tag) {
		return new ListEntitiesInBBVariableData(VariableData.fromReg(tag.getCompound("Level")), VariableData.fromReg(tag.getCompound("BB")), VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Condition")), VariableData.fromReg(tag.getCompound("CurrentEntityKey")));
	}
	
	@Override
	public Object get() {
		List<VariableData> l = Lists.newArrayList();
		
		level.<Level>getFlex().getEntities(entity.<Entity>getFlex(), bb.getFlex(), (e) -> { return KeyedData.performTask(condition, KeyedData.variable(new KeyedData(currentEntityKey.getFlex(), new CodeLinkVariableData(e)))); }).forEach(entity -> {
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
		return VariableDataTypeInit.LIST_ENTITIES_IN_BB.get();
	}

}
