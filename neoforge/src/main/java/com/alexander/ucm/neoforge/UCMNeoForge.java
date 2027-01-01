package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.UCM;
import com.alexander.ucm.command.UCMCommand;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.neoforge.compat.carryon.CarryOnCompat;
import com.alexander.ucm.neoforge.compat.irons_artifice.GunBlocks;
import com.alexander.ucm.neoforge.compat.irons_artifice.GunTriggers;
import com.alexander.ucm.neoforge.compat.spells.SpellBlocks;
import com.alexander.ucm.neoforge.compat.spells.SpellTriggers;
import com.alexander.ucm.neoforge.compat.spells.Spells;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.node.Nodes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Map;
import java.util.stream.Stream;

@Mod(Constants.MOD_ID)
public class UCMNeoForge {
	private static final boolean GUNS = ModList.get().isLoaded("irons_artifice");

	public UCMNeoForge(IEventBus modEventBus, ModContainer container) {
		UCM.init();
		if (ModList.get().isLoaded("carryon")) CarryOnCompat.register();
		Spells.register();
		if (GUNS) GunTriggers.listen();
		container.registerConfig(ModConfig.Type.SERVER, UCMConfig.SPEC);
		modEventBus.addListener(NewRegistryEvent.class, UCMNeoForge::newRegistries);
		modEventBus.addListener(RegisterEvent.class, UCMNeoForge::registerAll);
		modEventBus.addListener(RegisterPayloadHandlersEvent.class, UCMPayloads::register);
		NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, event -> {
			var context = event.getConditionContext();
			event.addListener(new ScriptReloadListener(event.getRegistryAccess(),
				() -> Materials.known(filled(context, Registries.ENTITY_TYPE), filled(context, Registries.ITEM), filled(context, Registries.BLOCK))));
		});
		NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> UCMCommand.register(event.getDispatcher(), event.getBuildContext()));
		NeoForge.EVENT_BUS.addListener(TagsUpdatedEvent.class, event -> {
			if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) ScriptReloadListener.installPending();
		});
		ScriptEvents.register();
		CombatEvents.register();
		LifecycleEvents.register();
	}

	private static <T> Stream<ResourceLocation> filled(ICondition.IContext context, ResourceKey<Registry<T>> registry) {
		return context.getAllTags(registry).entrySet().stream().filter(tag -> !tag.getValue().isEmpty()).map(Map.Entry::getKey);
	}

	private static void newRegistries(NewRegistryEvent event) {
		event.register(ScriptRegistries.NODE_TYPES);
		event.register(ScriptRegistries.PROPERTIES);
		event.register(Triggers.REGISTRY);
	}

	private static void registerAll(RegisterEvent event) {
		event.register(ScriptRegistries.NODE_TYPE_KEY, registry -> {
			Nodes.register(registry::register);
			if (Spells.system() != null) SpellBlocks.register(Nodes.in("spells", registry::register));
			if (Spells.mana() != null) SpellBlocks.registerMana(Nodes.in("spells", registry::register));
			if (GUNS) GunBlocks.register(Nodes.in("guns", registry::register));
		});
		event.register(ScriptRegistries.PROPERTY_KEY, registry -> Nodes.properties(registry::register));
		event.register(Triggers.KEY, registry -> {
			Triggers.register(registry::register);
			if (Spells.system() != null) SpellTriggers.register(registry::register);
			if (GUNS) GunTriggers.register(registry::register);
		});
		event.register(Registries.ENTITY_TYPE, registry -> registry.register(Constants.id("thrown_weapon"), UCMEntities.THROWN_WEAPON));
		event.register(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, registry -> {
			registry.register(Constants.id("data"), UCMAttachments.DATA);
			registry.register(Constants.id("world_data"), UCMAttachments.WORLD);
			registry.register(Constants.id("synced_data"), UCMAttachments.SYNCED);
			registry.register(Constants.id("self_data"), UCMAttachments.SELF);
			registry.register(Constants.id("behaviors"), UCMAttachments.BEHAVIORS);
			registry.register(Constants.id("effects"), UCMAttachments.EFFECTS);
			registry.register(Constants.id("states"), UCMAttachments.STATES);
			registry.register(Constants.id("combo"), UCMAttachments.COMBO);
			registry.register(Constants.id("lock_on"), UCMAttachments.LOCK_ON);
		});
	}

	// gametest mock players never negotiate channels
	public static void sendIfListening(ServerPlayer player, CustomPacketPayload payload) {
		if (player.connection.hasChannel(payload)) PacketDistributor.sendToPlayer(player, payload);
	}
}
