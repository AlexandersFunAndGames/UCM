package com.alexander.ucm.event;

import com.alexander.ucm.Constants;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ValueType;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.function.BiConsumer;

public final class Triggers {
	public static final ResourceKey<Registry<Trigger>> KEY = ResourceKey.createRegistryKey(Constants.id("trigger"));
	public static final Registry<Trigger> REGISTRY = PlatformHelper.getInstance().createRegistry(KEY);

	public static final Trigger ENTITY_TICK = new Trigger(ValueType.LIVING);
	public static final Trigger ENTITY_JOIN = new Trigger(ValueType.ENTITY);
	public static final Trigger ENTITY_SPAWN = new Trigger(ValueType.LIVING);
	public static final Trigger DATA_SET = new Trigger(ValueType.ENTITY, "had_before");
	public static final Trigger DATA_REMOVED = new Trigger(ValueType.ENTITY, "expired");
	public static final Trigger WORLD_DATA_SET = new Trigger(ValueType.WORLD, "had_before");
	public static final Trigger WORLD_DATA_REMOVED = new Trigger(ValueType.WORLD, "expired");

	public static final Trigger ENTITY_HURT = Trigger.cancellable(ValueType.LIVING);
	public static final Trigger.Var HURT_ATTACKER = ENTITY_HURT.input("attacker", ValueType.ENTITY);
	public static final Trigger.Var HURT_DIRECT = ENTITY_HURT.input("direct", ValueType.ENTITY);
	public static final Trigger.Var HURT_SOURCE = ENTITY_HURT.input("source", ValueType.STRING);
	public static final Trigger.Var HURT_AMOUNT = ENTITY_HURT.output("amount", ValueType.NUMBER);

	public static final Trigger ENTITY_DAMAGED = new Trigger(ValueType.LIVING);
	public static final Trigger.Var DAMAGED_ATTACKER = ENTITY_DAMAGED.input("attacker", ValueType.ENTITY);
	public static final Trigger.Var DAMAGED_DIRECT = ENTITY_DAMAGED.input("direct", ValueType.ENTITY);
	public static final Trigger.Var DAMAGED_SOURCE = ENTITY_DAMAGED.input("source", ValueType.STRING);
	public static final Trigger.Var DAMAGED_AMOUNT = ENTITY_DAMAGED.input("amount", ValueType.NUMBER);
	public static final Trigger.Var DAMAGED_INCOMING = ENTITY_DAMAGED.input("incoming", ValueType.NUMBER);

	public static final Trigger ENTITY_ATTACK = Trigger.cancellable(ValueType.LIVING);
	public static final Trigger.Var ATTACK_TARGET = ENTITY_ATTACK.input("target", ValueType.LIVING);
	public static final Trigger.Var ATTACK_DIRECT = ENTITY_ATTACK.input("direct", ValueType.ENTITY);
	public static final Trigger.Var ATTACK_SOURCE = ENTITY_ATTACK.input("source", ValueType.STRING);
	public static final Trigger.Var ATTACK_AMOUNT = ENTITY_ATTACK.output("amount", ValueType.NUMBER);

	public static final Trigger ENTITY_DEATH = new Trigger(ValueType.LIVING);
	public static final Trigger.Var DEATH_KILLER = ENTITY_DEATH.input("killer", ValueType.ENTITY);
	public static final Trigger.Var DEATH_SOURCE = ENTITY_DEATH.input("source", ValueType.STRING);

	public static final Trigger TARGET_CHANGE = Trigger.cancellable(ValueType.MOB);
	public static final Trigger.Var NEW_TARGET = TARGET_CHANGE.output("new_target", ValueType.LIVING);
	public static final Trigger.Var OLD_TARGET = TARGET_CHANGE.input("old_target", ValueType.LIVING);

	public static final Trigger ITEM_USE = Trigger.cancellable(ValueType.PLAYER);
	public static final Trigger.Var USE_STACK = ITEM_USE.input("stack", ValueType.ITEM_STACK);
	public static final Trigger.Var USE_HAND = ITEM_USE.input("hand", ValueType.STRING);

