package com.alexander.ucm.neoforge;

import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.AiMob;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.NativeMoves;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.anim.QuerySync;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.effect.HeldEffects;
import com.alexander.ucm.effect.PlayedEffect;
import com.alexander.ucm.input.HeldKeys;
import com.alexander.ucm.move.LockOn;
import com.alexander.ucm.move.Rewindable;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.node.Cracks;
import com.alexander.ucm.store.Behavior;
import com.alexander.ucm.store.Behaviors;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;

final class LifecycleEvents {
	static void register() {
		NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> {
			DataStore.tickChunks();
			DataStore.resyncDropped();
			Animator.tick();
			Cracks.tick(event.getServer());
			PlayedEffect.sendLate();
		});
		NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, LifecycleEvents::stopped);
		NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, LifecycleEvents::tickLevelData);
		NeoForge.EVENT_BUS.addListener(ChunkEvent.Load.class, event -> {
			DataStore store = event.getChunk().getExistingDataOrNull(UCMAttachments.DATA);
			if (store != null) store.chunkLoaded();
		});
		NeoForge.EVENT_BUS.addListener(ChunkEvent.Unload.class, event -> {
			DataStore store = event.getChunk().getExistingDataOrNull(UCMAttachments.DATA);
			if (store != null) store.chunkUnloaded();
		});
		NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, event -> {
			// client levels unload on the render thread
			if (event.getLevel() instanceof ServerLevel level) Cracks.forget(level);
		});
		NeoForge.EVENT_BUS.addListener(EntityEvent.Size.class, LifecycleEvents::resize);
		NeoForge.EVENT_BUS.addListener(LivingExperienceDropEvent.class, event ->
			event.setDroppedExperience(Math.max(0, (int) Behavior.EXPERIENCE_REWARD.apply(event.getEntity(), event.getDroppedExperience()))));
		// after NeoForge has copied the attachments
		NeoForge.EVENT_BUS.addListener(EventPriority.LOW, PlayerEvent.Clone.class, LifecycleEvents::cloned);
		NeoForge.EVENT_BUS.addListener(EventPriority.LOW, LivingConversionEvent.Post.class, LifecycleEvents::converted);
		// fires on join and after /reload, scripts are installed by then
		NeoForge.EVENT_BUS.addListener(OnDatapackSyncEvent.class, event -> PlatformHelper.getInstance().sendFiles(event.getRelevantPlayers().toList()));
		NeoForge.EVENT_BUS.addListener(PlayerEvent.StartTracking.class, LifecycleEvents::startTracking);
		NeoForge.EVENT_BUS.addListener(EntityLeaveLevelEvent.class, LifecycleEvents::leave);
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> resend((ServerPlayer) event.getEntity()));
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, LifecycleEvents::loggedOut);
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, event -> resend((ServerPlayer) event.getEntity()));
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, event -> {
			LockOn.letGo(event.getEntity());
			resend((ServerPlayer) event.getEntity());
		});
	}

	private static void stopped(ServerStoppedEvent event) {
		DataStore.forgetAll();
		EditorFiles.reset();
		Animator.clear();
		NativeMoves.clear();
		Cracks.forgetAll();
		PlayedEffect.clearLate();
		PlayerAttacks.clearCooldowns();
	}

	private static void tickLevelData(LevelTickEvent.Post event) {
		if (!(event.getLevel() instanceof ServerLevel level)) return;
		DataStore store = level.getExistingDataOrNull(UCMAttachments.DATA);
		if (store != null) store.tick();
		DataStore world = level.getExistingDataOrNull(UCMAttachments.WORLD);
		if (world != null) world.tick();
	}

	private static void resize(EntityEvent.Size event) {
		Entity entity = event.getEntity();
		Behaviors behaviors = entity.getExistingDataOrNull(UCMAttachments.BEHAVIORS);
		if (behaviors != null) event.setNewSize(behaviors.resize(event.getNewSize(), entity));
	}

	private static void cloned(PlayerEvent.Clone event) {
		DataStore store = event.getOriginal().getExistingDataOrNull(UCMAttachments.DATA);
		if (event.isWasDeath() && store != null) event.getEntity().setData(UCMAttachments.DATA, store.keptOnDeath(event.getEntity()));
		Player player = event.getEntity();
		// health was set before the states brought their max health
		if (!PlatformHelper.getInstance().states(player).on().isEmpty()) {
			player.setHealth(event.isWasDeath() ? player.getMaxHealth() : event.getOriginal().getHealth());
		}
		// returning from the End makes a new player but leaves like a dimension change
		PlayerAttacks.forget(event.getOriginal());
		if (event.isWasDeath()) PlayerAttacks.resetCooldowns(event.getOriginal());
	}

	private static void converted(LivingConversionEvent.Post event) {
		LivingEntity outcome = event.getOutcome();
		DataStore store = event.getEntity().getExistingDataOrNull(UCMAttachments.DATA);
		if (store != null) {
			DataStore copy = store.copy(outcome);
			outcome.setData(UCMAttachments.DATA, copy);
			UCMAttachments.attachSynced(outcome, copy);
		}
		outcome.getData(UCMAttachments.DATA).markSpawned();
		// every override belongs to entities or living ones, so they all fit the outcome
		Behaviors behaviors = event.getEntity().getExistingDataOrNull(UCMAttachments.BEHAVIORS);
		if (behaviors != null) {
			outcome.setData(UCMAttachments.BEHAVIORS, behaviors);
			outcome.refreshDimensions();
		}
		HeldEffects effects = event.getEntity().getExistingDataOrNull(UCMAttachments.EFFECTS);
		if (effects != null) PlatformHelper.getInstance().setHeldEffects(outcome, effects);
		// NeoForge copied them, the client doesn't know yet
		if (!PlatformHelper.getInstance().states(outcome).on().isEmpty()) outcome.syncData(UCMAttachments.STATES);
		// zombies redo their door goal and flag after joining, edit their AI again
		if (outcome instanceof Mob mob) AiEdit.reapply(mob);
	}

	private static void startTracking(PlayerEvent.StartTracking event) {
		Entity target = event.getTarget();
		ServerPlayer player = (ServerPlayer) event.getEntity();
		Map<ResourceLocation, Float> queries = QuerySync.sent(target);
		if (!queries.isEmpty()) UCMNeoForge.sendIfListening(player, new QueryValuesPayload(target.getId(), Map.copyOf(queries)));
		for (Playing playing : Animator.visible(target)) {
			UCMNeoForge.sendIfListening(player, AnimationPlayPayload.of(target, playing));
		}
		NativeMoves.Replay replay = NativeMoves.replay(target);
		if (replay != null) UCMNeoForge.sendIfListening(player, new NativeStatePayload(target.getId(), replay.name(), replay.age()));
		if (target instanceof AiMob mob && mob.ucm$hasTarget()) UCMNeoForge.sendIfListening(player, new TargetPayload(target.getId(), true));
	}

	private static void leave(EntityLeaveLevelEvent event) {
		if (event.getLevel().isClientSide) return;
		Animator.forget(event.getEntity());
		NativeMoves.forget(event.getEntity());
		if (event.getEntity() instanceof Rewindable rewindable) rewindable.ucm$forgetPast();
		if (event.getEntity() instanceof Player player && player.getRemovalReason() != Entity.RemovalReason.CHANGED_DIMENSION) {
			PlayerAttacks.forget(player);
		}
	}

	private static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
		EditorExportPayload.forget(event.getEntity());
		EditorPiecePayload.forget(event.getEntity());
		HeldKeys.forget(event.getEntity());
	}

	private static void resend(ServerPlayer player) {
		UCMAttachments.resendSelf(player);
		DataStore world = PlatformHelper.getInstance().existingDataStore(player.server);
		if (world != null && world.syncs(DataKey.Sync.ALL)) PacketDistributor.sendToPlayer(player, WorldDataPayload.of(world, player.registryAccess()));
	}

	private LifecycleEvents() {
	}
}
