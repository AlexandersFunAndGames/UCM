package com.alexander.ucm.variable_data.misc;

import java.util.List;

import com.alexander.ucm.data.ucm_events.UCMEventRegistry;
import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.packets.ClientboundUCMEventTriggerPacket;
import com.alexander.ucm.packets.UCMPacketHandler;
import com.alexander.ucm.packets.ServerboundUCMEventTriggerPacket;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.list.ListNewVariableData;
import com.google.common.collect.Lists;

import net.minecraft.nbt.CompoundTag;

public class TriggerUCMEventVariableData extends VariableData {

	public final VariableData trigger;
	public final VariableData keyedData;
	public final VariableData triggerOnCurrentSide;
	public final VariableData syncToClient;
	public final VariableData syncToServer;
	
	public TriggerUCMEventVariableData(VariableData trigger, VariableData keyedData, VariableData triggerOnCurrentSide, VariableData syncToClient, VariableData syncToServer) {
		this.trigger = trigger;
		this.keyedData = keyedData;
		this.triggerOnCurrentSide = triggerOnCurrentSide;
		this.syncToClient = syncToClient;
		this.syncToServer = syncToServer;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Trigger", trigger.save());
		tag.put("KeyedData", keyedData.save());
		tag.put("TriggerOnCurrentSide", triggerOnCurrentSide.save());
		tag.put("SyncToClient", syncToClient.save());
		tag.put("SyncToServer", syncToServer.save());
		return tag;
	}
	
	public static TriggerUCMEventVariableData load(CompoundTag tag) {
		return new TriggerUCMEventVariableData(VariableData.fromReg(tag.getCompound("Trigger")), VariableData.fromReg(tag.getCompound("KeyedData")), VariableData.fromReg(tag.getCompound("TriggerOnCurrentSide")), VariableData.fromReg(tag.getCompound("SyncToClient")), VariableData.fromReg(tag.getCompound("SyncToServer")));
	}
	
	@SuppressWarnings("unchecked")
	@Override
	public Object get() {
		String triggerString = trigger.getFlex();
		
		List<VariableData> l = Lists.newArrayList();
		
		if (keyedData.getFlex() instanceof List dl) {
    		for (VariableData varData : (List<VariableData>)dl) {
    			l.add(varData.crystalise());   			
    		}
		} else {
			l.add(keyedData.crystalise());
		}
		
		VariableData keyedDataCrystalised = new ListNewVariableData(l);
		
		if (triggerOnCurrentSide.<Boolean>getFlex()) {
			UCMEventRegistry.triggerEvent(triggerString, keyedDataCrystalised);
		}
		if (syncToClient.<Boolean>getFlex()) {
			UCMPacketHandler.sendToAllPlayers(new ClientboundUCMEventTriggerPacket(triggerString, keyedDataCrystalised));
		}
		if (syncToServer.<Boolean>getFlex()) {
			UCMPacketHandler.sendToServer(new ServerboundUCMEventTriggerPacket(triggerString, keyedDataCrystalised));
		}
		
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.TRIGGER_UCM_EVENT.get();
	}

}