package com.alexander.ucm.variable_data.string;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public class StringLivingLastDamageTypeVariableData extends VariableData {

	public final VariableData entity;
	
	public StringLivingLastDamageTypeVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static StringLivingLastDamageTypeVariableData load(CompoundTag tag) {
		return new StringLivingLastDamageTypeVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		LivingEntity e = entity.<LivingEntity>getFlex();
		return e.getLastDamageSource() != null ? e.level().registryAccess().registry(Registries.DAMAGE_TYPE).get().getKey(e.getLastDamageSource().type()) : null;
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_LIVING_LAST_DAMAGE_TYPE.get();
	}

}
