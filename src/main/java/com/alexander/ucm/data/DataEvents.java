package com.alexander.ucm.data;

import com.alexander.ucm.UCM;
import com.alexander.ucm.data.ucm_data_overrides.UCMDataOverrideRegistry;
import com.alexander.ucm.data.ucm_events.UCMEventRegistry;
import com.alexander.ucm.data.ucm_universal_keyed_data.UCMUniversalKeyedDataRegistry;
import com.alexander.ucm.packets.ClientboundSyncUCMDataOverridesPacket;
import com.alexander.ucm.packets.ClientboundSyncUCMEventsPacket;
import com.alexander.ucm.packets.ClientboundSyncUCMUniversalKeyedDataPacket;
import com.alexander.ucm.packets.UCMPacketHandler;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.PacketDistributor.PacketTarget;

@Mod.EventBusSubscriber(modid = UCM.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class DataEvents {

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event)
    {
    	event.addListener(UCMUniversalKeyedDataRegistry.REGISTRY);
        event.addListener(UCMEventRegistry.REGISTRY);
        event.addListener(UCMDataOverrideRegistry.REGISTRY);
    }
    
    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event)
    {
    	ServerPlayer player = event.getPlayer();
        PacketTarget target = player == null ? PacketDistributor.ALL.noArg() : PacketDistributor.PLAYER.with(() -> player);
        
        UCMPacketHandler.INSTANCE.send(target, new ClientboundSyncUCMUniversalKeyedDataPacket(UCMUniversalKeyedDataRegistry.REGISTRY.getData()));
        UCMPacketHandler.INSTANCE.send(target, new ClientboundSyncUCMEventsPacket(UCMEventRegistry.REGISTRY.getData()));
        UCMPacketHandler.INSTANCE.send(target, new ClientboundSyncUCMDataOverridesPacket(UCMDataOverrideRegistry.REGISTRY.getData()));
    }
}