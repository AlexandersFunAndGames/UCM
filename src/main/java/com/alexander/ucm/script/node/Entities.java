package com.alexander.ucm.script.node;

import com.alexander.ucm.Constants;
import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.input.HeldKeys;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.mixin.AbstractArrowAccessor;
import com.alexander.ucm.mixin.MobAccessor;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.script.compile.CompileException;
import com.alexander.ucm.store.Behavior;
import com.google.common.collect.ImmutableMap;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.ENTITY_ID;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.LIVING;
import static com.alexander.ucm.script.ValueType.MOB;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.PLAYER;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.TEXT;
import static com.alexander.ucm.script.ValueType.VEC3;

public final class Entities {
	public static final Map<String, Class<?>> KINDS = ImmutableMap.<String, Class<?>>builder()
		.put("entity", Entity.class)
		.put("living", LivingEntity.class)
		.put("mob", Mob.class)
		.put("monster", Monster.class)
		// slimes, ghasts and hoglins don't extend Monster
		.put("enemy", Enemy.class)
		.put("neutral", NeutralMob.class)
		.put("animal", Animal.class)
		.put("water_animal", WaterAnimal.class)
		.put("tamable", TamableAnimal.class)
		.put("villager", AbstractVillager.class)
		.put("raider", Raider.class)
		.put("player", Player.class)
		.put("projectile", Projectile.class)
		.put("item_entity", ItemEntity.class)
		.put("vehicle", VehicleEntity.class)
		.build();

	// vanilla drops motion above this when it loads nbt
	private static final double MAX_MOTION = 10;

	private static final double MAX_RADIUS = 128;

