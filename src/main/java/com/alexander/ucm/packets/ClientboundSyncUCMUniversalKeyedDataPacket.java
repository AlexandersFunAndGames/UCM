package com.alexander.ucm.packets;

import java.util.Map;
import java.util.function.Supplier;

import com.alexander.ucm.data.ucm_universal_keyed_data.UCMUniversalKeyedData;
import com.alexander.ucm.data.ucm_universal_keyed_data.UCMUniversalKeyedDataRegistry;
import com.google.common.collect.Maps;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

public class ClientboundSyncUCMUniversalKeyedDataPacket {

	private final Map<ResourceLocation, UCMUniversalKeyedData> data;
	
    public ClientboundSyncUCMUniversalKeyedDataPacket(Map<ResourceLocation, UCMUniversalKeyedData> data) {
    	this.data = data;
    }

    public ClientboundSyncUCMUniversalKeyedDataPacket(FriendlyByteBuf buf) {
    	data = Maps.newHashMap();
    	
    	CompoundTag tag = buf.readAnySizeNbt();
    	
    	ListTag list = tag.getList("Data", 10);
    	
		for (int i = 0; i < list.size(); i++) {
			CompoundTag tag1 = list.getCompound(i);
			data.put(ResourceLocation.parse(tag1.getString("Location")), UCMUniversalKeyedData.load(tag1.getCompound("Value")));
		}
    }

    public void encode(FriendlyByteBuf buf) {
    	CompoundTag tag = new CompoundTag();
    	tag.put("Data", new ListTag());
    	data.forEach((l, v) -> {
			CompoundTag t = new CompoundTag();
			t.putString("Location", l.toString());
			t.put("Value", v.save());
			tag.getList("Data", 10).add(t);
		});
		buf.writeNbt(tag);
    }

    public void onPacketReceived(Supplier<NetworkEvent.Context> contextGetter) {
        NetworkEvent.Context context = contextGetter.get();
        context.enqueueWork(() -> {
        	UCMUniversalKeyedDataRegistry.REGISTRY.setData(this.data);
        });
        context.setPacketHandled(true);
    }
}