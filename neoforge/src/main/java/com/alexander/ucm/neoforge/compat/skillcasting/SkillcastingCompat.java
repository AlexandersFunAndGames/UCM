package com.alexander.ucm.neoforge.compat.skillcasting;

import com.alexander.ucm.neoforge.compat.spells.SpellSystem;
import com.alexander.ucm.neoforge.compat.spells.SpellTriggers;
import io.redspace.skillcasting.cast.ActiveCast;
import io.redspace.skillcasting.cast.CastContext;
import io.redspace.skillcasting.cast.CastEndReason;
import io.redspace.skillcasting.cast.CastSource;
import io.redspace.skillcasting.cast.CastType;
import io.redspace.skillcasting.cast.CasterRef;
import io.redspace.skillcasting.cast.EntityCasterRef;
import io.redspace.skillcasting.cast.SkillcastingData;
import io.redspace.skillcasting.cast.SkillcastingManager;
import io.redspace.skillcasting.event.SkillCastEvent;
import io.redspace.skillcasting.registry.SkillRegistry;
import io.redspace.skillcasting.registry.SkillcastingComponentTypes;
import io.redspace.skillcasting.registry.SkillcastingRegistries;
import io.redspace.skillcasting.skill.AbstractSkill;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

import javax.annotation.Nullable;
import java.util.stream.Stream;

// Spellbooks 4 casts through this
public final class SkillcastingCompat implements SpellSystem {
	public SkillcastingCompat() {
		// last, other mods can still cancel it before we stop the attack
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, SkillCastEvent.PreCast.class, SkillcastingCompat::start);
		NeoForge.EVENT_BUS.addListener(SkillCastEvent.PostCast.class, SkillcastingCompat::cast);
		NeoForge.EVENT_BUS.addListener(SkillCastEvent.Complete.class, SkillcastingCompat::complete);
	}

	private static void start(SkillCastEvent.PreCast event) {
		CastContext context = event.getCastContext();
		LivingEntity caster = living(context);
		// instant ones can still carry a cast time
		int castTicks = context.skill().value().getCastType() == CastType.INSTANT ? 0 : context.getOrDefault(SkillcastingComponentTypes.CAST_TIME, 0);
		if (caster != null && SpellTriggers.start(caster, id(context), context.getSkillLevel(), castTicks)) event.setCanceled(true);
	}

	private static void cast(SkillCastEvent.PostCast event) {
		CastContext context = event.getCastContext();
		LivingEntity caster = living(context);
		if (caster != null) SpellTriggers.cast(caster, id(context), context.getSkillLevel());
	}

	private static void complete(SkillCastEvent.Complete event) {
		CastContext context = event.getCastContext();
		LivingEntity caster = living(context);
		if (caster != null) SpellTriggers.end(caster, id(context), event.getCastEndReason().isCompletion());
	}

	// blocks and virtual casters have no entity to run a script on
	@Nullable
	private static LivingEntity living(CastContext context) {
		return context.caster() instanceof EntityCasterRef ref && ref.entity() instanceof LivingEntity entity ? entity : null;
	}

	private static ResourceLocation id(CastContext context) {
		return context.skill().value().getSkillId();
	}

	@Override
	public Stream<ResourceLocation> spells() {
		return SkillcastingRegistries.SKILL_REGISTRY.keySet().stream();
	}

	@Override
	public boolean knows(ResourceLocation spell) {
		return SkillcastingRegistries.SKILL_REGISTRY.containsKey(spell);
	}

	@Override
	public boolean canCast(LivingEntity caster) {
		return true;
	}

	@Override
	public void cast(LivingEntity caster, ResourceLocation spell, int level) {
		// casting the running one again would cancel it
		if (spell.equals(casting(caster))) return;
		Holder<AbstractSkill> holder = SkillRegistry.holder(spell);
		if (caster instanceof Mob mob) SkillcastingManager.initiateMobCast(mob, holder, level, null);
		else SkillcastingManager.attemptInitiateCast(CasterRef.entity(caster), holder, level, CastSource.COMMAND);
	}

	@Override
	public void stop(LivingEntity caster) {
		SkillcastingManager.cancelCast(CasterRef.entity(caster), CastEndReason.INTERRUPTED);
	}

	@Override
	@Nullable
	public ResourceLocation casting(LivingEntity caster) {
		if (!SkillcastingData.has(caster)) return null;
		ActiveCast active = SkillcastingData.get(caster).getActiveCast();
		return active == null ? null : id(active.context());
	}

	@Override
	public boolean localCasting(Player player) {
		// instant ones are active for a moment too
		return casting(player) != null && SkillcastingData.get(player).getActiveCast().context().skill().value().getCastType() != CastType.INSTANT;
	}
}
