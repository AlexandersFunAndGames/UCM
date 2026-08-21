package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;

public class BoolMobCanPickUpLootVariableData extends VariableData {

	public final VariableData entity;
	
	public BoolMobCanPickUpLootVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static BoolMobCanPickUpLootVariableData load(CompoundTag tag) {
		return new BoolMobCanPickUpLootVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Mob>getFlex().canPickUpLoot();
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<Mob>getFlex().setCanPickUpLoot(setTo.getFlex());
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_MOB_CAN_PICK_UP_LOOT.get();
	}

}
