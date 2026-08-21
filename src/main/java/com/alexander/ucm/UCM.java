package com.alexander.ucm;

import org.slf4j.Logger;

import com.alexander.ucm.init.ParticleTypeInit;
import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.packets.UCMPacketHandler;
import com.mojang.logging.LogUtils;

import net.minecraft.util.RandomSource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

//Mod created by Alexander's Fun and Games
@Mod(UCM.MODID)
public class UCM {
	public static final String MODID = "ucm";
	public static final Logger LOGGER = LogUtils.getLogger();

	public static final RandomSource RANDOM = RandomSource.create();

	public UCM() {
		IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

		// modEventBus.addListener(this::addAttributes);
		modEventBus.addListener(this::commonSetup);
	
		VariableDataTypeInit.REGISTER.register(modEventBus);
		ParticleTypeInit.REGISTER.register(modEventBus);

		MinecraftForge.EVENT_BUS.register(this);

		modEventBus.addListener(this::addCreative);

		registerConfig();
	}

	private void registerConfig() {
		// ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT,
		// MiscClientConfig.SPEC, MODID + "/" + "misc_client.toml");
		// ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT,
		// MiscCommonConfig.SPEC, MODID + "/" + "misc_common.toml");
	}

	private void addAttributes(final EntityAttributeCreationEvent event) {

	}

	private void commonSetup(final FMLCommonSetupEvent event) {
		UCMPacketHandler.register();
	}

	private void addCreative(BuildCreativeModeTabContentsEvent event) {
		// if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
		// event.accept(ItemInit.REDSTONE_CHIP);
		// }
	}
}
//Mod created by Alexander's Fun and Games