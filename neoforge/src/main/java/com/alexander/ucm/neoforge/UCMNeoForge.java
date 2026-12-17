package com.alexander.ucm.neoforge;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import com.alexander.ucm.Constants;
import com.alexander.ucm.UCM;
import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.command.UCMCommand;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.node.Nodes;
import com.alexander.ucm.store.Behavior;
import com.alexander.ucm.store.Behaviors;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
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
			event.register(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, registry -> {
				registry.register(Constants.id("data"), UCMAttachments.DATA);
				registry.register(Constants.id("synced_data"), UCMAttachments.SYNCED);
				registry.register(Constants.id("self_data"), UCMAttachments.SELF);
				registry.register(Constants.id("behaviors"), UCMAttachments.BEHAVIORS);
			});
		});
		modEventBus.addListener(RegisterPayloadHandlersEvent.class, event -> event.registrar("2")
			.playToClient(WorldDataPayload.TYPE, WorldDataPayload.CODEC, WorldDataPayload::handle)
			.playToClient(EditorOpenPayload.TYPE, EditorOpenPayload.CODEC, EditorOpenPayload::handle)
			.playToClient(EditorSourcePayload.TYPE, EditorSourcePayload.CODEC, EditorSourcePayload::handle)
			.playToClient(EditorResultPayload.TYPE, EditorResultPayload.CODEC, EditorResultPayload::handle)
			.playToServer(EditorLoadPayload.TYPE, EditorLoadPayload.CODEC, EditorLoadPayload::handle)
			.playToServer(EditorSavePayload.TYPE, EditorSavePayload.CODEC, EditorSavePayload::handle)
			.playToServer(EditorDeletePayload.TYPE, EditorDeletePayload.CODEC, EditorDeletePayload::handle));
		NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, event -> event.addListener(new ScriptReloadListener(event.getRegistryAccess())));
		NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> UCMCommand.register(event.getDispatcher()));
		NeoForge.EVENT_BUS.addListener(TagsUpdatedEvent.class, event -> {
			if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) ScriptReloadListener.installPending();
		});
		NeoForge.EVENT_BUS.addListener(EntityTickEvent.Pre.class, event -> {
			Entity entity = event.getEntity();
			if (entity.level().isClientSide) return;
			if (!(entity instanceof LivingEntity living)) {
				DataStore store = entity.getExistingDataOrNull(UCMAttachments.DATA);
				if (store != null) store.tick();
				return;
			}
			DataStore store = living.getData(UCMAttachments.DATA);
			store.tick();
			int budget = UCMConfig.STEP_BUDGET.getAsInt();
			if (store.markSpawned()) Triggers.ENTITY_SPAWN.fire(living, budget);
			Triggers.ENTITY_TICK.fire(living, budget);
		});
		NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> DataStore.resyncDropped());
		NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> {
			DataStore.forgetResync();
			EditorFiles.reset();
		});
		NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, event -> {
			if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
			DataStore store = level.getExistingDataOrNull(UCMAttachments.DATA);
			if (store != null) store.tick();
		});
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EntityJoinLevelEvent.class, event -> {
			if (event.getLevel().isClientSide) return;
			Entity entity = event.getEntity();
			if (entity.hasData(UCMAttachments.BEHAVIORS)) entity.refreshDimensions();
			DataStore store = entity.getExistingDataOrNull(UCMAttachments.DATA);
			if (store != null) UCMAttachments.attachSynced(entity, store);
			// goals aren't saved, loaded mobs need them too
			if (entity instanceof Mob mob) {
				ScriptReloadListener.detach(mob);
				ScriptReloadListener.attach(mob, Scripts.current());
			}
			if (!event.loadedFromDisk()) Triggers.ENTITY_JOIN.fire(entity, UCMConfig.STEP_BUDGET.getAsInt());
		});
		NeoForge.EVENT_BUS.addListener(EntityEvent.Size.class, event -> {
			Entity entity = event.getEntity();
			Behaviors behaviors = entity.getExistingDataOrNull(UCMAttachments.BEHAVIORS);
			if (behaviors != null) event.setNewSize(behaviors.resize(event.getNewSize(), entity));
		});
		NeoForge.EVENT_BUS.addListener(LivingExperienceDropEvent.class, event ->
			event.setDroppedExperience(Math.max(0, (int) Behavior.EXPERIENCE_REWARD.apply(event.getEntity(), event.getDroppedExperience()))));
		NeoForge.EVENT_BUS.addListener(PlayerEvent.Clone.class, event -> {
			DataStore store = event.getOriginal().getExistingDataOrNull(UCMAttachments.DATA);
			if (event.isWasDeath() && store != null) event.getEntity().setData(UCMAttachments.DATA, store.keptOnDeath(event.getEntity()));
		});
		NeoForge.EVENT_BUS.addListener(LivingConversionEvent.Post.class, event -> {
			LivingEntity outcome = event.getOutcome();
			DataStore store = event.getEntity().getExistingDataOrNull(UCMAttachments.DATA);
			if (store != null) {
				DataStore copy = store.copy(outcome);
				outcome.setData(UCMAttachments.DATA, copy);
				UCMAttachments.attachSynced(outcome, copy);
			}
			outcome.getData(UCMAttachments.DATA).markSpawned();
			if (outcome instanceof Mob mob) AiEdit.reapply(mob);
		});
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> resend((ServerPlayer) event.getEntity()));
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, event -> resend((ServerPlayer) event.getEntity()));
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, event -> resend((ServerPlayer) event.getEntity()));
	}

	private static void resend(ServerPlayer player) {
		UCMAttachments.resendSelf(player);
		DataStore world = player.server.overworld().getExistingDataOrNull(UCMAttachments.DATA);
		if (world != null && world.syncs(DataKey.Sync.ALL)) PacketDistributor.sendToPlayer(player, WorldDataPayload.of(world, player.registryAccess()));
	}
}
