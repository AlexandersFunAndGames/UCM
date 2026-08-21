package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

public class NumLivingEffectTimeVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData effect;
	
	public NumLivingEffectTimeVariableData(VariableData entity, VariableData effect) {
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
	
	public static NumLivingEffectTimeVariableData load(CompoundTag tag) {
		return new NumLivingEffectTimeVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Effect")));
	}
	
	@Override
	public Object get() {
		LivingEntity e = entity.<LivingEntity>getFlex();
		return (float)e.getEffect(e.level().registryAccess().registry(Registries.MOB_EFFECT).get().get(ResourceLocation.parse(effect.getFlex()))).getDuration() / 20.0F;
	}
	
	@Override
	public void set(VariableData setTo) {
		LivingEntity e = entity.<LivingEntity>getFlex();
		e.getEffect(e.level().registryAccess().registry(Registries.MOB_EFFECT).get().get(ResourceLocation.parse(effect.getFlex()))).duration = (int)(setTo.<Number>getFlex().floatValue() * 20.0F);
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LIVING_EFFECT_TIME.get();
	}

}