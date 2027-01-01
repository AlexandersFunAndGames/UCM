package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.neoforge.client.move.LocalAttacks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
	private boolean ucm$outline(boolean glowing, Entity entity) {
		return glowing || EffectStage.GAME.looks.outline(entity) != null;
	}

	@WrapMethod(method = "startAttack")
	private boolean ucm$startAttack(Operation<Boolean> original) {
		LocalAttacks.starting(true);
		boolean hit = original.call();
		LocalAttacks.starting(false);
		return hit;
	}
}
