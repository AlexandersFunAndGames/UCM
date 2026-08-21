package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public class HealLivingVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData amount;
	
	public HealLivingVariableData(VariableData entity, VariableData amount) {
		this.entity = entity;
		this.amount = amount;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Amount", amount.save());
		return tag;
	}
	
	public static HealLivingVariableData load(CompoundTag tag) {
		return new HealLivingVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Amount")));
	}
	
	
	@Override
	public Object get() {
		entity.<LivingEntity>getFlex().heal(amount.<Number>getFlex().floatValue());
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.HEAL_LIVING.get();
	}

}
