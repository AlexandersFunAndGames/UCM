package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, Interaction.class, LivingEntity.class, EnderDragonPart.class, EndCrystal.class, EnderDragon.class, BlockAttachedEntity.class, PrimedTnt.class,
	FallingBlockEntity.class, ArmorStand.class, ShulkerBullet.class, Projectile.class, AbstractArrow.class, AbstractMinecart.class, Boat.class})
public abstract class PickableMixin {
	@ModifyReturnValue(method = "isPickable", at = @At("RETURN"))
	private boolean ucm$pickable(boolean original) {
		return Behavior.PICKABLE.apply((Entity) (Object) this, original);
	}
}
