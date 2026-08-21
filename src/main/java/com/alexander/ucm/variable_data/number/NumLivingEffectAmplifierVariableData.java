package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

public class NumLivingEffectAmplifierVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData effect;
	
	public NumLivingEffectAmplifierVariableData(VariableData entity, VariableData effect) {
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
	
	public static NumLivingEffectAmplifierVariableData load(CompoundTag tag) {
		return new NumLivingEffectAmplifierVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Effect")));
	}
	
	@Override
	public Object get() {
		LivingEntity e = entity.<LivingEntity>getFlex();
		return e.getEffect(e.level().registryAccess().registry(Registries.MOB_EFFECT).get().get(ResourceLocation.parse(effect.getFlex()))).getAmplifier();
	}
	
	@Override
	public void set(VariableData setTo) {
		LivingEntity e = entity.<LivingEntity>getFlex();
		e.getEffect(e.level().registryAccess().registry(Registries.MOB_EFFECT).get().get(ResourceLocation.parse(effect.getFlex()))).amplifier = setTo.<Number>getFlex().intValue();
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LIVING_EFFECT_AMPLIFIER.get();
	}

}
