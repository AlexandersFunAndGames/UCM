package com.alexander.ucm.neoforge;

import com.alexander.ucm.attack.AttackBlockers;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.LockOn;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.state.StateFile;
import com.alexander.ucm.state.States;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.SweepAttackEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class CombatEvents {
	static void register() {
		NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, CombatEvents::tickAttacks);
		noOffHand(PlayerInteractEvent.RightClickItem.class);
		noOffHand(PlayerInteractEvent.RightClickBlock.class);
		noOffHand(PlayerInteractEvent.EntityInteract.class);
		noOffHand(PlayerInteractEvent.EntityInteractSpecific.class);
		NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Pre.class, CombatEvents::freeOffHand);
		NeoForge.EVENT_BUS.addListener(AttackEntityEvent.class, CombatEvents::vanillaAttack);
		NeoForge.EVENT_BUS.addListener(SweepAttackEvent.class, event -> {
			if (!event.getEntity().level().isClientSide && Hits.attacking()) event.setSweeping(false);
		});
		// LOW so an attack's crit setting wins over mods that only follow vanilla's rules
		NeoForge.EVENT_BUS.addListener(EventPriority.LOW, CriticalHitEvent.class, CombatEvents::crit);
		NeoForge.EVENT_BUS.addListener(LivingFallEvent.class, event -> {
			if (event.getEntity() instanceof Player player && !player.level().isClientSide && PlayerAttacks.softLanding(player)) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener(LivingKnockBackEvent.class, CombatEvents::knockback);
		// before the triggers, nothing was hit or used
		NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, LivingIncomingDamageEvent.class, CombatEvents::preventMelee);
		NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, LivingEntityUseItemEvent.Start.class, event -> {
			if (States.prevents(event.getEntity(), StateFile.Prevents.USE_ITEM)) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener(LivingEntityUseItemEvent.Tick.class, event -> {
			if (States.prevents(event.getEntity(), StateFile.Prevents.USE_ITEM)) event.getEntity().stopUsingItem();
		});
		NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerInteractEvent.RightClickItem.class, event -> {
			if (States.prevents(event.getEntity(), StateFile.Prevents.USE_ITEM)) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerInteractEvent.RightClickBlock.class, event -> {
			if (States.prevents(event.getEntity(), StateFile.Prevents.USE_ITEM)) event.setUseItem(TriState.FALSE);
		});
	}

	private static void tickAttacks(PlayerTickEvent.Post event) {
		if (event.getEntity().level().isClientSide) return;
		PlayerAttacks.tick(event.getEntity());
		LockOn.tick(event.getEntity());
	}

	private static <T extends PlayerInteractEvent & ICancellableEvent> void noOffHand(Class<T> type) {
		NeoForge.EVENT_BUS.addListener(type, event -> {
			if (event.getHand() == InteractionHand.OFF_HAND && !event.getLevel().isClientSide && Scripts.current().moves().twoHanded(event.getEntity())) event.setCanceled(true);
		});
	}

	private static void freeOffHand(PlayerTickEvent.Pre event) {
		Player player = event.getEntity();
		if (player.level().isClientSide || !Scripts.current().moves().twoHanded(player)) return;
		if (player.isUsingItem() && player.getUsedItemHand() == InteractionHand.OFF_HAND) player.stopUsingItem();
		if (player.fishing != null && !player.getMainHandItem().canPerformAction(ItemAbilities.FISHING_ROD_CAST)) player.fishing.discard();
	}

	private static void vanillaAttack(AttackEntityEvent event) {
		Player player = event.getEntity();
		if (player.level().isClientSide || player instanceof FakePlayer || Hits.attacking()) return;
		Entity target = event.getTarget() instanceof PartEntity<?> part ? part.getParent() : event.getTarget();
		boolean ours = !AttackBlockers.ownsButton(player) && Scripts.current().attacks().fits(player, Move.Trigger.CLICK);
		if (Hits.stunned(player) || States.prevents(player, StateFile.Prevents.ATTACK) || Hits.fighter(target) && ours && !PlayerAttacks.vanillaAttack(player)) {
			event.setCanceled(true);
		}
	}

	// golems, bees and slimes don't go through Mob.doHurtTarget
	private static void preventMelee(LivingIncomingDamageEvent event) {
		DamageSource source = event.getSource();
		if (!(source.getDirectEntity() instanceof Mob mob) || Hits.scripted() || source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypes.THORNS)) return;
		if (States.prevents(mob, StateFile.Prevents.ATTACK)) event.setCanceled(true);
	}

	private static void crit(CriticalHitEvent event) {
		Boolean crit = Hits.crit();
		if (event.getEntity().level().isClientSide || crit == null || crit == event.isCriticalHit()) return;
		event.setCriticalHit(crit);
		if (crit) event.setDamageMultiplier(1.5F);
	}

	private static void knockback(LivingKnockBackEvent event) {
		if (event.getEntity().level().isClientSide) return;
		event.setStrength(Hits.knockback(event.getEntity(), event.getStrength()));
		Vec3 flight = Hits.flight(event.getEntity());
		// point blank or straight up has no direction, vanilla then pushes away from the thrower
		if (flight == null || flight.horizontalDistanceSqr() < 1.0E-5) return;
		event.setRatioX(-flight.x);
		event.setRatioZ(-flight.z);
	}

	private CombatEvents() {
	}
}
