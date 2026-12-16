package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, ExperienceOrb.class, LightningBolt.class, Parrot.class, Rabbit.class, EnderDragon.class, ItemEntity.class, Ghast.class,
	Monster.class, Phantom.class, Shulker.class, Slime.class, Breeze.class, Hoglin.class, Player.class, ShulkerBullet.class})
public abstract class SoundSourceMixin {
	@ModifyReturnValue(method = "getSoundSource", at = @At("RETURN"))
	private SoundSource ucm$soundSource(SoundSource original) {
		return Behavior.SOUND_SOURCE.apply((Entity) (Object) this, original);
	}
}
