package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.OminousItemSpawner;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.material.PushReaction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, AreaEffectCloud.class, Display.class, Interaction.class, Marker.class, OminousItemSpawner.class, ArmorStand.class})
public abstract class PistonPushReactionMixin {
	@ModifyReturnValue(method = "getPistonPushReaction", at = @At("RETURN"))
	private PushReaction ucm$pistonReaction(PushReaction original) {
		return Behavior.PISTON_REACTION.apply((Entity) (Object) this, original);
	}
}
