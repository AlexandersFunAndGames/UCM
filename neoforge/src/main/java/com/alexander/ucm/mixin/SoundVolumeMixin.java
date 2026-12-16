package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.warden.Warden;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LivingEntity.class, Bat.class, Cow.class, Squid.class, Bee.class, Allay.class, Wolf.class,
	AbstractHorse.class, EnderDragon.class, Ghast.class, Phantom.class, Slime.class, Warden.class})
public abstract class SoundVolumeMixin {
	@ModifyReturnValue(method = "getSoundVolume", at = @At("RETURN"))
	private float ucm$soundVolume(float original) {
		return (float) Behavior.SOUND_VOLUME.apply((LivingEntity) (Object) this, original);
	}
}
