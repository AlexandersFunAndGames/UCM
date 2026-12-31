package com.alexander.ucm.mixin;

import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.AiMob;
import com.alexander.ucm.ai.ScriptBehavior;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Mixin(Mob.class)
public abstract class MobMixin implements AiMob {
	@Unique
	@Nullable
	private AiEdit.Originals ucm$aiOriginals;
	@Unique
	private int ucm$brainPauses;
	@Unique
	@Nullable
	private List<ScriptBehavior> ucm$brainBehaviors;
	@Unique
	private final Map<ResourceLocation, Cooldown> ucm$cooldowns = new HashMap<>();
	@Unique
	private boolean ucm$hasTarget;
	@Unique
	@Nullable
	private Search ucm$moveSearch;
	@Unique
	@Nullable
	private Search ucm$reachSearch;
	@Unique
	private int ucm$strafeTicks;

	@Override
	@Nullable
	public AiEdit.Originals ucm$aiOriginals() {
		return ucm$aiOriginals;
	}

	@Override
	public void ucm$setAiOriginals(@Nullable AiEdit.Originals originals) {
		ucm$aiOriginals = originals;
	}

	@Override
	public int ucm$brainPauses() {
		return ucm$brainPauses;
	}

	@Override
	public void ucm$changeBrainPauses(int by) {
		ucm$brainPauses += by;
	}

	@Override
	@Nullable
	public List<ScriptBehavior> ucm$brainBehaviors() {
		return ucm$brainBehaviors;
	}

	@Override
	public void ucm$setBrainBehaviors(@Nullable List<ScriptBehavior> behaviors) {
		ucm$brainBehaviors = behaviors;
	}

	@Override
	public Map<ResourceLocation, Cooldown> ucm$cooldowns() {
		return ucm$cooldowns;
	}

	@Override
	@Nullable
	public Search ucm$moveSearch() {
		return ucm$moveSearch;
	}

	@Override
	public void ucm$setMoveSearch(Search search) {
		ucm$moveSearch = search;
	}

	@Override
	@Nullable
	public Search ucm$reachSearch() {
		return ucm$reachSearch;
	}

	@Override
	public void ucm$setReachSearch(Search search) {
		ucm$reachSearch = search;
	}

	@Override
	public void ucm$strafed() {
		ucm$strafeTicks = 2;
	}

	@Override
	public void ucm$stopStrafe() {
		if (ucm$strafeTicks > 0) ucm$strafeTicks = 1;
	}

	@Inject(method = "serverAiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/control/MoveControl;tick()V", shift = At.Shift.AFTER))
	private void ucm$endStrafe(CallbackInfo ci) {
		if (ucm$strafeTicks > 0 && --ucm$strafeTicks == 0) ((Mob) (Object) this).setXxa(0);
	}

	@Override
	public boolean ucm$hasTarget() {
		return ucm$hasTarget;
	}

	@Override
	public void ucm$setHasTarget(boolean has) {
		ucm$hasTarget = has;
	}
}