	static void register(BiConsumer<String, NodeType> r) {
		r.accept("nearby", NodeType.value(ValueType.list(LIVING)).in("at", ANY).in("radius", NUMBER).optional("level", LEVEL)
			.optional("filter", STRING).optional("exclude", ENTITY)
			.optional("where", BOOLEAN).sees("where").local("entity", LIVING)
			.in("max", NUMBER, 64).build(Entities::nearby));
		r.accept("nearest_player", NodeType.value(PLAYER).in("at", ANY).in("radius", NUMBER, 64).optional("level", LEVEL)
			.optional("exclude", ENTITY).build(Entities::nearestPlayer));
		r.accept("spawn", NodeType.value(ENTITY).id("entity", IdKind.ENTITY).in("level", LEVEL).in("at", VEC3).side(Side.SERVER).acts().build(Entities::spawn));
		r.accept("shoot", NodeType.value(ENTITY).id("projectile", IdKind.ENTITY).in("by", LIVING).optional("from", VEC3).optional("direction", VEC3)
			.in("speed", NUMBER, 3).in("spread", NUMBER, 0).optional("damage", NUMBER).side(Side.SERVER).acts().build(Entities::shoot));
		r.accept("entity_by_uuid", NodeType.value(ENTITY).in("level", LEVEL).in("uuid", ENTITY_ID).side(Side.SERVER).build(Entities::byUuid));
		r.accept("holding", NodeType.value(BOOLEAN).in("of", LIVING).in("item", IdKind.ITEM).optional("hand", IdKind.HOLDING_HAND).build(Entities::holding));
		r.accept("is_a", NodeType.value(BOOLEAN).in("of", ANY).in("kind", IdKind.ENTITY_KINDS).build(Entities::isA));
		// the input can't be called type, that key names the node
		r.accept("is_type", NodeType.value(BOOLEAN).in("of", ENTITY).in("entity_type", IdKind.ENTITIES).build(Entities::isType));
		r.accept("material_of", NodeType.value(STRING).in("of", ENTITY).build(a -> {
			ValueNode<?> of = a.value("of");
			Where where = a.where("of");
			return (ValueNode<String>) c -> {
				Entity e = (Entity) of.eval(c);
				if (e == null) throw new ScriptException("\"of\" is empty", where);
				ResourceLocation material = Materials.of(e.getType());
				return material == null ? "" : material.toString();
			};
		}));
		r.accept("key_down", NodeType.value(BOOLEAN).id("key", IdKind.KEY).in("of", PLAYER).side(Side.SERVER).build(a -> {
			ResourceLocation key = a.packKey("key");
			ValueNode<?> of = a.value("of");
			return (BoolNode) c -> of.eval(c) instanceof Player player && HeldKeys.held(player, key);
		}));
		r.accept("reset", NodeType.action().id("property", IdKind.PROPERTY).in("of", ENTITY).build(Entities::reset));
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
		p.accept("motion_x", Property.number(ENTITY, (Entity e) -> e.getDeltaMovement().x,
			(Entity e, double x) -> setMotion(e, e.getDeltaMovement().with(Direction.Axis.X, x))).limit(MAX_MOTION));
		p.accept("motion_y", Property.number(ENTITY, (Entity e) -> e.getDeltaMovement().y,
			(Entity e, double y) -> setMotion(e, e.getDeltaMovement().with(Direction.Axis.Y, y))).limit(MAX_MOTION));
		p.accept("motion_z", Property.number(ENTITY, (Entity e) -> e.getDeltaMovement().z,
			(Entity e, double z) -> setMotion(e, e.getDeltaMovement().with(Direction.Axis.Z, z))).limit(MAX_MOTION));
		p.accept("forward_speed", Property.number(ENTITY, (Entity e) -> {
			Vec3 moved = moved(e);
			float yaw = headYaw(e);
			return moved.z * Mth.cos(yaw) - moved.x * Mth.sin(yaw);
		}, null));
		p.accept("sideways_speed", Property.number(ENTITY, (Entity e) -> {
			Vec3 moved = moved(e);
			float yaw = headYaw(e);
			return -moved.x * Mth.cos(yaw) - moved.z * Mth.sin(yaw);
		}, null));
		p.accept("on_ground", Property.bool(ENTITY, Entity::onGround, null));
		p.accept("no_gravity", Property.bool(ENTITY, Entity::isNoGravity, Entity::setNoGravity));
		p.accept("is_baby", Property.bool(LIVING, LivingEntity::isBaby, null));
		p.accept("health", Property.number(LIVING, LivingEntity::getHealth, Entities::setHealth));
		p.accept("max_health", Property.number(LIVING, LivingEntity::getMaxHealth, null));
		p.accept("reach", Property.number(LIVING, (LivingEntity e) ->
			Hits.reach(e, PlatformHelper.getInstance().moves(e).weapon(e), InteractionHand.MAIN_HAND), null));
		p.accept("no_ai", Property.bool(MOB, Mob::isNoAi, Mob::setNoAi));
		p.accept("absorption", Property.number(LIVING, LivingEntity::getAbsorptionAmount, (LivingEntity e, double amount) -> e.setAbsorptionAmount((float) amount)));
		p.accept("armor", Property.number(LIVING, LivingEntity::getArmorValue, null));
		p.accept("is_blocking", Property.bool(LIVING, LivingEntity::isBlocking, null));
		p.accept("is_using_item", Property.bool(LIVING, LivingEntity::isUsingItem, null));
		p.accept("use_ticks", Property.number(LIVING, LivingEntity::getTicksUsingItem, null));
		p.accept("arrow_damage", Property.number(ENTITY, (Entity e) -> e instanceof AbstractArrow arrow ? arrow.getBaseDamage() : 0,
			(Entity e, double damage) -> ((AbstractArrow) e).setBaseDamage(Math.max(0, damage))).refuses(Entities::onlyArrows));
		p.accept("pierce", Property.number(ENTITY, (Entity e) -> e instanceof AbstractArrow arrow ? arrow.getPierceLevel() : 0,
			(Entity e, double pierce) -> ((AbstractArrowAccessor) e).ucm$setPierceLevel((byte) Mth.clamp((int) pierce, 0, Byte.MAX_VALUE)))
			.refuses(Entities::onlyArrows));
		p.accept("critical", Property.bool(ENTITY, (Entity e) -> e instanceof AbstractArrow arrow && arrow.isCritArrow(),
			(Entity e, Boolean critical) -> ((AbstractArrow) e).setCritArrow(critical)).refuses(Entities::onlyArrows));
		p.accept("shooter", Property.of(ENTITY, ENTITY, (Entity e) -> e instanceof Projectile projectile ? projectile.getOwner() : null, null));
		p.accept("target", Property.of(MOB, LIVING, Mob::getTarget, Entities::setTarget));
		p.accept("persistent", Property.bool(MOB, Mob::isPersistenceRequired,
			(Mob e, Boolean persistent) -> ((MobAccessor) e).ucm$setPersistenceRequired(persistent)));
		p.accept("aggressive", Property.bool(MOB, Mob::isAggressive, null));
		p.accept("food", Property.number(PLAYER, (Player e) -> e.getFoodData().getFoodLevel(),
			(Player e, double food) -> e.getFoodData().setFoodLevel(Mth.clamp((int) food, 0, 20))));
		p.accept("saturation", Property.number(PLAYER, (Player e) -> e.getFoodData().getSaturationLevel(),
			(Player e, double saturation) -> e.getFoodData().setSaturation((float) Mth.clamp(saturation, 0, e.getFoodData().getFoodLevel()))));
		p.accept("xp_level", Property.number(PLAYER, (Player e) -> e.experienceLevel,
			(Player e, double level) -> e.giveExperienceLevels(Math.max(0, (int) level) - e.experienceLevel)));
		p.accept("is_creative", Property.bool(PLAYER, Player::isCreative, null));
		p.accept("is_spectator", Property.bool(PLAYER, Player::isSpectator, null));
		p.accept("type", Property.of(ENTITY, STRING, (Entity e) -> BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(), null));
		p.accept("uuid", Property.of(ENTITY, ENTITY_ID, Entity::getUUID, null));
		p.accept("name", Property.of(ENTITY, TEXT, Entity::getName, null));
		p.accept("custom_name", Property.of(ENTITY, TEXT, Entity::getCustomName, Entity::setCustomName));
		p.accept("eye_position", Property.of(ENTITY, VEC3, (Entity e) -> e.getEyePosition(), null));
		p.accept("look", Property.of(ENTITY, VEC3, Entity::getLookAngle, null));
		p.accept("yaw", Property.number(ENTITY, Entity::getYRot, (Entity e, double yaw) -> {
			float y = (float) Mth.wrapDegrees(yaw);
			// players control their own rotation, teleport to sync it
			if (e instanceof ServerPlayer player) {
				turn(player, y, player.getXRot());
				return;
			}
			e.setYRot(y);
			e.setYHeadRot(y);
			e.setYBodyRot(y);
		}));
		p.accept("pitch", Property.number(ENTITY, Entity::getXRot, (Entity e, double pitch) -> {
			float x = (float) Mth.clamp(pitch, -90, 90);
			if (e instanceof ServerPlayer player) turn(player, player.getYRot(), x);
			else e.setXRot(x);
		}));
		p.accept("age", Property.number(ENTITY, (Entity e) -> e.tickCount, null));
		p.accept("air", Property.number(ENTITY, Entity::getAirSupply, (Entity e, double air) -> e.setAirSupply((int) air)));
		p.accept("fire_time", Property.number(ENTITY, (Entity e) -> Math.max(0, e.getRemainingFireTicks()) / 20.0,
			(Entity e, double seconds) -> e.setRemainingFireTicks(Math.max(0, (int) (seconds * 20)))));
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

	@Nullable
	private static String onlyArrows(Entity e, Object value) {
		return e instanceof AbstractArrow ? null : "only arrows have that";
	}

	// the client only knows the real movement from how far it got
	private static Vec3 moved(Entity e) {
		return e.level().isClientSide ? new Vec3(e.getX() - e.xo, 0, e.getZ() - e.zo) : e.getKnownMovement();
	}

	private static float headYaw(Entity e) {
		return (e instanceof LivingEntity living ? living.getYHeadRot() : e.getYRot()) * Mth.DEG_TO_RAD;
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
		// read it back, the change target event can block or swap it
		LivingEntity stored = ((MobAccessor) mob).ucm$getTarget();
		brain.setMemory(MemoryModuleType.ATTACK_TARGET, stored);
		// like StartAttacking, a stale timestamp makes the brain drop the target right away
		if (stored != null) brain.eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
	}

	private static void setHealth(LivingEntity e, double health) {
		float value = (float) health;
		boolean kills = value <= 0 && e.isAlive();
		e.setHealth(value);
		// setHealth alone skips death, a player then respawns with no items
		if (kills) e.die(e.damageSources().genericKill());
	}

	private static void turn(ServerPlayer player, float yaw, float pitch) {
		// a teleport would freeze the player until the client confirms it
		// stays a hair off straight up or down so the point keeps the yaw
		Vec3 look = Vec3.directionFromRotation(Mth.clamp(pitch, -89.9F, 89.9F), yaw);
		// far away, the client aims from its own eyes which may have moved
		player.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition().add(look.scale(1000)));
	}

