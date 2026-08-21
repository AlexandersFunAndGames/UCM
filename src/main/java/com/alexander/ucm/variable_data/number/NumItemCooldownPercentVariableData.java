package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;

public class NumItemCooldownPercentVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData item;
	
	public NumItemCooldownPercentVariableData(VariableData entity, VariableData item) {
		this.entity = entity;
		this.item = item;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Item", item.save());
		return tag;
	}
	
	public static NumItemCooldownPercentVariableData load(CompoundTag tag) {
		return new NumItemCooldownPercentVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Item")));
	}
	
	@Override
	public Object get() {
		return entity.<Player>getFlex().getCooldowns().getCooldownPercent(ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(item.getFlex())), 0) * 100.0F;
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_ITEM_COOLDOWN_PERCENT.get();
	}

}
