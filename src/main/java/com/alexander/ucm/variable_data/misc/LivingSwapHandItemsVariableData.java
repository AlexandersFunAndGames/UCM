package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class LivingSwapHandItemsVariableData extends VariableData {

	public final VariableData entity;
	
	public LivingSwapHandItemsVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static LivingSwapHandItemsVariableData load(CompoundTag tag) {
		return new LivingSwapHandItemsVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	
	@Override
	public Object get() {
		entity.<LivingEntity>getFlex().swapHandItems();
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LIVING_SWAP_HAND_ITEMS.get();
	}

}