	private static void setMotion(Entity e, Vec3 motion) {
		e.setDeltaMovement(motion);
		// players only get their motion synced when this is set
		e.hurtMarked = true;
	}

	private record Search(Level level, Vec3 center, double radius) {
		AABB box() {
			return new AABB(center, center).inflate(radius);
		}

		boolean reaches(Entity e) {
			return e.distanceToSqr(center) <= radius * radius;
		}
	}

	public static Function<Ctx, LivingEntity> living(Args a) {
		ValueNode<?> of = a.value("of");
		Where where = a.where("of");
		return c -> {
			LivingEntity entity = (LivingEntity) of.eval(c);
			if (entity == null) throw new ScriptException("there's no entity here", where);
			return entity;
		};
	}

	// the at, radius and level inputs of a search
	private static Function<Ctx, Search> search(Args a) {
		ValueNode<?> at = a.value("at");
		ValueType atType = a.type("at");
		boolean around = ENTITY.accepts(atType);
		if (!around && atType != VEC3) throw a.error("at", "needs an entity or a position, but this is " + atType.words());
		if (!around && !a.has("level")) throw a.error("level", "missing, searching around a position needs a level, like $level");
		ValueNode<?> level = around ? null : a.value("level");
		NumberNode radius = a.number("radius");
		Where where = a.where();
		return c -> {
			Object origin = at.eval(c);
			if (origin == null) throw new ScriptException("there's nothing to search around", where);
			double r = radius.eval(c);
			if (!(r >= 0)) throw new ScriptException("radius can't be " + r, where);
			Level l = origin instanceof Entity e ? e.level() : (Level) level.eval(c);
			Vec3 pos = origin instanceof Entity e ? e.position() : (Vec3) origin;
			return new Search(l, pos, Math.min(r, MAX_RADIUS));
		};
	}

