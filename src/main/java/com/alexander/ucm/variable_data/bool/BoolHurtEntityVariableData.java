package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class BoolHurtEntityVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData damageType;
	public final VariableData directEntity;
	public final VariableData causingEntity;
	public final VariableData damage;
	
	public BoolHurtEntityVariableData(VariableData entity, VariableData damageType, VariableData directEntity, VariableData causingEntity, VariableData damage) {
		this.entity = entity;
		this.damageType = damageType;
		this.directEntity = directEntity;
		this.causingEntity = causingEntity;
		this.damage = damage;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("DamageType", damageType.save());
		tag.put("DirectEntity", directEntity.save());
		tag.put("CausingEntity", causingEntity.save());
		tag.put("Damage", damage.save());
		return tag;
	}
	
	public static BoolHurtEntityVariableData load(CompoundTag tag) {
		return new BoolHurtEntityVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("DamageType")), VariableData.fromReg(tag.getCompound("DirectEntity")), VariableData.fromReg(tag.getCompound("CausingEntity")), VariableData.fromReg(tag.getCompound("Damage")));
	}
	
	@Override
	public Object get() {
		Entity targ = entity.<Entity>getFlex();
		Entity direct = directEntity.<Entity>getFlex();
		Entity causing = causingEntity.<Entity>getFlex();
		boolean b = targ.hurt(targ.damageSources().source(ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.parse(damageType.getFlex())), direct == null ? causing : direct, causing), damage.<Number>getFlex().floatValue());
		if (b && causing != null && causing instanceof LivingEntity living) {
			living.setLastHurtMob(targ);
		}
		return b;
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_HURT_ENTITY.get();
	}

}