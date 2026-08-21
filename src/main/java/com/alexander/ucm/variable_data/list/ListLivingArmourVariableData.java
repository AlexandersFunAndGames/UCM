package com.alexander.ucm.variable_data.list;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.itemstack.ItemStackNewVariableData;
import com.alexander.ucm.variable_data.misc.CodeLinkVariableData;
import com.google.common.collect.Lists;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public class ListLivingArmourVariableData extends VariableData {

	public final VariableData entity;
	
	public ListLivingArmourVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static ListLivingArmourVariableData load(CompoundTag tag) {
		return new ListLivingArmourVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		List<VariableData> l = Lists.newArrayList();
		
		entity.<LivingEntity>getFlex().getArmorSlots().forEach((stack) -> {
			l.add(new ItemStackNewVariableData(stack));
		});
		
		return l;
	}
	
	@Override
	public VariableData crystalise() {
		return new ListNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LIST_LIVING_ARMOUR.get();
	}

}
