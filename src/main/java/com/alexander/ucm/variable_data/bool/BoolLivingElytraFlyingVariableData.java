package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public class BoolLivingElytraFlyingVariableData extends VariableData {

	public final VariableData entity;
	
	public BoolLivingElytraFlyingVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static BoolLivingElytraFlyingVariableData load(CompoundTag tag) {
		return new BoolLivingElytraFlyingVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<LivingEntity>getFlex().isFallFlying();
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<LivingEntity>getFlex().setSharedFlag(7, setTo.getFlex());
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_LIVING_ELYTRA_FLYING.get();
	}

}
