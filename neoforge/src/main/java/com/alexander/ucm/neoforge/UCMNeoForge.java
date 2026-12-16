package com.alexander.ucm.neoforge;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import com.alexander.ucm.Constants;
import com.alexander.ucm.UCM;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.node.Nodes;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(Constants.MOD_ID)
public class UCMNeoForge {
	public UCMNeoForge(IEventBus modEventBus, ModContainer container) {
		UCM.init();
		container.registerConfig(ModConfig.Type.SERVER, UCMConfig.SPEC);
		modEventBus.addListener(NewRegistryEvent.class, event -> {
			event.register(ScriptRegistries.NODE_TYPES);
			event.register(ScriptRegistries.PROPERTIES);
			event.register(Triggers.REGISTRY);
		});
		modEventBus.addListener(RegisterEvent.class, event -> {
			event.register(ScriptRegistries.NODE_TYPE_KEY, registry -> Nodes.register(registry::register));
			event.register(ScriptRegistries.PROPERTY_KEY, registry -> Nodes.properties(registry::register));
			event.register(Triggers.KEY, registry -> Triggers.register(registry::register));
		});
		NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, event -> event.addListener(new ScriptReloadListener()));
		NeoForge.EVENT_BUS.addListener(TagsUpdatedEvent.class, event -> {
			if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) ScriptReloadListener.installPending();
		});
		NeoForge.EVENT_BUS.addListener(EntityTickEvent.Pre.class, event -> {
			if (event.getEntity() instanceof LivingEntity living && !living.level().isClientSide) Triggers.ENTITY_TICK.fire(living, UCMConfig.STEP_BUDGET.getAsInt());
		});
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EntityJoinLevelEvent.class, event -> {
			if (!event.getLevel().isClientSide && !event.loadedFromDisk()) Triggers.ENTITY_JOIN.fire(event.getEntity(), UCMConfig.STEP_BUDGET.getAsInt());
		});
	}
}
