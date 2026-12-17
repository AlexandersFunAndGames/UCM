package com.alexander.ucm.script.node;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.mixin.MobAccessor;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.store.Behavior;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.LIVING;
import static com.alexander.ucm.script.ValueType.MOB;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.PLAYER;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.TEXT;
import static com.alexander.ucm.script.ValueType.VEC3;

final class Entities {
	private static final double MAX_MOTION = 10;

	static void register(BiConsumer<String, NodeType> r) {
		r.accept("reset", NodeType.action().id("property").in("of", ENTITY).build(Entities::reset));
		r.accept("as_living", NodeType.value(LIVING).in("entity", ENTITY).build(a -> {
			ValueNode<?> entity = a.value("entity");
			return (ValueNode<LivingEntity>) c -> entity.eval(c) instanceof LivingEntity living ? living : null;
		}));
		r.accept("as_mob", NodeType.value(MOB).in("entity", ENTITY).build(a -> {
			ValueNode<?> entity = a.value("entity");
			return (ValueNode<Mob>) c -> entity.eval(c) instanceof Mob mob ? mob : null;
		}));
		r.accept("as_player", NodeType.value(PLAYER).in("entity", ENTITY).build(a -> {
			ValueNode<?> entity = a.value("entity");
			return (ValueNode<Player>) c -> entity.eval(c) instanceof Player player ? player : null;
		}));
	}