	public static final Trigger ITEM_USE_TICK = new Trigger(ValueType.LIVING);
	public static final Trigger.Var TICK_STACK = ITEM_USE_TICK.input("stack", ValueType.ITEM_STACK);
	public static final Trigger.Var TICK_TICKS = ITEM_USE_TICK.input("ticks", ValueType.NUMBER);

	public static final Trigger ITEM_RELEASE = Trigger.cancellable(ValueType.LIVING);
	public static final Trigger.Var RELEASE_STACK = ITEM_RELEASE.input("stack", ValueType.ITEM_STACK);
	public static final Trigger.Var RELEASE_TICKS = ITEM_RELEASE.input("ticks", ValueType.NUMBER);

	public static final Trigger PROJECTILE_SHOT = Trigger.cancellable(ValueType.LIVING);
	public static final Trigger.Var SHOT_PROJECTILE = PROJECTILE_SHOT.input("projectile", ValueType.ENTITY);
	public static final Trigger.Var SHOT_WEAPON = PROJECTILE_SHOT.input("weapon", ValueType.ITEM_STACK);

	public static final Trigger PROJECTILE_HIT = Trigger.cancellable(ValueType.LIVING);
	public static final Trigger.Var HIT_PROJECTILE = PROJECTILE_HIT.input("projectile", ValueType.ENTITY);
	public static final Trigger.Var HIT_TARGET = PROJECTILE_HIT.input("target", ValueType.ENTITY);
	public static final Trigger.Var HIT_AT = PROJECTILE_HIT.input("at", ValueType.VEC3);

	public static final Trigger COMBO_END = new Trigger(ValueType.LIVING);
	public static final Trigger.Var COMBO_HITS = COMBO_END.input("hits", ValueType.NUMBER);

	public static final Trigger STATE_START = Trigger.state(null);
	public static final Trigger STATE_END = Trigger.state("expired");

	public static final Trigger KEY_PRESSED = Trigger.packKey();
	public static final Trigger KEY_RELEASED = Trigger.packKey();

	public static void register(BiConsumer<ResourceLocation, Trigger> registry) {
		registry.accept(Constants.id("entity_tick"), ENTITY_TICK);
		registry.accept(Constants.id("entity_join"), ENTITY_JOIN);
		registry.accept(Constants.id("entity_spawn"), ENTITY_SPAWN);
		registry.accept(Constants.id("data_set"), DATA_SET);
		registry.accept(Constants.id("data_removed"), DATA_REMOVED);
		registry.accept(Constants.id("world_data_set"), WORLD_DATA_SET);
		registry.accept(Constants.id("world_data_removed"), WORLD_DATA_REMOVED);
		registry.accept(Constants.id("entity_hurt"), ENTITY_HURT);
		registry.accept(Constants.id("entity_damaged"), ENTITY_DAMAGED);
		registry.accept(Constants.id("entity_attack"), ENTITY_ATTACK);
		registry.accept(Constants.id("entity_death"), ENTITY_DEATH);
		registry.accept(Constants.id("target_change"), TARGET_CHANGE);
		registry.accept(Constants.id("item_use"), ITEM_USE);
		registry.accept(Constants.id("item_use_tick"), ITEM_USE_TICK);
		registry.accept(Constants.id("item_release"), ITEM_RELEASE);
		registry.accept(Constants.id("projectile_shot"), PROJECTILE_SHOT);
		registry.accept(Constants.id("projectile_hit"), PROJECTILE_HIT);
		registry.accept(Constants.id("combo_end"), COMBO_END);
		registry.accept(Constants.id("state_start"), STATE_START);
		registry.accept(Constants.id("state_end"), STATE_END);
		registry.accept(Constants.id("key_pressed"), KEY_PRESSED);
		registry.accept(Constants.id("key_released"), KEY_RELEASED);
	}

	private Triggers() {
	}
}
