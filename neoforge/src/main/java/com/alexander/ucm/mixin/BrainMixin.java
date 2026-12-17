package com.alexander.ucm.mixin;

import com.alexander.ucm.ai.Activities;
import com.alexander.ucm.ai.AiBrain;
import com.alexander.ucm.ai.AiMob;
import com.alexander.ucm.ai.ScriptBehavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.schedule.Activity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nullable;
import java.util.List;

@Mixin(Brain.class)
public abstract class BrainMixin implements AiBrain {
	@Unique
	@Nullable
	private Activities ucm$activities;

	@Override
	@Nullable
	public Activities ucm$activities() {
		return ucm$activities;
	}

	@Override
	public void ucm$setActivities(@Nullable Activities activities) {
		ucm$activities = activities;
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void ucm$followEdits(ServerLevel level, LivingEntity entity, CallbackInfo ci) {
		if (!(entity instanceof AiMob mob)) return;
		Activities.follow(mob, (Brain<?>) (Object) this);
		ScriptBehavior.follow(mob, (Brain<?>) (Object) this);
	}

	@WrapWithCondition(method = "tick", at = {
		@At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/Brain;startEachNonRunningBehavior(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V"),
		@At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/Brain;tickEachRunningBehavior(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V")
	})
	private boolean ucm$skipWhilePaused(Brain<?> brain, ServerLevel level, LivingEntity entity) {
		return !(entity instanceof AiMob mob) || mob.ucm$brainPauses() == 0;
	}

	@ModifyVariable(method = "setActiveActivityToFirstValid", at = @At("HEAD"), argsOnly = true)
	private List<Activity> ucm$editActivityList(List<Activity> activities) {
		return ucm$activities == null ? activities : ucm$activities.order(activities);
	}

	@ModifyVariable(method = "setActiveActivityIfPossible", at = @At("HEAD"), argsOnly = true)
	private Activity ucm$editActivity(Activity activity) {
		return ucm$activities == null ? activity : ucm$activities.pick((Brain<?>) (Object) this, activity);
	}

	@ModifyReturnValue(method = "activityRequirementsAreMet", at = @At("RETURN"))
	private boolean ucm$editedRequirements(boolean met, @Local(argsOnly = true) Activity activity) {
		return ucm$activities == null ? met : ucm$activities.met((Brain<?>) (Object) this, activity, met);
	}
}