	private static ValueNode<Entity> byUuid(Args a) {
		ValueNode<?> level = a.value("level"), uuid = a.nullable("uuid", ENTITY_ID);
		return c -> {
			ServerLevel l = (ServerLevel) level.eval(c);
			return uuid.eval(c) instanceof UUID id ? l.getEntity(id) : null;
		};
	}

	private static ValueNode<List<LivingEntity>> nearby(Args a) {
		Function<Ctx, Search> search = search(a);
		Predicate<Holder<EntityType<?>>> filter = a.has("filter") ? a.idOrTag("filter", BuiltInRegistries.ENTITY_TYPE) : type -> true;
		ValueNode<?> exclude = a.has("exclude") ? a.value("exclude") : null;
		NumberNode max = a.number("max");
		Where where = a.where();
		a.push();
		int slot = a.local("entity");
		BoolNode condition = a.has("where") ? a.bool("where") : null;
		a.pop();
		return c -> {
			Search s = search.apply(c);
			double count = max.eval(c);
			if (!(count >= 0)) throw new ScriptException("max can't be " + count, where);
			Object skip = exclude == null ? null : exclude.eval(c);
			List<LivingEntity> found = s.level().getEntitiesOfClass(LivingEntity.class, s.box(),
				e -> e != skip && e.isAlive() && !e.isSpectator() && s.reaches(e) && filter.test(e.getType().builtInRegistryHolder()));
			found.sort(Comparator.comparingDouble(e -> e.distanceToSqr(s.center())));
			if (condition != null) {
				List<LivingEntity> matching = new ArrayList<>();
				for (LivingEntity e : found) {
					if (matching.size() >= count) break;
					c.step(where);
					c.obj(slot, e);
					if (condition.eval(c)) matching.add(e);
				}
				return matching;
			}
			return found.size() > count ? found.subList(0, (int) count) : found;
		};
	}

