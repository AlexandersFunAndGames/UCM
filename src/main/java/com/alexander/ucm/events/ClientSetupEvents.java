package com.alexander.ucm.events;

import com.alexander.ucm.UCM;
import com.alexander.ucm.init.ParticleTypeInit;
import com.alexander.ucm.particles.UCMCustomisableParticle;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(modid = UCM.MODID, bus = Bus.MOD, value = Dist.CLIENT)
public class ClientSetupEvents {
	
	@SubscribeEvent
    public static void registerParticleFactories(final RegisterParticleProvidersEvent event) {	
		event.registerSpecial(ParticleTypeInit.CUSTOMISABLE.get(), new UCMCustomisableParticle.Provider());
	}
	
	@SubscribeEvent
    public static void registerClientReloadListeners(final RegisterClientReloadListenersEvent event) {	
		event.registerReloadListener(UCMCustomisableParticle.ReloadListener.INSTANCE);
	}
}