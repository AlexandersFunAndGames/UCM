package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.SpellcasterIllager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// illagers, modded ones too, only draw their held item while aggressive or casting
@Mixin({Mob.class, SpellcasterIllager.class})
public abstract class HeldItemPoseMixin {
	@ModifyReturnValue(method = {"isAggressive", "isCastingSpell"}, at = @At("RETURN"))
	private boolean ucm$holdsForAnimation(boolean on) {
		return on || ModelAnimator.showsItem(this);
	}
}
