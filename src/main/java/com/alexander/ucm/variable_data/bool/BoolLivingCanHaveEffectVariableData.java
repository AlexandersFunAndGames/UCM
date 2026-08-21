package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

public class BoolLivingCanHaveEffectVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData effect;
	
	public BoolLivingCanHaveEffectVariableData(VariableData entity, VariableData effect) {
		this.entity = entity;
		this.effect = effect;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Effect", effect.save());
		return tag;
	}
	
	public static BoolLivingCanHaveEffectVariableData load(CompoundTag tag) {
		return new BoolLivingCanHaveEffectVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Effect")));
	}
	
	@Override
	public Object get() {
		LivingEntity e = entity.<LivingEntity>getFlex();
		return e.canBeAffected(new MobEffectInstance(e.level().registryAccess().registry(Registries.MOB_EFFECT).get().get(ResourceLocation.parse(effect.getFlex())), 0));
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_LIVING_CAN_HAVE_EFFECT.get();
	}

}
