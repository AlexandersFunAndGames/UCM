package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class LivingSwingHandVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData hand;
	
	public LivingSwingHandVariableData(VariableData entity, VariableData hand) {
		this.entity = entity;
		this.hand = hand;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Hand", hand.save());
		return tag;
	}
	
	public static LivingSwingHandVariableData load(CompoundTag tag) {
		return new LivingSwingHandVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Hand")));
	}
	
	
	@Override
	public Object get() {
		entity.<LivingEntity>getFlex().swing(Enum.valueOf(InteractionHand.class, hand.getFlex()));
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LIVING_SWING_HAND.get();
	}

}
