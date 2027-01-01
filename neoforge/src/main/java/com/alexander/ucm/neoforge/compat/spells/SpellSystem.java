package com.alexander.ucm.neoforge.compat.spells;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.stream.Stream;

// Skillcasting and Spellbooks 3.16 each have one
public interface SpellSystem {
	Stream<ResourceLocation> spells();

	boolean knows(ResourceLocation spell);

	boolean canCast(LivingEntity caster);

	void cast(LivingEntity caster, ResourceLocation spell, int level);

	void stop(LivingEntity caster);

	@Nullable
	ResourceLocation casting(LivingEntity caster);

	default boolean localCasting(Player player) {
		return casting(player) != null;
	}
}
