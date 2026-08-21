package com.alexander.ucm.packets;

import com.alexander.ucm.UCM;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public class UCMPacketHandler {

	public static SimpleChannel INSTANCE = NetworkRegistry.ChannelBuilder
			.named(new ResourceLocation(UCM.MODID, "messages")).clientAcceptedVersions("1"::equals)
			.serverAcceptedVersions("1"::equals).networkProtocolVersion(() -> "1").simpleChannel();

	private static int packetId = 0;

	private static int id() {
		return packetId++;
	}

	public static void register() {
		INSTANCE.messageBuilder(ClientboundSyncUCMEventsPacket.class, id(), NetworkDirection.PLAY_TO_CLIENT)
        .encoder(ClientboundSyncUCMEventsPacket::encode)
        .decoder(ClientboundSyncUCMEventsPacket::new)
        .consumerMainThread(ClientboundSyncUCMEventsPacket::onPacketReceived)
        .add();
		
		INSTANCE.messageBuilder(ClientboundSyncUCMDataOverridesPacket.class, id(), NetworkDirection.PLAY_TO_CLIENT)
        .encoder(ClientboundSyncUCMDataOverridesPacket::encode)
        .decoder(ClientboundSyncUCMDataOverridesPacket::new)
        .consumerMainThread(ClientboundSyncUCMDataOverridesPacket::onPacketReceived)
        .add();
		
		INSTANCE.messageBuilder(ClientboundSyncUCMUniversalKeyedDataPacket.class, id(), NetworkDirection.PLAY_TO_CLIENT)
        .encoder(ClientboundSyncUCMUniversalKeyedDataPacket::encode)
        .decoder(ClientboundSyncUCMUniversalKeyedDataPacket::new)
        .consumerMainThread(ClientboundSyncUCMUniversalKeyedDataPacket::onPacketReceived)
        .add();
		
		INSTANCE.messageBuilder(ServerboundUCMEventTriggerPacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
        .encoder(ServerboundUCMEventTriggerPacket::encode)
        .decoder(ServerboundUCMEventTriggerPacket::new)
        .consumerMainThread(ServerboundUCMEventTriggerPacket::onPacketReceived)
        .add();
		
		INSTANCE.messageBuilder(ClientboundUCMEventTriggerPacket.class, id(), NetworkDirection.PLAY_TO_CLIENT)
        .encoder(ClientboundUCMEventTriggerPacket::encode)
        .decoder(ClientboundUCMEventTriggerPacket::new)
        .consumerMainThread(ClientboundUCMEventTriggerPacket::onPacketReceived)
        .add();
		
		INSTANCE.messageBuilder(ServerboundEntityStoredDataUpdatedPacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
        .encoder(ServerboundEntityStoredDataUpdatedPacket::encode)
        .decoder(ServerboundEntityStoredDataUpdatedPacket::new)
        .consumerMainThread(ServerboundEntityStoredDataUpdatedPacket::onPacketReceived)
        .add();
		
		INSTANCE.messageBuilder(ClientboundEntityStoredDataUpdatedPacket.class, id(), NetworkDirection.PLAY_TO_CLIENT)
        .encoder(ClientboundEntityStoredDataUpdatedPacket::encode)
        .decoder(ClientboundEntityStoredDataUpdatedPacket::new)
        .consumerMainThread(ClientboundEntityStoredDataUpdatedPacket::onPacketReceived)
        .add();
    }

    public static <MSG> void sendToServer(MSG message) {
    	INSTANCE.sendToServer(message);
    }

    public static <MSG> void sendToPlayer(MSG message, ServerPlayer player) {
        INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), message);
    }
    
    public static <MSG> void sendToAllPlayers(MSG message, Level level) {
    	INSTANCE.send(PacketDistributor.DIMENSION.with(() -> level.dimension()), message);
    }
    
    public static <MSG> void sendToAllPlayers(MSG message) {
    	INSTANCE.send(PacketDistributor.ALL.noArg(), message);
    }
}