package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;

public class BoolItemOnCooldownVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData item;
	
	public BoolItemOnCooldownVariableData(VariableData entity, VariableData item) {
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
	
	public static BoolItemOnCooldownVariableData load(CompoundTag tag) {
		return new BoolItemOnCooldownVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Item")));
	}
	
	@Override
	public Object get() {
		return entity.<Player>getFlex().getCooldowns().isOnCooldown(ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(item.getFlex())));
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<Player>getFlex().getCooldowns().addCooldown(ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(item.getFlex())), (int)(setTo.<Number>getFlex().floatValue() * 20.0F));
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_ITEM_ON_COOLDOWN.get();
	}

}
