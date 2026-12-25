package com.alexander.ucm.neoforge;

import com.alexander.ucm.anim.NativeMoves;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import com.alexander.ucm.Constants;
import com.alexander.ucm.UCM;
import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.AiMob;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.command.UCMCommand;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.input.HeldKeys;
import com.alexander.ucm.mixin.LivingEntityAccessor;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Rewindable;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Frame;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.node.Nodes;
import com.alexander.ucm.store.Behavior;
import com.alexander.ucm.store.Behaviors;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.SweepAttackEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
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
			event.register(Registries.ENTITY_TYPE, registry -> registry.register(Constants.id("thrown_weapon"), UCMEntities.THROWN_WEAPON));
			event.register(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, registry -> {
				registry.register(Constants.id("data"), UCMAttachments.DATA);
				registry.register(Constants.id("synced_data"), UCMAttachments.SYNCED);
				registry.register(Constants.id("self_data"), UCMAttachments.SELF);
				registry.register(Constants.id("behaviors"), UCMAttachments.BEHAVIORS);
			});
		});
		modEventBus.addListener(RegisterPayloadHandlersEvent.class, event -> event.registrar("34")
			.playToClient(WorldDataPayload.TYPE, WorldDataPayload.CODEC, WorldDataPayload::handle)
			.playToClient(EditorPacksPayload.TYPE, EditorPacksPayload.CODEC, EditorPacksPayload::handle)
			.playToClient(EditorPackMadePayload.TYPE, EditorPackMadePayload.CODEC, EditorPackMadePayload::handle)
			.playToClient(EditorPackChangedPayload.TYPE, EditorPackChangedPayload.CODEC, EditorPackChangedPayload::handle)
			.playToClient(EditorPackIconPayload.TYPE, EditorPackIconPayload.CODEC, EditorPackIconPayload::handle)
			.playToClient(EditorPackDeletedPayload.TYPE, EditorPackDeletedPayload.CODEC, EditorPackDeletedPayload::handle)
			.playToClient(EditorExportedPayload.TYPE, EditorExportedPayload.CODEC, EditorExportedPayload::handle)
			.playToClient(EditorImportedPayload.TYPE, EditorImportedPayload.CODEC, EditorImportedPayload::handle)
			.playToClient(EditorOpenPayload.TYPE, EditorOpenPayload.CODEC, EditorOpenPayload::handle)
			.playToClient(AnimationEditorPayload.TYPE, AnimationEditorPayload.CODEC, AnimationEditorPayload::handle)
			.playToClient(EditorSourcePayload.TYPE, EditorSourcePayload.CODEC, EditorSourcePayload::handle)
			.playToClient(EditorSectionPayload.TYPE, EditorSectionPayload.CODEC, EditorSectionPayload::handle)
			.playToClient(EditorAiNamesPayload.TYPE, EditorAiNamesPayload.CODEC, EditorAiNamesPayload::handle)
			.playToClient(EditorErrorsPayload.TYPE, EditorErrorsPayload.CODEC, EditorErrorsPayload::handle)
			.playToClient(EditorResultPayload.TYPE, EditorResultPayload.CODEC, EditorResultPayload::handle)
			.playToClient(AnimationFilesPayload.TYPE, AnimationFilesPayload.CODEC, AnimationFilesPayload::handle)
			.playToClient(MoveFilesPayload.TYPE, MoveFilesPayload.CODEC, MoveFilesPayload::handle)
			.playToClient(AttackFilesPayload.TYPE, AttackFilesPayload.CODEC, AttackFilesPayload::handle)
			.playToClient(AnimationPlayPayload.TYPE, AnimationPlayPayload.CODEC, AnimationPlayPayload::handle)
			.playToClient(AnimationStopPayload.TYPE, AnimationStopPayload.CODEC, AnimationStopPayload::handle)
			.playToClient(AnimationJumpPayload.TYPE, AnimationJumpPayload.CODEC, AnimationJumpPayload::handle)
			.playToClient(NativeStatePayload.TYPE, NativeStatePayload.CODEC, NativeStatePayload::handle)
			.playToClient(TargetPayload.TYPE, TargetPayload.CODEC, TargetPayload::handle)
			.playToClient(AttackCancelPayload.TYPE, AttackCancelPayload.CODEC, AttackCancelPayload::handle)
			.playToClient(AttackValuesPayload.TYPE, AttackValuesPayload.CODEC, AttackValuesPayload::handle)
			.playToClient(AttackLandedPayload.TYPE, AttackLandedPayload.CODEC, AttackLandedPayload::handle)
			.playToClient(MoveCarryPayload.TYPE, MoveCarryPayload.CODEC, MoveCarryPayload::handle)
			.playToClient(HitFeedbackPayload.TYPE, HitFeedbackPayload.CODEC, HitFeedbackPayload::handle)
			.playToClient(CustomParticlePayload.TYPE, CustomParticlePayload.CODEC, CustomParticlePayload::handle)
			.playToClient(AttackPlayPayload.TYPE, AttackPlayPayload.CODEC, AttackPlayPayload::handle)
			.playToClient(StunPayload.TYPE, StunPayload.CODEC, StunPayload::handle)
			.playToClient(PackKeysPayload.TYPE, PackKeysPayload.CODEC, PackKeysPayload::handle)
			.playToServer(PackKeyPayload.TYPE, PackKeyPayload.CODEC, PackKeyPayload::handle)
			.playToServer(AttackStartPayload.TYPE, AttackStartPayload.CODEC, AttackStartPayload::handle)
			.playToServer(MoveRecallPayload.TYPE, MoveRecallPayload.CODEC, MoveRecallPayload::handle)
			.playToServer(AnimationHitPayload.TYPE, AnimationHitPayload.CODEC, AnimationHitPayload::handle)
			.playToServer(AnimationStopRowPayload.TYPE, AnimationStopRowPayload.CODEC, AnimationStopRowPayload::handle)
			.playToServer(AnimationSkipRowPayload.TYPE, AnimationSkipRowPayload.CODEC, AnimationSkipRowPayload::handle)
			.playToServer(EditorLoadPayload.TYPE, EditorLoadPayload.CODEC, EditorLoadPayload::handle)
			.playToServer(EditorRowsPayload.TYPE, EditorRowsPayload.CODEC, EditorRowsPayload::handle)
			.playToServer(EditorCheckPayload.TYPE, EditorCheckPayload.CODEC, EditorCheckPayload::handle)
			.playToServer(EditorRowCheckPayload.TYPE, EditorRowCheckPayload.CODEC, EditorRowCheckPayload::handle)
			.playToServer(EditorAskAiNamesPayload.TYPE, EditorAskAiNamesPayload.CODEC, EditorAskAiNamesPayload::handle)
			.playToServer(EditorSavePayload.TYPE, EditorSavePayload.CODEC, EditorSavePayload::handle)
			.playToServer(EditorAddPayload.TYPE, EditorAddPayload.CODEC, EditorAddPayload::handle)
			.playToServer(EditorBatchPayload.TYPE, EditorBatchPayload.CODEC, EditorBatchPayload::handle)
			.playToServer(EditorMakePackPayload.TYPE, EditorMakePackPayload.CODEC, EditorMakePackPayload::handle)
			.playToServer(EditorPiecePayload.TYPE, EditorPiecePayload.CODEC, EditorPiecePayload::handle)
			.playToServer(EditorUploadPayload.TYPE, EditorUploadPayload.CODEC, EditorUploadPayload::handle)
			.playToServer(EditorCopyPayload.TYPE, EditorCopyPayload.CODEC, EditorCopyPayload::handle)
			.playToServer(EditorChangePackPayload.TYPE, EditorChangePackPayload.CODEC, EditorChangePackPayload::handle)
			.playToServer(EditorAskIconPayload.TYPE, EditorAskIconPayload.CODEC, EditorAskIconPayload::handle)
			.playToServer(EditorDeletePackPayload.TYPE, EditorDeletePackPayload.CODEC, EditorDeletePackPayload::handle)
			.playToServer(EditorExportPayload.TYPE, EditorExportPayload.CODEC, EditorExportPayload::handle)
			.playToServer(EditorImportPayload.TYPE, EditorImportPayload.CODEC, EditorImportPayload::handle)
			.playBidirectional(EditorNextPayload.TYPE, EditorNextPayload.CODEC, EditorNextPayload::handle)
			.playToServer(EditorDeletePayload.TYPE, EditorDeletePayload.CODEC, EditorDeletePayload::handle)
			.playToServer(EditorRenamePayload.TYPE, EditorRenamePayload.CODEC, EditorRenamePayload::handle));
		NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, event -> event.addListener(new ScriptReloadListener(event.getRegistryAccess())));
		NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> UCMCommand.register(event.getDispatcher(), event.getBuildContext()));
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
			// world access isn't safe during chunk load joins, spawn fires on the first tick
			if (store.markSpawned()) Triggers.ENTITY_SPAWN.fire(living, budget);
			Triggers.ENTITY_TICK.fire(living, budget);
			if (living instanceof Mob mob) {
				boolean has = mob.getTarget() != null;
				AiMob ai = (AiMob) mob;
				if (has != ai.ucm$hasTarget()) {
					ai.ucm$setHasTarget(has);
					PacketDistributor.sendToPlayersTrackingEntity(mob, new TargetPayload(mob.getId(), has));
				}
			}
		});
		NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, event -> {
			if (event.getEntity().level().isClientSide) return;
			PlayerAttacks.tick(event.getEntity());
		});
		noOffHand(PlayerInteractEvent.RightClickItem.class);
		noOffHand(PlayerInteractEvent.RightClickBlock.class);
		noOffHand(PlayerInteractEvent.EntityInteract.class);
		noOffHand(PlayerInteractEvent.EntityInteractSpecific.class);
		NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Pre.class, event -> {
			Player player = event.getEntity();
			if (player.level().isClientSide || !Scripts.current().moves().twoHanded(player)) return;
			if (player.isUsingItem() && player.getUsedItemHand() == InteractionHand.OFF_HAND) player.stopUsingItem();
			if (player.fishing != null && !player.getMainHandItem().canPerformAction(ItemAbilities.FISHING_ROD_CAST)) player.fishing.discard();
		});
		NeoForge.EVENT_BUS.addListener(AttackEntityEvent.class, event -> {
			Player player = event.getEntity();
			if (player.level().isClientSide || player instanceof FakePlayer || Hits.attacking()) return;
			Entity target = event.getTarget() instanceof PartEntity<?> part ? part.getParent() : event.getTarget();
			boolean ours = Scripts.current().attacks().fits(player, Move.Trigger.CLICK);
			if (Hits.stunned(player) || Hits.fighter(target) && ours) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener(SweepAttackEvent.class, event -> {
			if (!event.getEntity().level().isClientSide && Hits.attacking()) event.setSweeping(false);
		});
		// LOW so an attack's crit setting wins over mods that only follow vanilla's rules
		NeoForge.EVENT_BUS.addListener(EventPriority.LOW, CriticalHitEvent.class, event -> {
			Boolean crit = Hits.crit();
			if (event.getEntity().level().isClientSide || crit == null || crit == event.isCriticalHit()) return;
			event.setCriticalHit(crit);
			if (crit) event.setDamageMultiplier(1.5F);
		});
		NeoForge.EVENT_BUS.addListener(LivingFallEvent.class, event -> {
			if (event.getEntity() instanceof Player player && !player.level().isClientSide && PlayerAttacks.softLanding(player)) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener(LivingKnockBackEvent.class, event -> {
			if (event.getEntity().level().isClientSide) return;
			event.setStrength(Hits.knockback(event.getEntity(), event.getStrength()));
			Vec3 flight = Hits.flight(event.getEntity());
			// point blank or straight up has no direction, vanilla then pushes away from the thrower
			if (flight == null || flight.horizontalDistanceSqr() < 1.0E-5) return;
			event.setRatioX(-flight.x);
			event.setRatioZ(-flight.z);
		});
		NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> {
			DataStore.resyncDropped();
			Animator.tick();
		});
		NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> {
			DataStore.forgetResync();
			EditorFiles.reset();
			Animator.clear();
			NativeMoves.clear();
		});
		NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, event -> {
			if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
			DataStore store = level.getExistingDataOrNull(UCMAttachments.DATA);
			if (store != null) store.tick();
		});
		// LOWEST so joins another mod cancels never reach scripts
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EntityJoinLevelEvent.class, event -> {
			if (event.getLevel().isClientSide) return;
			Entity entity = event.getEntity();
			// the constructor's size event fires before saved size overrides are loaded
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
		NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, event -> {
			if (event.getEntity().level().isClientSide || wontLand(event.getEntity(), event.getSource(), event.getAmount())) return;
			int budget = UCMConfig.STEP_BUDGET.getAsInt();
			if (event.getSource().getEntity() instanceof LivingEntity attacker && attackCancelled(event, attacker, budget)) return;
			hurt(event, budget);
		});
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingDeathEvent.class, event -> {
			LivingEntity dying = event.getEntity();
			if (dying.level().isClientSide) return;
			Animator.died(dying);
			Frame frame = Triggers.ENTITY_DEATH.frame(dying);
			if (frame == null) return;
			frame.obj(Triggers.DEATH_KILLER.slot(), event.getSource().getEntity());
			frame.obj(Triggers.DEATH_SOURCE.slot(), event.getSource().typeHolder().getRegisteredName());
			Triggers.ENTITY_DEATH.fire(dying, frame, UCMConfig.STEP_BUDGET.getAsInt());
		});
		NeoForge.EVENT_BUS.addListener(LivingChangeTargetEvent.class, event -> {
			if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide) return;
			Frame frame = Triggers.TARGET_CHANGE.frame(mob);
			if (frame == null) return;
			int slot = Triggers.NEW_TARGET.slot();
			frame.obj(slot, event.getNewAboutToBeSetTarget());
			frame.obj(Triggers.OLD_TARGET.slot(), mob.getTarget());
			if (Triggers.TARGET_CHANGE.fire(mob, frame, UCMConfig.STEP_BUDGET.getAsInt())) event.setCanceled(true);
			else event.setNewAboutToBeSetTarget((LivingEntity) frame.obj(slot));
		});
		NeoForge.EVENT_BUS.addListener(LivingExperienceDropEvent.class, event ->
			event.setDroppedExperience(Math.max(0, (int) Behavior.EXPERIENCE_REWARD.apply(event.getEntity(), event.getDroppedExperience()))));
		NeoForge.EVENT_BUS.addListener(PlayerEvent.Clone.class, event -> {
			DataStore store = event.getOriginal().getExistingDataOrNull(UCMAttachments.DATA);
			if (event.isWasDeath() && store != null) event.getEntity().setData(UCMAttachments.DATA, store.keptOnDeath(event.getEntity()));
			// returning from the End makes a new player but leaves like a dimension change
			PlayerAttacks.forget(event.getOriginal());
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
			// zombies redo their door goal and flag after joining, edit their AI again
			if (outcome instanceof Mob mob) AiEdit.reapply(mob);
		});
		// fires on join and after /reload, scripts are installed by then
		NeoForge.EVENT_BUS.addListener(OnDatapackSyncEvent.class, event -> PlatformHelper.getInstance().sendFiles(event.getRelevantPlayers().toList()));
		NeoForge.EVENT_BUS.addListener(PlayerEvent.StartTracking.class, event -> {
			Entity target = event.getTarget();
			for (Playing playing : Animator.active(target)) {
				sendIfListening((ServerPlayer) event.getEntity(), AnimationPlayPayload.of(target, playing));
			}
			NativeMoves.Replay replay = NativeMoves.replay(target);
			if (replay != null) sendIfListening((ServerPlayer) event.getEntity(), new NativeStatePayload(target.getId(), replay.name(), replay.age()));
			if (target instanceof AiMob mob && mob.ucm$hasTarget()) sendIfListening((ServerPlayer) event.getEntity(), new TargetPayload(target.getId(), true));
		});
		NeoForge.EVENT_BUS.addListener(EntityLeaveLevelEvent.class, event -> {
			if (event.getLevel().isClientSide) return;
			Animator.forget(event.getEntity());
			NativeMoves.forget(event.getEntity());
			if (event.getEntity() instanceof Rewindable rewindable) rewindable.ucm$forgetPast();
			if (event.getEntity() instanceof Player player && player.getRemovalReason() != Entity.RemovalReason.CHANGED_DIMENSION) {
				PlayerAttacks.forget(player);
			}
		});
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> resend((ServerPlayer) event.getEntity()));
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
			EditorExportPayload.forget(event.getEntity());
			EditorPiecePayload.forget(event.getEntity());
			HeldKeys.forget(event.getEntity());
		});
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, event -> resend((ServerPlayer) event.getEntity()));
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, event -> resend((ServerPlayer) event.getEntity()));
	}

	private static <T extends PlayerInteractEvent & ICancellableEvent> void noOffHand(Class<T> type) {
		NeoForge.EVENT_BUS.addListener(type, event -> {
			if (event.getHand() == InteractionHand.OFF_HAND && !event.getLevel().isClientSide && Scripts.current().moves().twoHanded(event.getEntity())) event.setCanceled(true);
		});
	}

	// vanilla drops these hits right after the event (i-frames or a full shield block)
	private static boolean wontLand(LivingEntity victim, DamageSource source, float amount) {
		if (amount > 0 && victim.isDamageSourceBlocked(source)) return true;
		return victim.invulnerableTime > 10 && amount <= ((LivingEntityAccessor) victim).ucm$getLastHurt() && !source.is(DamageTypeTags.BYPASSES_COOLDOWN);
	}

	private static boolean attackCancelled(LivingIncomingDamageEvent event, LivingEntity attacker, int budget) {
		Frame frame = Triggers.ENTITY_ATTACK.frame(attacker);
		if (frame == null) return false;
		DamageSource source = event.getSource();
		frame.obj(Triggers.ATTACK_TARGET.slot(), event.getEntity());
		frame.obj(Triggers.ATTACK_DIRECT.slot(), source.getDirectEntity());
		frame.obj(Triggers.ATTACK_SOURCE.slot(), source.typeHolder().getRegisteredName());
		frame.num(Triggers.ATTACK_AMOUNT.slot(), event.getAmount());
		if (Triggers.ENTITY_ATTACK.fire(attacker, frame, budget)) {
			event.setCanceled(true);
			return true;
		}
		setAmount(event, frame.num(Triggers.ATTACK_AMOUNT.slot()));
		return false;
	}

	private static void hurt(LivingIncomingDamageEvent event, int budget) {
		LivingEntity victim = event.getEntity();
		Frame frame = Triggers.ENTITY_HURT.frame(victim);
		if (frame == null) return;
		DamageSource source = event.getSource();
		frame.obj(Triggers.HURT_ATTACKER.slot(), source.getEntity());
		frame.obj(Triggers.HURT_DIRECT.slot(), source.getDirectEntity());
		frame.obj(Triggers.HURT_SOURCE.slot(), source.typeHolder().getRegisteredName());
		frame.num(Triggers.HURT_AMOUNT.slot(), event.getAmount());
		boolean canceled = Triggers.ENTITY_HURT.fire(victim, frame, budget);
		// a script must not keep a mob alive through /kill or the void
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
		if (canceled) event.setCanceled(true);
		else setAmount(event, frame.num(Triggers.HURT_AMOUNT.slot()));
	}

	private static void setAmount(LivingIncomingDamageEvent event, double amount) {
		event.setAmount((float) Math.max(0, amount));
	}

	// gametest mock players never negotiate channels
	static void sendIfListening(ServerPlayer player, CustomPacketPayload payload) {
		if (player.connection.hasChannel(payload)) PacketDistributor.sendToPlayer(player, payload);
	}

	private static void resend(ServerPlayer player) {
		UCMAttachments.resendSelf(player);
		DataStore world = player.server.overworld().getExistingDataOrNull(UCMAttachments.DATA);
		if (world != null && world.syncs(DataKey.Sync.ALL)) PacketDistributor.sendToPlayer(player, WorldDataPayload.of(world, player.registryAccess()));
	}
}
