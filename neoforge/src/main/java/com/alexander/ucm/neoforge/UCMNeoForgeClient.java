package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.ModelExport;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@Mod(value = Constants.MOD_ID, dist = Dist.CLIENT)
public class UCMNeoForgeClient {
	public UCMNeoForgeClient(ModContainer container) {
		container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> {
			EditorClient.clear();
			ClientAnimations.reset();
		});
		NeoForge.EVENT_BUS.addListener(RegisterClientCommandsEvent.class, event -> ModelExport.register(event.getDispatcher(), event.getBuildContext()));
		NeoForge.EVENT_BUS.addListener(EntityLeaveLevelEvent.class, event -> {
			if (event.getLevel().isClientSide) ClientAnimations.remove(event.getEntity().getId());
		});
		NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, event -> {
			if (FirstPerson.on()) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, event -> {
			if (event.getLevel().isClientSide()) ClientAnimations.clear();
		});
	}
}
