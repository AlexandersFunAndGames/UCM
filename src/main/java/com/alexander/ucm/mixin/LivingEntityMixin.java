package com.alexander.ucm.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.alexander.ucm.data.ucm_events.UCMEventRegistry;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.bool.BoolNewVariableData;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.alexander.ucm.variable_data.list.ListNewVariableData;
import com.alexander.ucm.variable_data.misc.CodeLinkVariableData;
import com.alexander.ucm.variable_data.number.NumNewVariableData;
import com.alexander.ucm.variable_data.string.StringNewVariableData;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin extends Entity implements HasStoredData {

	public LivingEntityMixin(EntityType<?> p_19870_, Level p_19871_) {
		super(p_19870_, p_19871_);
	}

	@Inject(at = @At("RETURN"), method = "isPickable", cancellable = true)
	protected void ucm_isPickable(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_pickable")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_pickable"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "isPushable", cancellable = true)
	protected void ucm_isPushable(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_pushable")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_pushable"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "canSpawnSoulSpeedParticle", cancellable = true)
	protected void ucm_canSpawnSoulSpeedParticle(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_can_spawn_soul_speed_particle")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_can_spawn_soul_speed_particle"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getScale", cancellable = true)
	protected void ucm_getScale(CallbackInfoReturnable<Float> callback) {
		if (hasStoredData("builtin_scale")) {
			callback.setReturnValue(KeyedData.<Number>performTask(getStoredData("builtin_scale"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData(callback.getReturnValue())))
			))).floatValue());
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getSoundVolume", cancellable = true)
	protected void ucm_getSoundVolume(CallbackInfoReturnable<Float> callback) {
		if (hasStoredData("builtin_sound_volume")) {
			callback.setReturnValue(KeyedData.<Number>performTask(getStoredData("builtin_sound_volume"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData(callback.getReturnValue())))
			))).floatValue());
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getVoicePitch", cancellable = true)
	protected void ucm_getVoicePitch(CallbackInfoReturnable<Float> callback) {
		if (hasStoredData("builtin_voice_pitch")) {
			callback.setReturnValue(KeyedData.<Number>performTask(getStoredData("builtin_voice_pitch"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData(callback.getReturnValue())))
			))).floatValue());
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getJumpPower", cancellable = true)
	protected void ucm_getJumpPower(CallbackInfoReturnable<Float> callback) {
		if (hasStoredData("builtin_jump_power")) {
			callback.setReturnValue(KeyedData.<Number>performTask(getStoredData("builtin_jump_power"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData(callback.getReturnValue())))
			))).floatValue());
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getJumpBoostPower", cancellable = true)
	protected void ucm_getJumpBoostPower(CallbackInfoReturnable<Float> callback) {
		if (hasStoredData("builtin_jump_boost_power")) {
			callback.setReturnValue(KeyedData.<Number>performTask(getStoredData("builtin_jump_boost_power"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData(callback.getReturnValue())))
			))).floatValue());
		}
	}
	
	@Inject(at = @At("RETURN"), method = "isImmobile", cancellable = true)
	protected void ucm_isImmobile(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_immobilised")) {			
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_immobilised"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "canDisableShield", cancellable = true)
	protected void ucm_canDisableShield(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_can_disable_shield")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_can_disable_shield"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "isSensitiveToWater", cancellable = true)
	protected void ucm_isSensitiveToWater(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_hurt_by_water")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_hurt_by_water"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "isAffectedByFluids", cancellable = true)
	protected void ucm_isAffectedByFluids(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_affected_by_fluids")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_affected_by_fluids"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "canBeSeenAsEnemy", cancellable = true)
	protected void ucm_canBeSeenAsEnemy(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_can_be_seen_as_enemy")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_can_be_seen_as_enemy"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "canBeSeenByAnyone", cancellable = true)
	protected void ucm_canBeSeenByAnyone(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_can_be_seen_by_anyone")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_can_be_seen_by_anyone"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "isInvertedHealAndHarm", cancellable = true)
	protected void ucm_isInvertedHealAndHarm(CallbackInfoReturnable<Boolean> callback) {
		if (hasStoredData("builtin_inverted_heal_and_harm")) {
			callback.setReturnValue(KeyedData.performTask(getStoredData("builtin_inverted_heal_and_harm"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this)))
			))));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getCurrentSwingDuration", cancellable = true)
	protected void ucm_getCurrentSwingDuration(CallbackInfoReturnable<Integer> callback) {
		if (hasStoredData("builtin_swing_duration")) {
			callback.setReturnValue((int)(KeyedData.<Number>performTask(getStoredData("builtin_swing_duration"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData((float)callback.getReturnValue() / 20.0F)))
			))).floatValue() * 20.0F));
		}
	}
	
	@Inject(at = @At("RETURN"), method = "decreaseAirSupply", cancellable = true)
	protected void ucm_decreaseAirSupply(int in, CallbackInfoReturnable<Integer> callback) {
		if (hasStoredData("builtin_max_drown_time") && getMaxAirSupply() < 0) {
			callback.setReturnValue(in);
		}
	}
	
	@Inject(at = @At("RETURN"), method = "getExperienceReward", cancellable = true)
	protected void ucm_getExperienceReward(CallbackInfoReturnable<Integer> callback) {
		if (hasStoredData("builtin_experience_reward")) {
			callback.setReturnValue(KeyedData.<Number>performTask(getStoredData("builtin_experience_reward"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData(callback.getReturnValue())))
			))).intValue());
		}
	}
	
	@ModifyConstant(method = "tickDeath", constant = @Constant(intValue = 20, ordinal = 0))
	private int ucm_deathDuration(int o) {
		if (hasStoredData("builtin_death_duration")) {
			return (int)(KeyedData.<Number>performTask(getStoredData("builtin_death_duration"), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(level()))),
					KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
					KeyedData.variable(new KeyedData("original_result", new NumNewVariableData((float)o / 20.0F)))
			))).floatValue() * 20.0F);
		}
		return o;
	}
	
	private float oldHealth = 0;
	private boolean cancelHurt = false;
	
	@ModifyVariable(method = "hurt", at = @At("HEAD"), ordinal = 0)
	private float ucm_preHurt(float o, @Local(ordinal = 0) LocalRef<DamageSource> source) {
		cancelHurt = false;
		oldHealth = getHealth();
		UCMEventRegistry.triggerEvent("living_hurt_pre", new ListNewVariableData(List.of(
				KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(this.level()))),
				KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
				KeyedData.variable(new KeyedData("damage", new NumNewVariableData(o))),
				KeyedData.variable(new KeyedData("causing_entity", new CodeLinkVariableData(source.get().getEntity()))),
				KeyedData.variable(new KeyedData("direct_entity", new CodeLinkVariableData(source.get().getDirectEntity()))),
				KeyedData.variable(new KeyedData("damage_type", new StringNewVariableData(level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getKey(source.get().type()).toString())))
		)));
		cancelHurt = KeyedData.getLast("cancel_hurt") != null;
		return KeyedData.getLast("damage").<Number>getFlex().floatValue();
	}
	
	@Inject(at = @At("HEAD"), method = "hurt", cancellable = true)
	protected void ucm_cancelHurt(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback) {
		if (cancelHurt) {
			callback.setReturnValue(false);;
		}
	}
	
	@Inject(at = @At("RETURN"), method = "hurt", cancellable = true)
	protected void ucm_postHurt(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback) {
		float healthLost = oldHealth - getHealth();
		UCMEventRegistry.triggerEvent("living_hurt_post", new ListNewVariableData(List.of(
				KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(this.level()))),
				KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(this))),
				KeyedData.variable(new KeyedData("damage", new NumNewVariableData(amount))),
				KeyedData.variable(new KeyedData("health_lost", new NumNewVariableData(healthLost))),
				KeyedData.variable(new KeyedData("causing_entity", new CodeLinkVariableData(source.getEntity()))),
				KeyedData.variable(new KeyedData("direct_entity", new CodeLinkVariableData(source.getDirectEntity()))),
				KeyedData.variable(new KeyedData("damage_type", new StringNewVariableData(level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getKey(source.type()).toString()))),
				KeyedData.variable(new KeyedData("hurt_successful", new BoolNewVariableData(callback.getReturnValue())))
		)));
	}
	
	@Shadow
	public abstract float getHealth();
}