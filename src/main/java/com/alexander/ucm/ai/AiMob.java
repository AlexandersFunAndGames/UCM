package com.alexander.ucm.ai;

import javax.annotation.Nullable;

public interface AiMob {
	@Nullable
	AiEdit.Originals ucm$aiOriginals();

	void ucm$setAiOriginals(@Nullable AiEdit.Originals originals);

	int ucm$brainPauses();

	void ucm$changeBrainPauses(int by);
}
