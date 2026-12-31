package com.alexander.ucm.platform;

import com.alexander.ucm.effect.HeldEffects;
import com.alexander.ucm.effect.PlayedEffect;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.move.Combo;
import com.alexander.ucm.move.LockOn;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.ThrownWeapon;
import com.alexander.ucm.script.CustomParticle;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.state.States;
import com.alexander.ucm.store.Behaviors;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface PlatformHelper {

	static PlatformHelper getInstance() {
		return PlatformHelperImpl.INSTANCE;
	}

	String getPlatformName();

	boolean isModLoaded(String modId);

	// the id itself when no such mod is loaded
	String modName(String modId);

	boolean isDevelopmentEnvironment();

	boolean isClient();

	boolean isServer();

	String getModVersion();

	Path getConfigDir();

	// like a registry file of a data pack, empty when its conditions don't match
	<T> DataResult<Optional<T>> decodeData(Codec<T> codec, JsonElement json);

	<T> Registry<T> createRegistry(ResourceKey<Registry<T>> key);

	@Nullable
	MinecraftServer getCurrentServer();

	DataStore dataStore(Object holder);

	@Nullable
	DataStore existingDataStore(Object holder);

	void syncData(Object holder, DataStore store, DataKey.Sync sync);

	int stepBudget();

	int hitRewind();

	// how long a combo lasts without another hit
	int comboTicks();

	Combo combo(LivingEntity entity);

	void combo(LivingEntity entity, Combo combo);

	double lockOnRange();

	LockOn lockOn(Player player);

	void lockOn(Player player, LockOn lock);

	Moves moves(LivingEntity holder);

	ItemAttributeModifiers defaultModifiers(ItemStack stack);

	@Nullable
	Behaviors behaviors(Entity entity);

	void setBehaviors(Entity entity, Behaviors behaviors);

	void openEditor(ServerPlayer player, List<EditorFiles.File> files);

	void openAnimationEditor(ServerPlayer player);

	void sendFiles(Collection<ServerPlayer> players);

	void sendQueries(LivingEntity entity, Map<ResourceLocation, Float> values);

	void playAnimation(LivingEntity entity, Playing playing);

	void stopAnimation(LivingEntity entity, @Nullable ResourceLocation id, int fade);

	void playAnimationToOthers(LivingEntity entity, Playing playing);

	void stopAnimationToOthers(LivingEntity entity, ResourceLocation id, int fade);

	void jumpAnimation(LivingEntity entity, Playing playing, double seconds, int asked);

	void refuseSkip(ServerPlayer player, Playing playing, double seconds, int asked);

	void jumpAnimationToOthers(LivingEntity entity, Playing playing, double seconds);

	void cancelAttack(ServerPlayer player, int sequence, int left);

	void attackLanded(ServerPlayer player, int sequence, double seconds);

	void attackValues(ServerPlayer player, Playing playing);

	void carry(ServerPlayer player, int sequence, int target);

	void hitFeedback(ServerPlayer player, int freeze, float shake);

	void customParticle(ServerPlayer player, CustomParticle particle);

	void playEffect(ServerPlayer player, PlayedEffect effect);

	HeldEffects heldEffects(Entity entity);

	void setHeldEffects(Entity entity, HeldEffects effects);

	// false when something canceled it
	boolean canPlayEffect(ServerLevel level, PlayedEffect effect);

	boolean canStartEffect(Entity entity, ResourceLocation effect, Map<String, Float> values);

	void effectStopped(Entity entity, ResourceLocation effect);

	boolean canStartState(LivingEntity entity, ResourceLocation state, int ticks);

	void stateEnded(LivingEntity entity, ResourceLocation state, boolean expired);

	States states(Entity entity);

	void setStates(Entity entity, States states);

	void playAttack(ServerPlayer player, ResourceLocation attack, int sequence);

	void stun(ServerPlayer player, int ticks);

	void scriptFailed(ServerPlayer player, LoadError failure);

	void playNativeState(Entity entity, String name);

	boolean canAttack(Player player, Entity target);

	boolean canStart(Player player, Attack attack);

	boolean canBreak(Level level, BlockPos pos, BlockState state, Player player);

	boolean canHarvest(Level level, BlockPos pos, BlockState state, Player player);

	void itemBroke(Player player, ItemStack stack, InteractionHand hand);

	EntityType<ThrownWeapon> thrownWeapon();

	boolean multipart(Entity entity);

	void finalizeSpawn(Mob mob, ServerLevel level);
}