	static void properties(BiConsumer<String, Property> p) {
		p.accept("position", Property.of(ENTITY, VEC3, Entity::position, null));
		p.accept("motion", Property.of(ENTITY, VEC3, Entity::getDeltaMovement, Entities::setMotion).limit(MAX_MOTION));
		p.accept("motion_x", Property.number(ENTITY, (Entity e) -> e.getDeltaMovement().x, (Entity e, double x) -> setMotion(e, e.getDeltaMovement().with(Direction.Axis.X, x))).limit(MAX_MOTION));
		p.accept("motion_y", Property.number(ENTITY, (Entity e) -> e.getDeltaMovement().y, (Entity e, double y) -> setMotion(e, e.getDeltaMovement().with(Direction.Axis.Y, y))).limit(MAX_MOTION));
		p.accept("motion_z", Property.number(ENTITY, (Entity e) -> e.getDeltaMovement().z, (Entity e, double z) -> setMotion(e, e.getDeltaMovement().with(Direction.Axis.Z, z))).limit(MAX_MOTION));
		p.accept("on_ground", Property.bool(ENTITY, Entity::onGround, null));
		p.accept("no_gravity", Property.bool(ENTITY, Entity::isNoGravity, Entity::setNoGravity));
		p.accept("is_baby", Property.bool(LIVING, LivingEntity::isBaby, null));
		p.accept("health", Property.number(LIVING, LivingEntity::getHealth, (LivingEntity e, double health) -> e.setHealth((float) health)));
		p.accept("max_health", Property.number(LIVING, LivingEntity::getMaxHealth, null));
		p.accept("no_ai", Property.bool(MOB, Mob::isNoAi, Mob::setNoAi));
		p.accept("absorption", Property.number(LIVING, LivingEntity::getAbsorptionAmount, (LivingEntity e, double amount) -> e.setAbsorptionAmount((float) amount)));
		p.accept("armor", Property.number(LIVING, LivingEntity::getArmorValue, null));
		p.accept("is_blocking", Property.bool(LIVING, LivingEntity::isBlocking, null));
		p.accept("is_using_item", Property.bool(LIVING, LivingEntity::isUsingItem, null));
		p.accept("target", Property.of(MOB, LIVING, Mob::getTarget, Entities::setTarget));
		p.accept("persistent", Property.bool(MOB, Mob::isPersistenceRequired, (Mob e, Boolean persistent) -> ((MobAccessor) e).ucm$setPersistenceRequired(persistent)));
		p.accept("aggressive", Property.bool(MOB, Mob::isAggressive, null));
		p.accept("food", Property.number(PLAYER, (Player e) -> e.getFoodData().getFoodLevel(), (Player e, double food) -> e.getFoodData().setFoodLevel(Mth.clamp((int) food, 0, 20))));
		p.accept("saturation", Property.number(PLAYER, (Player e) -> e.getFoodData().getSaturationLevel(), (Player e, double saturation) -> e.getFoodData().setSaturation((float) Mth.clamp(saturation, 0, e.getFoodData().getFoodLevel()))));
		p.accept("xp_level", Property.number(PLAYER, (Player e) -> e.experienceLevel, (Player e, double level) -> e.giveExperienceLevels(Math.max(0, (int) level) - e.experienceLevel)));
		p.accept("is_creative", Property.bool(PLAYER, Player::isCreative, null));
		p.accept("is_spectator", Property.bool(PLAYER, Player::isSpectator, null));
		p.accept("type", Property.of(ENTITY, STRING, (Entity e) -> BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(), null));
		p.accept("uuid", Property.of(ENTITY, STRING, Entity::getStringUUID, null));
		p.accept("name", Property.of(ENTITY, TEXT, Entity::getName, null));
		p.accept("custom_name", Property.of(ENTITY, TEXT, Entity::getCustomName, Entity::setCustomName));
		p.accept("eye_position", Property.of(ENTITY, VEC3, (Entity e) -> e.getEyePosition(), null));
		p.accept("look", Property.of(ENTITY, VEC3, Entity::getLookAngle, null));
		p.accept("yaw", Property.number(ENTITY, Entity::getYRot, (Entity e, double yaw) -> {
			float y = (float) Mth.wrapDegrees(yaw);
			if (e instanceof ServerPlayer player) {
				player.connection.teleport(player.getX(), player.getY(), player.getZ(), y, player.getXRot());
				return;
			}
			e.setYRot(y);
			e.setYHeadRot(y);
			e.setYBodyRot(y);
		}));
		p.accept("pitch", Property.number(ENTITY, Entity::getXRot, (Entity e, double pitch) -> {
			float x = (float) Mth.clamp(pitch, -90, 90);
			if (e instanceof ServerPlayer player) player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), x);
			else e.setXRot(x);
		}));
		p.accept("age", Property.number(ENTITY, (Entity e) -> e.tickCount, null));
		p.accept("air", Property.number(ENTITY, Entity::getAirSupply, (Entity e, double air) -> e.setAirSupply((int) air)));
		p.accept("fire_time", Property.number(ENTITY, (Entity e) -> Math.max(0, e.getRemainingFireTicks()) / 20.0, (Entity e, double seconds) -> e.setRemainingFireTicks(Math.max(0, (int) (seconds * 20)))));
		p.accept("frozen_time", Property.number(ENTITY, Entity::getTicksFrozen, (Entity e, double ticks) -> e.setTicksFrozen(Math.max(0, (int) ticks))));
		p.accept("fall_distance", Property.number(ENTITY, (Entity e) -> e.fallDistance, (Entity e, double distance) -> e.fallDistance = (float) Math.max(0, distance)));
		p.accept("is_alive", Property.bool(ENTITY, Entity::isAlive, null));
		p.accept("is_on_fire", Property.bool(ENTITY, Entity::isOnFire, null));
		p.accept("is_in_water", Property.bool(ENTITY, Entity::isInWater, null));
		p.accept("is_in_lava", Property.bool(ENTITY, Entity::isInLava, null));
		p.accept("is_sprinting", Property.bool(ENTITY, Entity::isSprinting, null));
		p.accept("is_sneaking", Property.bool(ENTITY, Entity::isShiftKeyDown, null));
		p.accept("invisible", Property.bool(ENTITY, Entity::isInvisible, Entity::setInvisible));
		p.accept("glowing", Property.bool(ENTITY, Entity::hasGlowingTag, Entity::setGlowingTag));
		p.accept("silent", Property.bool(ENTITY, Entity::isSilent, Entity::setSilent));
		p.accept("invulnerable", Property.bool(ENTITY, Entity::isInvulnerable, Entity::setInvulnerable));
		p.accept("vehicle", Property.of(ENTITY, ENTITY, Entity::getVehicle, null));
		p.accept("level", Property.of(ENTITY, LEVEL, Entity::level, null));
		for (Behavior behavior : Behavior.values()) p.accept(behavior.id(), override(behavior));
	}

	private static Property override(Behavior b) {
		if (b.type() == BOOLEAN) return Property.bool(b.owner(), (Entity e) -> (Boolean) b.get(e), b::set);
		if (b.type() == NUMBER) return Property.number(b.owner(), (Entity e) -> (Double) b.get(e), b::set).limit(b.limit());
		return Property.of(b.owner(), STRING, (Entity e) -> b.nameOf(b.get(e)), (Entity e, String name) -> b.set(e, b.named(name)))
			.names(b.names());
	}

	// wardens and piglins read their target from the brain
	private static void setTarget(Mob mob, @Nullable LivingEntity target) {
		mob.setTarget(target);
		Brain<?> brain = mob.getBrain();
		if (!brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) return;
		LivingEntity stored = ((MobAccessor) mob).ucm$getTarget();
		brain.setMemory(MemoryModuleType.ATTACK_TARGET, stored);
		if (stored != null) brain.eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
	}

	private static void setMotion(Entity e, Vec3 motion) {
		e.setDeltaMovement(motion);
		// players only get their motion synced when this is set
		e.hurtMarked = true;
	}

	private static ActionNode reset(Args a) {
		ResourceLocation id = a.id("property");
		Behavior behavior = Arrays.stream(Behavior.values()).filter(b -> Constants.id(b.id()).equals(id)).findFirst()
			.orElseThrow(() -> a.error(a.name("property") + " isn't an override, so it can't be reset"));
		ValueNode<?> of = a.value("of", behavior.owner());
		Where where = a.where();
		return c -> {
			Entity e = (Entity) of.eval(c);
			if (e == null) throw new ScriptException("tried to reset a property of nothing", where);
			behavior.reset(e);
		};
	}
}
