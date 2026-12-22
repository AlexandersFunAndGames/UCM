package com.alexander.ucm.ai;

import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

public interface AiMob {
	record Cooldown(JsonElement file, long end) {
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

	boolean ucm$hasTarget();

	void ucm$setHasTarget(boolean has);
}
