package com.alexander.ucm.packets;

import java.util.function.Supplier;

import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.StoredDataInstance;

import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkEvent;

public class ClientboundEntityStoredDataUpdatedPacket {

	private final int id;
	private final String name;
	private final StoredDataInstance data;
	
    public ClientboundEntityStoredDataUpdatedPacket(int id, String name, StoredDataInstance data) {
    	this.id = id;
    	this.name = name;
    	this.data = data;
    }

    public ClientboundEntityStoredDataUpdatedPacket(FriendlyByteBuf buf) {
    	id = buf.readInt();
    	name = buf.readUtf();
    	if (buf.readBoolean()) {
    		data = new StoredDataInstance(buf.readNbt());
    	} else {
    		data = null;
    	}
    }

    public void encode(FriendlyByteBuf buf) {
    	buf.writeInt(id);
    	buf.writeUtf(name);
    	buf.writeBoolean(data != null);
    	if (data != null) {
    		buf.writeNbt(data.save());
    	}
    }

    public void onPacketReceived(Supplier<NetworkEvent.Context> contextGetter) {
        NetworkEvent.Context context = contextGetter.get();
        context.enqueueWork(() -> {
        	Entity e = Minecraft.getInstance().level.getEntity(id);
        	if (e != null && e instanceof HasStoredData hasStoredData) {
        		if (data != null) {
        			hasStoredData.storeData(name, data, false);
        		} else {
        			hasStoredData.removeStoredData(name, false);
        		}
        	}
        });
        context.setPacketHandled(true);
    }
}