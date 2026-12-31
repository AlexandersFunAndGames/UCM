package com.alexander.ucm.ai;

import com.google.gson.JsonElement;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

public interface AiMob {
	record Cooldown(JsonElement file, long end) {
	}

	record Search(BlockPos to, long time, boolean reached) {
	}

	@Nullable
	AiEdit.Originals ucm$aiOriginals();

	void ucm$setAiOriginals(@Nullable AiEdit.Originals originals);

	int ucm$brainPauses();

	void ucm$changeBrainPauses(int by);

	@Nullable
	List<ScriptBehavior> ucm$brainBehaviors();

	void ucm$setBrainBehaviors(@Nullable List<ScriptBehavior> behaviors);

	// by goal file, since reloads make new goal objects
	Map<ResourceLocation, Cooldown> ucm$cooldowns();

	@Nullable
	Search ucm$moveSearch();

	void ucm$setMoveSearch(Search search);

	@Nullable
	Search ucm$reachSearch();

	void ucm$setReachSearch(Search search);

	void ucm$strafed();

	// xxa stays set after a strafe, this gets it reset
	void ucm$stopStrafe();

	boolean ucm$hasTarget();

	void ucm$setHasTarget(boolean has);
}
