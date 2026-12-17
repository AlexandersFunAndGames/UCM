package com.alexander.ucm.mixin;

import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.BuiltBehavior;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.util.Pair;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.GateBehavior;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.TriggerGate;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.behavior.declarative.Trigger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(TriggerGate.class)
public abstract class TriggerGateMixin {
	@Inject(method = "triggerGate", at = @At("RETURN"))
	private static void ucm$rememberChildren(List<Pair<? extends Trigger<?>, Integer>> triggers, GateBehavior.OrderPolicy order, GateBehavior.RunningPolicy running,
		CallbackInfoReturnable<OneShot<?>> cir) {
		List<BehaviorControl<?>> children = new ArrayList<>();
		for (Pair<? extends Trigger<?>, Integer> pair : triggers) {
			if (!(pair.getFirst() instanceof BehaviorControl<?> child)) continue;
			// piglin's bare triggerIf(e -> true) slot has no name to remove it by
			if (child.getClass().getNestHost() == BehaviorBuilder.class && ((BuiltBehavior) child).ucm$builder() == null) continue;
			children.add(child);
		}
		((BuiltBehavior) cir.getReturnValue()).ucm$setChildren(children);
	}

	// the gate calls trigger() directly, tryStart never sees its children
	@WrapOperation(method = "lambda$triggerGate$1", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/behavior/declarative/Trigger;trigger(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;J)Z"))
	private static boolean ucm$skipRemoved(Trigger<?> trigger, ServerLevel level, LivingEntity entity, long time, Operation<Boolean> original) {
		if (trigger instanceof BehaviorControl<?> child && AiEdit.removed(entity, child)) return false;
		return original.call(trigger, level, entity, time);
	}
}
