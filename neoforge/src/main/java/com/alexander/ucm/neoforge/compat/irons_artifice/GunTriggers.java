package com.alexander.ucm.neoforge.compat.irons_artifice;

import com.alexander.ucm.Constants;
import com.alexander.ucm.attack.AttackBlockers;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.move.GunLooks;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.neoforge.UCMConfig;
import com.alexander.ucm.script.Frame;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.state.StateFile;
import com.alexander.ucm.state.States;
import io.redspace.irons_artifice.api.GunAboutToShootEvent;
import io.redspace.irons_artifice.api.GunShootEvent;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.ReloadState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

public final class GunTriggers {
	public static final Trigger GUN_SHOT = new Trigger(ValueType.LIVING);
	public static final Trigger.Var SHOT_GUN = GUN_SHOT.input("gun", ValueType.ITEM_STACK);

	public static final Trigger GUN_RELOAD = new Trigger(ValueType.LIVING);
	public static final Trigger.Var RELOAD_GUN = GUN_RELOAD.input("gun", ValueType.ITEM_STACK);
	public static final Trigger.Var RELOAD_LENGTH = GUN_RELOAD.input("length", ValueType.NUMBER);
	public static final Trigger.Var RELOAD_ROUNDS = GUN_RELOAD.input("rounds", ValueType.NUMBER);

	public static final Trigger GUN_RELOAD_END = new Trigger(ValueType.LIVING);
	public static final Trigger.Var END_GUN = GUN_RELOAD_END.input("gun", ValueType.ITEM_STACK);
	public static final Trigger.Var END_FINISHED = GUN_RELOAD_END.input("finished", ValueType.BOOLEAN);

	// only entities that are reloading right now
	private static final Map<LivingEntity, Reload> RELOADS = new HashMap<>();

	// dropping a gun empties its stack, so keep a copy for the script
	private record Reload(ItemStack gun, ItemStack copy, ReloadState state) {
	}

	public static void listen() {
		// left click fires the gun
		AttackBlockers.addButtonOwner(player -> player.getMainHandItem().getItem() instanceof GunItem);
		// fires on the client too, so there's no recoil either
		NeoForge.EVENT_BUS.addListener(GunAboutToShootEvent.class, event -> {
			if (Hits.stunned(event.getEntity()) || States.prevents(event.getEntity(), StateFile.Prevents.ATTACK)) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingEquipmentChangeEvent.class, GunBodies::changed);
		NeoForge.EVENT_BUS.addListener(GunShootEvent.Post.class, GunTriggers::shot);
		// after Artifice finished the reload, or a shot in between would hide the new rounds
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EntityTickEvent.Post.class, GunTriggers::watch);
		NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> RELOADS.clear());
		NeoForge.EVENT_BUS.addListener(EntityLeaveLevelEvent.class, event -> {
			// players stay the same entity in another dimension
			boolean moves = event.getEntity() instanceof ServerPlayer && event.getEntity().getRemovalReason() == Entity.RemovalReason.CHANGED_DIMENSION;
			if (!event.getLevel().isClientSide && !moves) RELOADS.remove(event.getEntity());
		});
	}

	public static void register(BiConsumer<ResourceLocation, Trigger> registry) {
		registry.accept(Constants.id("gun_shot"), GUN_SHOT);
		registry.accept(Constants.id("gun_reload"), GUN_RELOAD);
		registry.accept(Constants.id("gun_reload_end"), GUN_RELOAD_END);
	}

	private static void shot(GunShootEvent.Post event) {
		LivingEntity shooter = event.getEntity();
		int rounds = GunItem.getMagazine(shooter.getMainHandItem()).count();
		GunBodies.play(shooter, shooter.getMainHandItem(), rounds == 0 ? GunLooks.Moment.LAST_SHOT : GunLooks.Moment.FIRE);
		Frame frame = GUN_SHOT.frame(shooter);
		if (frame == null) return;
		frame.obj(SHOT_GUN.slot(), shooter.getMainHandItem());
		GUN_SHOT.fire(shooter, frame, UCMConfig.STEP_BUDGET.getAsInt());
	}

	// reloads have no events
	private static void watch(EntityTickEvent.Post event) {
		if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide) return;
		ItemStack held = entity.getMainHandItem();
		ReloadState state = held.getItem() instanceof GunItem ? ReloadState.get(held) : null;
		Reload last = RELOADS.get(entity);
		boolean same = last != null && state != null && last.gun == held && state.progress() >= last.state.progress();
		if (same) {
			RELOADS.put(entity, new Reload(held, last.copy, state));
			return;
		}
		if (state != null) RELOADS.put(entity, new Reload(held, held.copy(), state));
		else if (last != null) RELOADS.remove(entity);
		if (last != null) end(entity, last);
		if (state != null) start(entity, held, state);
	}

	private static void start(LivingEntity entity, ItemStack gun, ReloadState state) {
		double length = state.durationTicks() * (1 - state.percent(0)) / 20.0;
		// one that goes on starts over at the same pace, the end of the reload stops it
		GunBodies.play(entity, gun, GunItem.getMagazine(gun).count() == 0 ? GunLooks.Moment.RELOAD_EMPTY : GunLooks.Moment.RELOAD,
			state.durationTicks() / 20.0);
		Frame frame = GUN_RELOAD.frame(entity);
		if (frame == null) return;
		frame.obj(RELOAD_GUN.slot(), gun);
		frame.num(RELOAD_LENGTH.slot(), length);
		frame.num(RELOAD_ROUNDS.slot(), state.roundsToLoad());
		GUN_RELOAD.fire(entity, frame, UCMConfig.STEP_BUDGET.getAsInt());
	}

	private static void end(LivingEntity entity, Reload last) {
		GunBodies.stop(entity, last.copy, GunLooks.Moment::reload);
		Frame frame = GUN_RELOAD_END.frame(entity);
		if (frame == null) return;
		boolean finished = !last.gun.isEmpty() && GunItem.getMagazine(last.gun).count() > GunItem.getMagazine(last.copy).count();
		frame.obj(END_GUN.slot(), last.gun.isEmpty() ? last.copy : last.gun);
		frame.num(END_FINISHED.slot(), finished ? 1 : 0);
		GUN_RELOAD_END.fire(entity, frame, UCMConfig.STEP_BUDGET.getAsInt());
	}

	private GunTriggers() {
	}
}
