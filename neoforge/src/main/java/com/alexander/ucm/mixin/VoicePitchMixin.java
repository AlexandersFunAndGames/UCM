package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.monster.ZombieVillager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LivingEntity.class, Bat.class, Parrot.class, ZombieVillager.class})
public abstract class VoicePitchMixin {
	@ModifyReturnValue(method = "getVoicePitch", at = @At("RETURN"))
	private float ucm$voicePitch(float original) {
		return (float) Behavior.VOICE_PITCH.apply((LivingEntity) (Object) this, original);
	}
}
