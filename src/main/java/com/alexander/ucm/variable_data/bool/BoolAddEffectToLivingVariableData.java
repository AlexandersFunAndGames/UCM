package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

public class BoolAddEffectToLivingVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData effect;
	public final VariableData amplifier;
	public final VariableData duration;
	public final VariableData ambient;
	public final VariableData showParticles;
	public final VariableData showIcon;
	public final VariableData causingEntity;
	
	public BoolAddEffectToLivingVariableData(VariableData entity, VariableData effect, VariableData amplifier, VariableData duration, VariableData ambient, VariableData showParticles, VariableData showIcon, VariableData causingEntity) {
		this.entity = entity;
		this.effect = effect;
		this.amplifier = amplifier;
		this.duration = duration;
		this.ambient = ambient;
		this.showParticles = showParticles;
		this.showIcon = showIcon;
		this.causingEntity = causingEntity;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Effect", effect.save());
		tag.put("Amplifier", amplifier.save());
		tag.put("Duration", duration.save());
		tag.put("Ambient", ambient.save());
		tag.put("ShowParticles", showParticles.save());
		tag.put("ShowIcon", showIcon.save());
		tag.put("CausingEntity", causingEntity.save());
		return tag;
	}
	
	public static BoolAddEffectToLivingVariableData load(CompoundTag tag) {
		return new BoolAddEffectToLivingVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Effect")), VariableData.fromReg(tag.getCompound("Amplifier")), VariableData.fromReg(tag.getCompound("Duration")), VariableData.fromReg(tag.getCompound("Ambient")), VariableData.fromReg(tag.getCompound("ShowParticles")), VariableData.fromReg(tag.getCompound("ShowIcon")), VariableData.fromReg(tag.getCompound("CausingEntity")));
	}
	
	@Override
	public Object get() {
		LivingEntity e = entity.<LivingEntity>getFlex();
		return e.addEffect(new MobEffectInstance(e.level().registryAccess().registry(Registries.MOB_EFFECT).get().get(ResourceLocation.parse(effect.getFlex())), 
				(int)(duration.<Number>getFlex().floatValue() * 20.0F), amplifier.<Number>getFlex().intValue(), ambient.getFlex(), showParticles.getFlex(), showIcon.getFlex()), causingEntity.getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_ADD_EFFECT_TO_LIVING.get();
	}

}