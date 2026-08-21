package com.alexander.ucm.packets;

import java.util.List;
import java.util.function.Supplier;

import com.alexander.ucm.data.ucm_events.UCMEventRegistry;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.alexander.ucm.variable_data.list.ListNewVariableData;
import com.alexander.ucm.variable_data.misc.CodeLinkVariableData;
import com.google.common.collect.Lists;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

public class ServerboundUCMEventTriggerPacket {

	private final String trigger;
	private final VariableData keyedData;
	
    public ServerboundUCMEventTriggerPacket(String trigger, VariableData keyedData) {
    	this.trigger = trigger;
    	this.keyedData = keyedData;
    }

    public ServerboundUCMEventTriggerPacket(FriendlyByteBuf buf) {
    	trigger = buf.readUtf();
    	keyedData = VariableData.fromReg(buf.readNbt());
    }

    public void encode(FriendlyByteBuf buf) {
    	buf.writeUtf(trigger);
		buf.writeNbt(keyedData.save());
    }

    public void onPacketReceived(Supplier<NetworkEvent.Context> contextGetter) {
        NetworkEvent.Context context = contextGetter.get();
        context.enqueueWork(() -> {
        	VariableData k = keyedData;
        	List<VariableData> l = Lists.newArrayList();
        	l.addAll(k.getFlex());
        	l.add(KeyedData.variable(new KeyedData("triggering_player", new CodeLinkVariableData(context.getSender()))));
        	l.add(KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(context.getSender().level()))));
        	k = new ListNewVariableData(l);
        	UCMEventRegistry.triggerEvent(trigger, k);
        });
        context.setPacketHandled(true);
    }
}