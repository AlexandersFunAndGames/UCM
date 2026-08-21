package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;

public class RemoveItemCooldownVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData item;
	
	public RemoveItemCooldownVariableData(VariableData entity, VariableData item) {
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
	
	public static RemoveItemCooldownVariableData load(CompoundTag tag) {
		return new RemoveItemCooldownVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Item")));
	}
	
	@Override
	public Object get() {
		entity.<Player>getFlex().getCooldowns().removeCooldown(ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(item.getFlex())));
		
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.REMOVE_ITEM_COOLDOWN.get();
	}

}