	private static ValueNode<Player> nearestPlayer(Args a) {
		Function<Ctx, Search> search = search(a);
		ValueNode<?> exclude = a.has("exclude") ? a.value("exclude") : null;
		return c -> {
			Search s = search.apply(c);
			Object skip = exclude == null ? null : exclude.eval(c);
			Player nearest = null;
			for (Player player : s.level().players()) {
				if (player == skip || !player.isAlive() || player.isSpectator() || !s.reaches(player)) continue;
				if (nearest == null || player.distanceToSqr(s.center()) < nearest.distanceToSqr(s.center())) nearest = player;
			}
			return nearest;
		};
	}

	private static ValueNode<Entity> spawn(Args a) {
		ResourceLocation id = a.vanillaId("entity");
		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).filter(EntityType::canSummon)
			.orElseThrow(() -> a.error("entity", "'" + id + "' isn't an entity that can be summoned"));
		ValueNode<?> level = a.value("level"), at = a.value("at");
		Where where = a.where();
		Map<String, Where> wheres = a.wheres();
		return c -> {
			ServerLevel l = (ServerLevel) level.eval(c);
			Vec3 pos = Effects.finite("at", (Vec3) at.eval(c), wheres);
			if (!Level.isInSpawnableBounds(BlockPos.containing(pos))) throw new ScriptException("can't spawn outside the world, at " + pos, where);
			Entity e = type.create(l);
			if (e == null) throw new ScriptException(id + " is turned off in this world", where);
			e.moveTo(pos.x, pos.y, pos.z, e.getYRot(), e.getXRot());
			if (e instanceof Mob mob) PlatformHelper.getInstance().finalizeSpawn(mob, l);
			// spawn blocking mods can turn it down, that isn't a script error
			return l.tryAddFreshEntityWithPassengers(e) ? e : null;
		};
	}

	private static ValueNode<Entity> shoot(Args a) {
		ResourceLocation id = a.vanillaId("projectile");
		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).filter(EntityType::canSummon)
			.orElseThrow(() -> a.error("projectile", "'" + id + "' isn't an entity that can be summoned"));
		ValueNode<?> by = a.value("by");
		ValueNode<?> from = a.has("from") ? a.value("from") : null;
		ValueNode<?> direction = a.has("direction") ? a.value("direction") : null;
		NumberNode speed = a.number("speed"), spread = a.number("spread");
		NumberNode damage = a.has("damage") ? a.number("damage") : null;
		Where where = a.where();
		Map<String, Where> wheres = a.wheres();
		return c -> {
			LivingEntity shooter = (LivingEntity) by.eval(c);
			if (shooter == null) throw new ScriptException("\"by\" is empty", wheres.get("by"));
			// a bit under the eyes like vanilla arrows
			Vec3 pos = from == null ? shooter.getEyePosition().subtract(0, 0.1, 0) : Effects.finite("from", (Vec3) from.eval(c), wheres);
			if (!Level.isInSpawnableBounds(BlockPos.containing(pos))) throw new ScriptException("can't shoot from outside the world, at " + pos, where);
			Vec3 aim = direction == null ? shooter.getLookAngle() : Effects.finite("direction", (Vec3) direction.eval(c), wheres);
			double fast = speed.eval(c), wobble = spread.eval(c), hurt = damage == null ? 0 : damage.eval(c);
			if (!(fast >= 0 && fast <= MAX_MOTION)) throw new ScriptException("speed has to be from 0 to " + (int) MAX_MOTION + ", not " + fast, wheres.get("speed"));
			if (!(wobble >= 0 && Double.isFinite(wobble))) throw new ScriptException("spread can't be " + wobble, wheres.get("spread"));
			if (!(hurt >= 0 && Double.isFinite(hurt))) throw new ScriptException("damage can't be " + hurt, wheres.get("damage"));
			ServerLevel l = (ServerLevel) shooter.level();
			Entity e = type.create(l);
			if (e == null) throw new ScriptException(id + " is turned off in this world", where);
			if (!(e instanceof Projectile projectile)) throw new ScriptException(id + " isn't a projectile", where);
			projectile.moveTo(pos.x, pos.y, pos.z);
			projectile.setOwner(shooter);
			projectile.shoot(aim.x, aim.y, aim.z, (float) fast, (float) wobble);
			if (projectile instanceof AbstractArrow arrow) {
				// after setOwner, that lets players pick them up
				arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
				if (damage != null) arrow.setBaseDamage(hurt);
			}
			return l.addFreshEntity(projectile) ? projectile : null;
		};
	}

	private static BoolNode holding(Args a) {
		Where handWhere = a.where("hand");
		String hand = a.has("hand") ? a.literal("hand") : "main";
		if (!"main".equals(hand) && !"off".equals(hand) && !"either".equals(hand)) {
			throw new CompileException(handWhere, "expected \"main\", \"off\" or \"either\"");
		}
		boolean main = !hand.equals("off"), off = !hand.equals("main");
		Predicate<Holder<Item>> item = a.idOrTag("item", BuiltInRegistries.ITEM);
		ValueNode<?> of = a.value("of");
		return c -> of.eval(c) instanceof LivingEntity e
			&& (main && item.test(Hits.held(e, InteractionHand.MAIN_HAND).getItemHolder())
				|| off && item.test(Hits.held(e, InteractionHand.OFF_HAND).getItemHolder()));
	}

	private static BoolNode isA(Args a) {
		String name = a.literal("kind");
		if (name == null) throw a.error("kind", "expected a fixed kind or a class name, not a block or variable");
		Class<?> kind = KINDS.containsKey(name) ? KINDS.get(name) : classNamed(a, name);
		ValueNode<?> of = a.value("of");
		return c -> kind.isInstance(of.eval(c));
	}

	private static Class<?> classNamed(Args a, String name) {
		try {
			return Class.forName(name, false, Entities.class.getClassLoader());
		} catch (ClassNotFoundException | LinkageError | RuntimeException e) {
			// a client class on a server throws FML's RuntimeException
			throw a.error("kind", "'" + name + "' isn't a kind or a java class");
		}
	}

	private static BoolNode isType(Args a) {
		Predicate<Holder<EntityType<?>>> type = a.idOrTag("entity_type", BuiltInRegistries.ENTITY_TYPE);
		ValueNode<?> of = a.value("of");
		return c -> of.eval(c) instanceof Entity e && type.test(e.getType().builtInRegistryHolder());
	}

	private static ActionNode reset(Args a) {
		ResourceLocation id = a.id("property");
		Behavior behavior = Arrays.stream(Behavior.values()).filter(b -> Constants.id(b.id()).equals(id)).findFirst()
			.orElseThrow(() -> a.error("property", a.name("property") + " isn't an override, so it can't be reset"));
		ValueNode<?> of = a.value("of", behavior.owner());
		Where where = a.where();
		return c -> {
			Entity e = (Entity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to reset the property of", where);
			behavior.reset(e);
		};
	}
}
