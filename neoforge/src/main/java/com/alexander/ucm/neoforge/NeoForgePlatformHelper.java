package com.alexander.ucm.neoforge;

import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.neoforged.neoforge.registries.RegistryBuilder;
import com.alexander.ucm.effect.HeldEffects;
import com.alexander.ucm.move.Combo;
import com.alexander.ucm.move.LockOn;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.state.States;
import com.alexander.ucm.effect.PlayedEffect;
import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.AnimationRows;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.MobAttack;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.ThrownWeapon;
import com.alexander.ucm.neoforge.api.EffectEvent;
import com.alexander.ucm.neoforge.api.StateEvent;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.CustomParticle;
import com.alexander.ucm.store.Behaviors;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.EventHooks;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class NeoForgePlatformHelper implements PlatformHelper {
	@Override
	public String getPlatformName() {
		return "NeoForge";
	}

	@Override
	public boolean isModLoaded(String modId) {
		return ModList.get().isLoaded(modId);
	}

	@Override
	public String modName(String modId) {
		return ModList.get().getModContainerById(modId).map(mod -> mod.getModInfo().getDisplayName().strip()).orElse(modId);
	}

	@Override
	public boolean isDevelopmentEnvironment() {
		//? if <26.1
		return !FMLEnvironment.production;
		//? if >=26.1
		//return !FMLEnvironment.isProduction();
	}

	@Override
	public boolean isClient() {
		//? if <26.1
		return FMLEnvironment.dist.isClient();
		//? if >=26.1
		//return FMLEnvironment.getDist().isClient();
	}

	@Override
	public boolean isServer() {
		//? if <26.1
		return FMLEnvironment.dist.isDedicatedServer();
		//? if >=26.1
		//return FMLEnvironment.getDist().isDedicatedServer();
	}

	@Override
	public String getModVersion() {
		return ModList.get().getModFileById(Constants.MOD_ID).versionString();
	}

	@Override
	public <T> DataResult<Optional<T>> decodeData(Codec<T> codec, JsonElement json) {
		ConditionalOps<JsonElement> ops = new ConditionalOps<>(RegistryOps.create(JsonOps.INSTANCE, RegistryAccess.EMPTY), ICondition.IContext.TAGS_INVALID);
		try {
			return ConditionalOps.createConditionalCodec(codec).parse(ops, json);
		} catch (RuntimeException e) {
			// tag conditions throw here, the game counts such a file as broken
			return DataResult.error(e::toString);
		}
	}

	@Override
	public Path getConfigDir() {
		return FMLPaths.CONFIGDIR.get();
	}

	@Override
	public <T> Registry<T> createRegistry(ResourceKey<Registry<T>> key) {
		return new RegistryBuilder<>(key).create();
	}

	@Override
	public MinecraftServer getCurrentServer() {
		return ServerLifecycleHooks.getCurrentServer();
	}

	@Override
	public DataStore dataStore(Object holder) {
		if (holder instanceof MinecraftServer server) return server.overworld().getData(UCMAttachments.WORLD);
		return ((IAttachmentHolder) holder).getData(UCMAttachments.DATA);
	}

	@Override
	public DataStore existingDataStore(Object holder) {
		if (holder instanceof MinecraftServer server) return server.overworld().getExistingDataOrNull(UCMAttachments.WORLD);
		return ((IAttachmentHolder) holder).getExistingDataOrNull(UCMAttachments.DATA);
	}

	@Override
	public void syncData(Object holder, DataStore store, DataKey.Sync sync) {
		if (sync == DataKey.Sync.SELF && !(holder instanceof ServerPlayer)) return;
		if (holder instanceof MinecraftServer server) {
			PacketDistributor.sendToAllPlayers(WorldDataPayload.of(store, server.registryAccess()));
			return;
		}
		if (!(holder instanceof Entity attachments)) return;
		AttachmentType<DataStore> type = sync == DataKey.Sync.ALL ? UCMAttachments.SYNCED : UCMAttachments.SELF;
		if (attachments.getExistingDataOrNull(type) == store) {
			attachments.syncData(type);
			return;
		}
		store.writeFull();
		attachments.setData(type, store);
	}

	@Override
	public int stepBudget() {
		return UCMConfig.STEP_BUDGET.getAsInt();
	}

	@Override
	public int hitRewind() {
		return UCMConfig.HIT_REWIND.getAsInt();
	}

	@Override
	public int comboTicks() {
		return (int) Math.round(UCMConfig.COMBO_TIME.get() * 20);
	}

	@Override
	public Combo combo(LivingEntity entity) {
		Combo combo = entity.getExistingDataOrNull(UCMAttachments.COMBO);
		return combo == null ? Combo.NONE : combo;
	}

	@Override
	public void combo(LivingEntity entity, Combo combo) {
		entity.setData(UCMAttachments.COMBO, combo);
	}

	@Override
	public double lockOnRange() {
		return UCMConfig.LOCK_ON_RANGE.get();
	}

	@Override
	public LockOn lockOn(Player player) {
		LockOn lock = player.getExistingDataOrNull(UCMAttachments.LOCK_ON);
		return lock == null ? LockOn.NONE : lock;
	}

	@Override
	public void lockOn(Player player, LockOn lock) {
		player.setData(UCMAttachments.LOCK_ON, lock);
	}

	@Override
	public Moves moves(LivingEntity holder) {
		return holder.level().isClientSide ? ClientMoves.moves(holder) : Scripts.current().moves();
	}

	@Override
	public ItemAttributeModifiers defaultModifiers(ItemStack stack) {
		return stack.getItem().getDefaultAttributeModifiers(stack);
	}

	@Override
	public Behaviors behaviors(Entity entity) {
		return entity.getExistingDataOrNull(UCMAttachments.BEHAVIORS);
	}

	@Override
	public void setBehaviors(Entity entity, Behaviors behaviors) {
		entity.setData(UCMAttachments.BEHAVIORS, behaviors);
	}

	@Override
	public void openEditor(ServerPlayer player, List<EditorFiles.File> files) {
		EditorPacksPayload.send(player);
		PacketDistributor.sendToPlayer(player, new EditorOpenPayload(files));
	}

	@Override
	public void openAnimationEditor(ServerPlayer player) {
		EditorPacksPayload.send(player);
		boolean allowed = EditorFiles.allowed(player);
		PacketDistributor.sendToPlayer(player, new AnimationEditorPayload(allowed ? MobAttack.of(Scripts.current()) : List.of(),
			allowed ? EditorFiles.list(player.server) : List.of()));
	}

	@Override
	public void sendFiles(Collection<ServerPlayer> players) {
		Scripts scripts = Scripts.current();
		Map<ResourceLocation, String> files = new HashMap<>();
		scripts.animationFiles().forEach((file, json) -> files.put(file, AnimationRows.forClients(json).toString()));
		Map<ResourceLocation, Boolean> queries = new HashMap<>();
		scripts.queries().forEach((id, query) -> queries.put(id, query.flag()));
		AnimationFilesPayload payload = new AnimationFilesPayload(files, queries);
		MoveFilesPayload moves = new MoveFilesPayload(strings(scripts.moves().files()));
		AttackFilesPayload attacks = new AttackFilesPayload(strings(scripts.attacks().files()));
		Map<ResourceLocation, String> particleFiles = new HashMap<>();
		scripts.particles().values().forEach(particle -> particleFiles.put(particle.file(), particle.json().toString()));
		ParticleFilesPayload particles = new ParticleFilesPayload(particleFiles);
		Map<ResourceLocation, String> effectFiles = new HashMap<>();
		scripts.effects().values().forEach(effect -> effectFiles.put(effect.file(), effect.json().toString()));
		Map<ResourceLocation, List<ResourceLocation>> stateEffects = new HashMap<>();
		scripts.states().forEach((id, state) -> stateEffects.put(id, state.effects()));
		EffectFilesPayload effects = new EffectFilesPayload(effectFiles, stateEffects);
		PackKeysPayload keys = new PackKeysPayload(List.copyOf(scripts.packKeys().values()));
		players.forEach(player -> {
			UCMNeoForge.sendIfListening(player, keys);
			UCMNeoForge.sendIfListening(player, payload);
			UCMNeoForge.sendIfListening(player, moves);
			UCMNeoForge.sendIfListening(player, attacks);
			UCMNeoForge.sendIfListening(player, particles);
			// after the particles, effects are checked against them
			UCMNeoForge.sendIfListening(player, effects);
		});
		// clients never got a held effect whose file had an error until now
		for (ServerLevel level : ServerLifecycleHooks.getCurrentServer().getAllLevels()) {
			for (Entity entity : level.getAllEntities()) {
				if (!heldEffects(entity).running().isEmpty()) entity.syncData(UCMAttachments.EFFECTS);
				if (!states(entity).on().isEmpty()) entity.syncData(UCMAttachments.STATES);
			}
		}
	}

	private static Map<ResourceLocation, String> strings(Map<ResourceLocation, JsonElement> files) {
		Map<ResourceLocation, String> strings = new HashMap<>();
		files.forEach((file, json) -> strings.put(file, json.toString()));
		return strings;
	}

	@Override
	public void sendQueries(LivingEntity entity, Map<ResourceLocation, Float> values) {
		PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new QueryValuesPayload(entity.getId(), values));
	}

	@Override
	public void playAnimation(LivingEntity entity, Playing playing) {
		PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, AnimationPlayPayload.of(entity, playing));
	}

	@Override
	public void stopAnimation(LivingEntity entity, @Nullable ResourceLocation id, int fade) {
		PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new AnimationStopPayload(entity.getId(), Optional.ofNullable(id), fade));
	}

	@Override
	public void playAnimationToOthers(LivingEntity entity, Playing playing) {
		PacketDistributor.sendToPlayersTrackingEntity(entity, AnimationPlayPayload.of(entity, playing));
	}

	@Override
	public void stopAnimationToOthers(LivingEntity entity, ResourceLocation id, int fade) {
		PacketDistributor.sendToPlayersTrackingEntity(entity, new AnimationStopPayload(entity.getId(), Optional.of(id), fade));
	}

	@Override
	public void jumpAnimation(LivingEntity entity, Playing playing, double seconds, int asked) {
		PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new AnimationJumpPayload(entity.getId(), playing.animation().id(), playing.number(), seconds, asked, false));
	}

	@Override
	public void refuseSkip(ServerPlayer player, Playing playing, double seconds, int asked) {
		UCMNeoForge.sendIfListening(player, new AnimationJumpPayload(player.getId(), playing.animation().id(), playing.number(), seconds, asked, true));
	}

	@Override
	public void jumpAnimationToOthers(LivingEntity entity, Playing playing, double seconds) {
		PacketDistributor.sendToPlayersTrackingEntity(entity, new AnimationJumpPayload(entity.getId(), playing.animation().id(), playing.number(), seconds, 0, false));
	}

	@Override
	public void cancelAttack(ServerPlayer player, int sequence, int left) {
		UCMNeoForge.sendIfListening(player, new AttackCancelPayload(sequence, left));
	}

	@Override
	public void attackLanded(ServerPlayer player, int sequence, double seconds) {
		UCMNeoForge.sendIfListening(player, new AttackLandedPayload(sequence, seconds));
	}

	@Override
	public void attackValues(ServerPlayer player, Playing playing) {
		UCMNeoForge.sendIfListening(player, new AttackValuesPayload(playing.animation().id(), playing.number(), playing.results(), playing.values()));
	}

	@Override
	public void carry(ServerPlayer player, int sequence, int target) {
		UCMNeoForge.sendIfListening(player, new MoveCarryPayload(sequence, target));
	}

	@Override
	public void hitFeedback(ServerPlayer player, int freeze, float shake) {
		UCMNeoForge.sendIfListening(player, new HitFeedbackPayload(freeze, shake));
	}

	@Override
	public void customParticle(ServerPlayer player, CustomParticle particle) {
		UCMNeoForge.sendIfListening(player, new CustomParticlePayload(particle));
	}

	@Override
	public void playEffect(ServerPlayer player, PlayedEffect effect) {
		UCMNeoForge.sendIfListening(player, new EffectPayload(effect));
	}

	@Override
	public HeldEffects heldEffects(Entity entity) {
		HeldEffects effects = entity.getExistingDataOrNull(UCMAttachments.EFFECTS);
		return effects == null ? HeldEffects.NONE : effects;
	}

	@Override
	public void setHeldEffects(Entity entity, HeldEffects effects) {
		entity.setData(UCMAttachments.EFFECTS, effects);
	}

	@Override
	public boolean canPlayEffect(ServerLevel level, PlayedEffect effect) {
		return !NeoForge.EVENT_BUS.post(new EffectEvent.Play(level, effect.effect(), level.getEntity(effect.entity()), effect.at(), effect.values(),
			level.getEntity(effect.source()))).isCanceled();
	}

	@Override
	public boolean canStartEffect(Entity entity, ResourceLocation effect, Map<String, Float> values) {
		return !NeoForge.EVENT_BUS.post(new EffectEvent.Start(effect, entity, values)).isCanceled();
	}

	@Override
	public void effectStopped(Entity entity, ResourceLocation effect) {
		NeoForge.EVENT_BUS.post(new EffectEvent.Stop(effect, entity));
	}

	@Override
	public boolean canStartState(LivingEntity entity, ResourceLocation state, int ticks) {
		return !NeoForge.EVENT_BUS.post(new StateEvent.Start(entity, state, ticks)).isCanceled();
	}

	@Override
	public void stateEnded(LivingEntity entity, ResourceLocation state, boolean expired) {
		NeoForge.EVENT_BUS.post(new StateEvent.End(entity, state, expired));
	}

	@Override
	public States states(Entity entity) {
		States states = entity.getExistingDataOrNull(UCMAttachments.STATES);
		return states == null ? States.NONE : states;
	}

	@Override
	public void setStates(Entity entity, States states) {
		entity.setData(UCMAttachments.STATES, states);
	}

	@Override
	public void playAttack(ServerPlayer player, ResourceLocation attack, int sequence) {
		UCMNeoForge.sendIfListening(player, new AttackPlayPayload(attack, sequence));
	}

	@Override
	public void stun(ServerPlayer player, int ticks) {
		UCMNeoForge.sendIfListening(player, new StunPayload(ticks));
	}

	@Override
	public void scriptFailed(ServerPlayer player, LoadError failure) {
		UCMNeoForge.sendIfListening(player, new EditorFailurePayload(failure));
	}

	@Override
	public void playNativeState(Entity entity, String name) {
		PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new NativeStatePayload(entity.getId(), name, 0));
	}

	@Override
	public boolean canAttack(Player player, Entity target) {
		return CommonHooks.onPlayerAttackTarget(player, target);
	}

	@Override
	public boolean canStart(Player player, Attack attack) {
		return !NeoForge.EVENT_BUS.post(new AttackStartEvent(player, attack)).isCanceled();
	}

	@Override
	public boolean canBreak(Level level, BlockPos pos, BlockState state, Player player) {
		return !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled();
	}

	@Override
	public boolean canHarvest(Level level, BlockPos pos, BlockState state, Player player) {
		return state.canHarvestBlock(level, pos, player);
	}

	@Override
	public void itemBroke(Player player, ItemStack stack, InteractionHand hand) {
		EventHooks.onPlayerDestroyItem(player, stack, hand);
	}

	@Override
	public EntityType<ThrownWeapon> thrownWeapon() {
		return UCMEntities.THROWN_WEAPON;
	}

	@Override
	public boolean multipart(Entity entity) {
		return entity.isMultipartEntity();
	}

	@Override
	public void finalizeSpawn(Mob mob, ServerLevel level) {
		EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.COMMAND, null);
	}
}
