package com.alexander.ucm.neoforge;

import com.alexander.ucm.move.Combatant;
import com.alexander.ucm.ai.AiMob;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.mixin.LivingEntityAccessor;
import com.alexander.ucm.mixin.ProjectileAccessor;
import com.alexander.ucm.effect.HeldEffects;
import com.alexander.ucm.move.Combo;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Frame;
import com.alexander.ucm.state.States;
import com.alexander.ucm.store.DataStore;
import net.minecraft.network.protocol.game.ClientboundCooldownPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

final class ScriptEvents {
	private static boolean inShot;

	static void register() {
		NeoForge.EVENT_BUS.addListener(EntityTickEvent.Pre.class, ScriptEvents::tick);
		// LOWEST so joins another mod cancels never reach scripts
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EntityJoinLevelEvent.class, ScriptEvents::join);
		NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, ScriptEvents::damage);
		NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, ScriptEvents::damaged);
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingDeathEvent.class, ScriptEvents::death);
		NeoForge.EVENT_BUS.addListener(LivingChangeTargetEvent.class, ScriptEvents::changeTarget);
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerInteractEvent.RightClickItem.class, ScriptEvents::useItem);
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingEntityUseItemEvent.Tick.class, ScriptEvents::useTick);
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingEntityUseItemEvent.Stop.class, ScriptEvents::release);
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ProjectileImpactEvent.class, ScriptEvents::projectileHit);
	}

	private static void tick(EntityTickEvent.Pre event) {
		Entity entity = event.getEntity();
		if (entity.level().isClientSide) {
			PlatformHelper.getInstance().states(entity).countDown();
			return;
		}
		if (!(entity instanceof LivingEntity living)) {
			DataStore store = entity.getExistingDataOrNull(UCMAttachments.DATA);
			if (store != null) store.tick();
			return;
		}
		DataStore store = living.getData(UCMAttachments.DATA);
		store.tick();
		Combo.tick(living);
		States.tick(living);
		int budget = UCMConfig.STEP_BUDGET.getAsInt();
		// world access isn't safe during chunk load joins, spawn fires on the first tick
		if (store.markSpawned()) Triggers.ENTITY_SPAWN.fire(living, budget);
		Triggers.ENTITY_TICK.fire(living, budget);
		if (living instanceof Mob mob) {
			boolean has = mob.getTarget() != null;
			AiMob ai = (AiMob) mob;
			if (has != ai.ucm$hasTarget()) {
				ai.ucm$setHasTarget(has);
				PacketDistributor.sendToPlayersTrackingEntity(mob, new TargetPayload(mob.getId(), has));
			}
		}
	}

	private static void join(EntityJoinLevelEvent event) {
		if (event.getLevel().isClientSide) return;
		Entity entity = event.getEntity();
		// the constructor's size event fires before saved size overrides are loaded
		if (entity.hasData(UCMAttachments.BEHAVIORS)) entity.refreshDimensions();
		DataStore store = entity.getExistingDataOrNull(UCMAttachments.DATA);
		if (store != null) UCMAttachments.attachSynced(entity, store);
		// goals aren't saved, loaded mobs need them too
		if (entity instanceof Mob mob) {
			ScriptReloadListener.detach(mob);
			ScriptReloadListener.attach(mob, Scripts.current());
		}
		if (event.loadedFromDisk()) return;
		if (entity instanceof Projectile projectile && shotCancelled(projectile)) {
			event.setCanceled(true);
			return;
		}
		Triggers.ENTITY_JOIN.fire(entity, UCMConfig.STEP_BUDGET.getAsInt());
	}

	private static boolean shotCancelled(Projectile projectile) {
		// shoot inside projectile_shot would run it forever, and teleported ones join a second time
		if (inShot || ((ProjectileAccessor) projectile).ucm$hasBeenShot() || !(projectile.getOwner() instanceof LivingEntity shooter)) return false;
		Frame frame = Triggers.PROJECTILE_SHOT.frame(shooter);
		if (frame == null) return false;
		ItemStack weapon = projectile.getWeaponItem();
		frame.obj(Triggers.SHOT_PROJECTILE.slot(), projectile);
		frame.obj(Triggers.SHOT_WEAPON.slot(), weapon == null ? ItemStack.EMPTY : weapon);
		inShot = true;
		try {
			return Triggers.PROJECTILE_SHOT.fire(shooter, frame, UCMConfig.STEP_BUDGET.getAsInt());
		} finally {
			inShot = false;
		}
	}

	private static void projectileHit(ProjectileImpactEvent event) {
		Projectile projectile = event.getProjectile();
		if (projectile.level().isClientSide || !(projectile.getOwner() instanceof LivingEntity shooter)) return;
		Frame frame = Triggers.PROJECTILE_HIT.frame(shooter);
		if (frame == null) return;
		HitResult hit = event.getRayTraceResult();
		Entity target = hit instanceof EntityHitResult entityHit ? entityHit.getEntity() : null;
		Vec3 at = hit.getLocation();
		// entity hits are reported at their feet
		if (target != null) {
			Vec3 from = projectile.position();
			at = target.getBoundingBox().inflate(0.3).clip(from, from.add(projectile.getDeltaMovement())).orElse(from);
		}
		frame.obj(Triggers.HIT_PROJECTILE.slot(), projectile);
		frame.obj(Triggers.HIT_TARGET.slot(), target);
		frame.obj(Triggers.HIT_AT.slot(), at);
		if (Triggers.PROJECTILE_HIT.fire(shooter, frame, UCMConfig.STEP_BUDGET.getAsInt())) event.setCanceled(true);
	}

	private static void useTick(LivingEntityUseItemEvent.Tick event) {
		LivingEntity user = event.getEntity();
		// a state can have just stopped it
		if (user.level().isClientSide || !user.isUsingItem()) return;
		Frame frame = Triggers.ITEM_USE_TICK.frame(user);
		if (frame == null) return;
		frame.obj(Triggers.TICK_STACK.slot(), event.getItem());
		frame.num(Triggers.TICK_TICKS.slot(), user.getTicksUsingItem());
		Triggers.ITEM_USE_TICK.fire(user, frame, UCMConfig.STEP_BUDGET.getAsInt());
	}

	private static void release(LivingEntityUseItemEvent.Stop event) {
		LivingEntity user = event.getEntity();
		if (user.level().isClientSide) return;
		Frame frame = Triggers.ITEM_RELEASE.frame(user);
		if (frame == null) return;
		frame.obj(Triggers.RELEASE_STACK.slot(), event.getItem());
		frame.num(Triggers.RELEASE_TICKS.slot(), user.getTicksUsingItem());
		if (!Triggers.ITEM_RELEASE.fire(user, frame, UCMConfig.STEP_BUDGET.getAsInt())) return;
		event.setCanceled(true);
		// the client ran its own release, a crossbow looks loaded there
		if (user instanceof ServerPlayer online) online.inventoryMenu.sendAllDataToRemote();
	}

	private static void damage(LivingIncomingDamageEvent event) {
		if (event.getEntity().level().isClientSide || wontLand(event.getEntity(), event.getSource(), event.getAmount())) return;
		int budget = UCMConfig.STEP_BUDGET.getAsInt();
		if (event.getSource().getEntity() instanceof LivingEntity attacker && attackCancelled(event, attacker, budget)) return;
		// a script killed it, hurt() would call die() again
		if (!event.getEntity().isAlive()) {
			event.setCanceled(true);
			return;
		}
		hurt(event, budget);
		if (!event.getEntity().isAlive()) event.setCanceled(true);
	}

	// vanilla drops these hits right after the event (i-frames or a full shield block)
	private static boolean wontLand(LivingEntity victim, DamageSource source, float amount) {
		if (amount > 0 && victim.isDamageSourceBlocked(source)) return true;
		return victim.invulnerableTime > 10 && amount <= ((LivingEntityAccessor) victim).ucm$getLastHurt() && !source.is(DamageTypeTags.BYPASSES_COOLDOWN);
	}

	private static boolean attackCancelled(LivingIncomingDamageEvent event, LivingEntity attacker, int budget) {
		Frame frame = Triggers.ENTITY_ATTACK.frame(attacker);
		if (frame == null) return false;
		DamageSource source = event.getSource();
		frame.obj(Triggers.ATTACK_TARGET.slot(), event.getEntity());
		frame.obj(Triggers.ATTACK_DIRECT.slot(), source.getDirectEntity());
		frame.obj(Triggers.ATTACK_SOURCE.slot(), source.typeHolder().getRegisteredName());
		frame.num(Triggers.ATTACK_AMOUNT.slot(), event.getAmount());
		if (Triggers.ENTITY_ATTACK.fire(attacker, frame, budget)) {
			event.setCanceled(true);
			return true;
		}
		setAmount(event, frame.num(Triggers.ATTACK_AMOUNT.slot()));
		return false;
	}

	private static void hurt(LivingIncomingDamageEvent event, int budget) {
		LivingEntity victim = event.getEntity();
		Frame frame = Triggers.ENTITY_HURT.frame(victim);
		if (frame == null) return;
		DamageSource source = event.getSource();
		frame.obj(Triggers.HURT_ATTACKER.slot(), source.getEntity());
		frame.obj(Triggers.HURT_DIRECT.slot(), source.getDirectEntity());
		frame.obj(Triggers.HURT_SOURCE.slot(), source.typeHolder().getRegisteredName());
		frame.num(Triggers.HURT_AMOUNT.slot(), event.getAmount());
		boolean canceled = Triggers.ENTITY_HURT.fire(victim, frame, budget);
		// a script must not keep a mob alive through /kill or the void
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
		if (canceled) event.setCanceled(true);
		else setAmount(event, frame.num(Triggers.HURT_AMOUNT.slot()));
	}

	private static void setAmount(LivingIncomingDamageEvent event, double amount) {
		event.setAmount((float) Math.max(0, amount));
	}

	private static void damaged(LivingDamageEvent.Post event) {
		LivingEntity victim = event.getEntity();
		DamageSource source = event.getSource();
		if (source.getEntity() instanceof LivingEntity attacker && attacker != victim) {
			long now = victim.level().getGameTime();
			((Combatant) victim).ucm$setFoughtAt(now);
			((Combatant) attacker).ucm$setFoughtAt(now);
			// snowballs and the like do no damage
			if (event.getOriginalDamage() > event.getBlockedDamage() && !source.is(DamageTypes.THORNS)) Combo.hit(attacker);
		}
		Frame frame = Triggers.ENTITY_DAMAGED.frame(victim);
		if (frame == null) return;
		frame.obj(Triggers.DAMAGED_ATTACKER.slot(), source.getEntity());
		frame.obj(Triggers.DAMAGED_DIRECT.slot(), source.getDirectEntity());
		frame.obj(Triggers.DAMAGED_SOURCE.slot(), source.typeHolder().getRegisteredName());
		frame.num(Triggers.DAMAGED_AMOUNT.slot(), event.getNewDamage());
		frame.num(Triggers.DAMAGED_INCOMING.slot(), event.getOriginalDamage());
		Triggers.ENTITY_DAMAGED.fire(victim, frame, UCMConfig.STEP_BUDGET.getAsInt());
	}

	private static void death(LivingDeathEvent event) {
		LivingEntity dying = event.getEntity();
		if (dying.level().isClientSide) return;
		Animator.died(dying);
		HeldEffects.stopAll(dying);
		States.died(dying);
		Frame frame = Triggers.ENTITY_DEATH.frame(dying);
		if (frame == null) return;
		frame.obj(Triggers.DEATH_KILLER.slot(), event.getSource().getEntity());
		frame.obj(Triggers.DEATH_SOURCE.slot(), event.getSource().typeHolder().getRegisteredName());
		Triggers.ENTITY_DEATH.fire(dying, frame, UCMConfig.STEP_BUDGET.getAsInt());
	}

	private static void changeTarget(LivingChangeTargetEvent event) {
		if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide) return;
		Frame frame = Triggers.TARGET_CHANGE.frame(mob);
		if (frame == null) return;
		int slot = Triggers.NEW_TARGET.slot();
		frame.obj(slot, event.getNewAboutToBeSetTarget());
		frame.obj(Triggers.OLD_TARGET.slot(), mob.getTarget());
		if (Triggers.TARGET_CHANGE.fire(mob, frame, UCMConfig.STEP_BUDGET.getAsInt())) event.setCanceled(true);
		else event.setNewAboutToBeSetTarget((LivingEntity) frame.obj(slot));
	}

	private static void useItem(PlayerInteractEvent.RightClickItem event) {
		Player player = event.getEntity();
		if (player.level().isClientSide) return;
		Frame frame = Triggers.ITEM_USE.frame(player);
		if (frame == null) return;
		Item item = event.getItemStack().getItem();
		frame.obj(Triggers.USE_STACK.slot(), event.getItemStack());
		frame.obj(Triggers.USE_HAND.slot(), event.getHand() == InteractionHand.MAIN_HAND ? "main" : "off");
		if (!Triggers.ITEM_USE.fire(player, frame, UCMConfig.STEP_BUDGET.getAsInt())) return;
		event.setCanceled(true);
		if (!(player instanceof ServerPlayer online)) return;
		// the client already started the use on its own, a forced flag update makes it stop
		SynchedEntityData data = online.getEntityData();
		data.set(LivingEntityAccessor.ucm$flags(), data.get(LivingEntityAccessor.ucm$flags()), true);
		online.inventoryMenu.sendAllDataToRemote();
		// pearls and horns start a cooldown in the client's own use
		if (!online.getCooldowns().isOnCooldown(item)) online.connection.send(new ClientboundCooldownPacket(item, 0));
	}

	private ScriptEvents() {
	}
}
