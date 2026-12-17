package com.alexander.ucm.ai;

import javax.annotation.Nullable;
import java.util.List;

public interface AiMob {
	@Nullable
	AiEdit.Originals ucm$aiOriginals();

	void ucm$setAiOriginals(@Nullable AiEdit.Originals originals);

	int ucm$brainPauses();

	void ucm$changeBrainPauses(int by);

	@Nullable
	List<ScriptBehavior> ucm$brainBehaviors();

	void ucm$setBrainBehaviors(@Nullable List<ScriptBehavior> behaviors);

	boolean ucm$hasTarget();

	void ucm$setHasTarget(boolean has);
}
