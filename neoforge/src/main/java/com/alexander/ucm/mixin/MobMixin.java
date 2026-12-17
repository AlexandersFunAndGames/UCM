package com.alexander.ucm.mixin;

import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.AiMob;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import javax.annotation.Nullable;

@Mixin(Mob.class)
public abstract class MobMixin implements AiMob {
	@Unique
	@Nullable
	private AiEdit.Originals ucm$aiOriginals;

	@Override
	@Nullable
	public AiEdit.Originals ucm$aiOriginals() {
		return ucm$aiOriginals;
	}

	@Override
	public void ucm$setAiOriginals(@Nullable AiEdit.Originals originals) {
		ucm$aiOriginals = originals;
	}
}
