package com.alexander.ucm.mixin;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.alexander.ucm.data.ucm_events.UCMEventRegistry;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.packets.ClientboundEntityStoredDataUpdatedPacket;
import com.alexander.ucm.packets.ServerboundEntityStoredDataUpdatedPacket;
import com.alexander.ucm.packets.UCMPacketHandler;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.bool.BoolNewVariableData;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.alexander.ucm.variable_data.list.ListNewVariableData;
import com.alexander.ucm.variable_data.misc.CodeLinkVariableData;
import com.alexander.ucm.variable_data.number.NumNewVariableData;
import com.alexander.ucm.variable_data.string.StringNewVariableData;
import com.google.common.collect.Maps;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;

@Mixin(Entity.class)
public abstract class EntityMixin implements HasStoredData {
	
	@Shadow
	protected boolean firstTick;
	
	@Shadow
	public abstract Level level();
	
	@Shadow
	public abstract int getId();
	
	@Inject(at = @At("RETURN"), method = "dampensVibrations", cancellable = true)
	protected void ucm_dampensVibrations(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_no_vibrations")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_no_vibrations"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "fireImmune", cancellable = true)
	protected void ucm_fireImmune(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_fire_immune")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_fire_immune"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "canSpawnSprintParticle", cancellable = true)
	protected void ucm_canSpawnSprintParticles(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_can_spawn_sprint_particles")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_can_spawn_sprint_particles"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new BoolNewVariableData(callback.getReturnValue())))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "canBeHitByProjectile", cancellable = true)
	protected void ucm_canBeHitByProjectile(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_projectile_hittable")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_projectile_hittable"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new BoolNewVariableData(callback.getReturnValue())))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "isPickable", cancellable = true)
	protected void ucm_isPickable(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_pickable")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_pickable"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new BoolNewVariableData(callback.getReturnValue())))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "isPushable", cancellable = true)
	protected void ucm_isPushable(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_pushable")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_pushable"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new BoolNewVariableData(callback.getReturnValue())))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "canBeCollidedWith", cancellable = true)
	protected void ucm_isSolid(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_solid")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_solid"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new BoolNewVariableData(callback.getReturnValue())))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "displayFireAnimation", cancellable = true)
	protected void ucm_displayFireAnimation(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_display_fire_animation")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_display_fire_animation"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new BoolNewVariableData(callback.getReturnValue())))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "ignoreExplosion", cancellable = true)
	protected void ucm_ignoreExplosion(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_ignores_explosions")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_ignores_explosions"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new BoolNewVariableData(callback.getReturnValue())))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "isEffectiveAi", cancellable = true)
	protected void ucm_isEffectiveAi(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_ai_enabled")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_ai_enabled"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new BoolNewVariableData(callback.getReturnValue())))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "canFreeze", cancellable = true)
	protected void ucm_canFreeze(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_can_freeze")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_can_freeze"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new BoolNewVariableData(callback.getReturnValue())))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getPistonPushReaction", cancellable = true)
	protected void ucm_getPistonPushReaction(CallbackInfoReturnable<PushReaction> callback) {
		if (hasStoredData("builtin_piston_reaction")) {
			callback.setReturnValue(Enum.valueOf(PushReaction.class, KeyedData.<String>performTask(getStoredData("builtin_piston_reaction"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new StringNewVariableData(callback.getReturnValue().name())))
			)))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getSoundSource", cancellable = true)
	protected void ucm_getSoundSource(CallbackInfoReturnable<SoundSource> callback) {
		if (hasStoredData("builtin_sound_source")) {
			callback.setReturnValue(Enum.valueOf(SoundSource.class, KeyedData.<String>performTask(getStoredData("builtin_sound_source"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new StringNewVariableData(callback.getReturnValue().name())))
			)))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getBlockJumpFactor", cancellable = true)
	protected void ucm_getBlockJumpFactor(CallbackInfoReturnable<Float> callback) {
		if (hasStoredData("builtin_block_jump_factor")) {
			callback.setReturnValue(KeyedData.<Number>performTask(getStoredData("builtin_block_jump_factor"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData(callback.getReturnValue())))
			))).floatValue());
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getBlockSpeedFactor", cancellable = true)
	protected void ucm_getBlockSpeedFactor(CallbackInfoReturnable<Float> callback) {
		if (hasStoredData("builtin_block_speed_factor")) {
			callback.setReturnValue(KeyedData.<Number>performTask(getStoredData("builtin_block_speed_factor"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData(callback.getReturnValue())))
			))).floatValue());
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getPickRadius", cancellable = true)
	protected void ucm_getPickRadius(CallbackInfoReturnable<Float> callback) {
		if (hasStoredData("builtin_pick_radius")) {
			callback.setReturnValue(KeyedData.<Number>performTask(getStoredData("builtin_pick_radius"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData(callback.getReturnValue())))
			))).floatValue());
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getMaxAirSupply", cancellable = true)
	protected void ucm_getDrownTime(CallbackInfoReturnable<Integer> callback) {
		if (hasStoredData("builtin_max_drown_time")) {
			callback.setReturnValue((int)(KeyedData.<Number>performTask(getStoredData("builtin_max_drown_time"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData((float)callback.getReturnValue() / 20.0F)))
			))).floatValue() * 20.0F));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getTicksRequiredToFreeze", cancellable = true)
	protected void ucm_getFreezeTime(CallbackInfoReturnable<Integer> callback) {
		if (hasStoredData("builtin_max_freeze_time")) {
			callback.setReturnValue((int)(KeyedData.<Number>performTask(getStoredData("builtin_max_freeze_time"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData((float)callback.getReturnValue() / 20.0F)))
			))).floatValue() * 20.0F));
		}
	}
	
	public Optional<Float> fallDamageMultiplier() {
		if (hasStoredData("builtin_fall_damage_multiplier")) {
			return Optional.of(KeyedData.<Number>performTask(getStoredData("builtin_fall_damage_multiplier"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))).floatValue());
		}
		return Optional.empty();
	}
	
	@ModifyVariable(method = "causeFallDamage", at = @At("HEAD"), ordinal = 1)
	private float ucm_fallDamageMultiplier(float o) {
		Optional<Float> f = fallDamageMultiplier();
		return f.isPresent() ? o * f.get() : o;
	}
	
	@Inject(at = @At("HEAD"), method = "causeFallDamage", cancellable = true)
	protected void ucm_cancelFallDamage(float p_146828_, float p_146829_, DamageSource p_146830_, CallbackInfoReturnable<Boolean> callback) {
		Optional<Float> f = fallDamageMultiplier();
		if (f.isPresent() && f.get() <= 0) {
			callback.setReturnValue(false);
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getDimensions", cancellable = true)
	protected void ucm_overrideDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> callback) {
		EntityDimensions ret = callback.getReturnValue();
		Optional<Float> width = Optional.empty();
		if (hasStoredData("builtin_bb_width")) {
			width = Optional.of(KeyedData.<Number>performTask(getStoredData("builtin_bb_width"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData(callback.getReturnValue().width)))
			))).floatValue());
		}
		Optional<Float> height = Optional.empty();
		if (hasStoredData("builtin_bb_height")) {
			height = Optional.of(KeyedData.<Number>performTask(getStoredData("builtin_bb_height"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData(callback.getReturnValue().height)))
			))).floatValue());
		}
		if (width.isPresent() || height.isPresent()) {
			callback.setReturnValue(EntityDimensions.scalable(width.isPresent() ? width.get() : ret.width, height.isPresent() ? height.get() : ret.height));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getEyeHeight", cancellable = true)
	protected void ucm_overrideEyeHeight(Pose pose, EntityDimensions dimensions, CallbackInfoReturnable<Float> callback) {
		if (hasStoredData("builtin_eye_height")) {
			callback.setReturnValue(KeyedData.<Number>performTask(getStoredData("builtin_eye_height"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))).floatValue());
		}
	}
	
	private final Map<String, StoredDataInstance> storedData = Maps.newHashMap();
	
	@Override
	public Map<String, StoredDataInstance> storedData() {
		return storedData;
	}
	
	@Override
	public void syncStoredDataUpdated(String name, StoredDataInstance data) {
		if (level().isClientSide()) { 
			UCMPacketHandler.sendToServer(new ServerboundEntityStoredDataUpdatedPacket(getId(), name, data));
		} else {
			UCMPacketHandler.sendToAllPlayers(new ClientboundEntityStoredDataUpdatedPacket(getId(), name, data), level());
		}
 	}
	
	@Inject(at = @At("HEAD"), method = "tick", cancellable = true)
	protected void ucm_preTick(CallbackInfo callback) {
		UCMEventRegistry.triggerEvent("entity_tick_pre", new ListNewVariableData(List.of(
				KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(this.level()))),
				KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
		)));
	}
	
	@Inject(at = @At("TAIL"), method = "tick", cancellable = true)
	protected void ucm_postTick(CallbackInfo callback) {
		tickStoredData();
		UCMEventRegistry.triggerEvent("entity_tick_post", new ListNewVariableData(List.of(
				KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(this.level()))),
				KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
		)));
	}
	
	@Inject(method = "saveWithoutId", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;addAdditionalSaveData(Lnet/minecraft/nbt/CompoundTag;)V", ordinal = 0), cancellable = true)
	protected void ucm_saveStoredData(CompoundTag tag, CallbackInfoReturnable<CompoundTag> callback) {
		tag.put("UCMStoredData", new ListTag());
		storedData.forEach((s, d) -> {
			tag.getList("UCMStoredData", 10).add(d.save());
		});
	}
	
	@Inject(method = "load", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;readAdditionalSaveData(Lnet/minecraft/nbt/CompoundTag;)V", ordinal = 0), cancellable = true)
	protected void ucm_readStoredData(CompoundTag tag, CallbackInfo callback) {
		ListTag list = tag.getList("UCMStoredData", 10);
		for (int i = 0; i < list.size(); i++) {
			StoredDataInstance data = new StoredDataInstance(list.getCompound(i));
			if (firstTick) {
				storeData(data.name, data);
			} else {
				storedData().put(data.name, data);
			}
		}
	}
	
	@Inject(at = @At("HEAD"), method = "remove", cancellable = true)
	protected void ucm_entityRemoved(Entity.RemovalReason reason, CallbackInfo callback) {
		UCMEventRegistry.triggerEvent("entity_removed", new ListNewVariableData(List.of(
				KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(this.level()))),
				KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
				KeyedData.variable(new KeyedData("removal_reason", new StringNewVariableData(reason.name())))
		)));
	}
}