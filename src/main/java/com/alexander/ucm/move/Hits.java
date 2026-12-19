package com.alexander.ucm.move;

import com.alexander.ucm.Constants;
import com.alexander.ucm.mixin.LivingEntityAccessor;
import com.alexander.ucm.platform.PlatformHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

public final class Hits {
	public static final int MAX_TARGETS = 32;
	public static final double SLACK = 1;
	private static final ResourceLocation DAMAGE = Constants.id("move_damage");
	@Nullable
	private static Move.Hit hit;
	@Nullable
	private static LivingEntity target;

	public static List<LivingEntity> targets(Player player, List<Move.Area> path) {
		Vec3 eye = player.getEyePosition();
		AABB self = player.getBoundingBox();
		AABB reach = path.stream().map(area -> reach(area, eye, player.getYRot(), self)).reduce(AABB::minmax).orElseThrow();
		return player.level().getEntitiesOfClass(LivingEntity.class, reach, e -> canTarget(player, e) && touches(player, path, e.getBoundingBox())).stream().limit(MAX_TARGETS).toList();
	}

	public static boolean touches(Player player, List<Move.Area> path, AABB box) {
		return path.stream().anyMatch(area -> inside(area, player.getEyePosition(), player.getYRot(), player.getBoundingBox(), box));
	}

	public static boolean canTarget(Player player, LivingEntity entity) {
		return entity != player && fighter(entity) && entity.isAlive() && entity.isPickable() && !entity.isSpectator()
			&& !player.isAlliedTo(entity) && !entity.isAlliedTo(player) && !player.isPassengerOfSameVehicle(entity);
	}

	public static boolean fighter(Entity entity) {
		return entity instanceof LivingEntity && !(entity instanceof ArmorStand);
	}

	private static AABB reach(Move.Area area, Vec3 eye, float yaw, AABB self) {
		Vec3 from = eye.add(turned(area.offset(), yaw));
		double reach = area.reach();
		return switch (area.shape()) {
			case SPHERE -> new AABB(from, from).inflate(reach);
			case ARC -> new AABB(from.x - reach, self.minY + area.offset().y, from.z - reach, from.x + reach, self.maxY + area.offset().y, from.z + reach);
			case BOX -> new AABB(from, from).inflate(reach, area.size().y / 2, reach);
		};
	}

	private static Vec3 turned(Vec3 offset, float yaw) {
		double sin = Math.sin(yaw * Mth.DEG_TO_RAD), cos = Math.cos(yaw * Mth.DEG_TO_RAD);
		return new Vec3(-sin * offset.x - cos * offset.z, offset.y, cos * offset.x - sin * offset.z);
	}

	public static boolean inside(Move.Area area, Vec3 eye, float yaw, AABB self, AABB box) {
		Vec3 from = eye.add(turned(area.offset(), yaw));
		float facing = yaw + area.yaw();
		return switch (area.shape()) {
			case SPHERE -> closest(box, from).distanceToSqr(from) <= area.range() * area.range();
			case ARC -> box.maxY >= self.minY + area.offset().y && box.minY <= self.maxY + area.offset().y && arc(area, from, facing, box);
			case BOX -> box(area, from, facing, box);
		};
	}

	private static boolean arc(Move.Area area, Vec3 eye, float yaw, AABB box) {
		double x = Mth.clamp(eye.x, box.minX, box.maxX) - eye.x;
		double z = Mth.clamp(eye.z, box.minZ, box.maxZ) - eye.z;
		double range = area.range();
		if (x * x + z * z > range * range) return false;
		if (x == 0 && z == 0) return true;
		float half = area.angle() / 2;
		if (Math.abs(Mth.wrapDegrees(Mth.atan2(-x, z) * Mth.RAD_TO_DEG - yaw)) <= half) return true;
		return ray(eye, yaw - half, box, range) || ray(eye, yaw + half, box, range);
	}

	private static boolean ray(Vec3 eye, float yaw, AABB box, double range) {
		double angle = yaw * Mth.DEG_TO_RAD;
		double[] t = {0, range};
		return slab(eye.x, -Math.sin(angle), box.minX, box.maxX, t) && slab(eye.z, Math.cos(angle), box.minZ, box.maxZ, t);
	}

	private static boolean slab(double origin, double dir, double min, double max, double[] t) {
		if (Math.abs(dir) < 1.0E-7) return origin >= min && origin <= max;
		double a = (min - origin) / dir;
		double b = (max - origin) / dir;
		t[0] = Math.max(t[0], Math.min(a, b));
		t[1] = Math.min(t[1], Math.max(a, b));
		return t[0] <= t[1];
	}

	private static boolean box(Move.Area area, Vec3 eye, float yaw, AABB box) {
		Vec3 size = area.size();
		if (box.maxY < eye.y - size.y / 2 || box.minY > eye.y + size.y / 2) return false;
		double angle = yaw * Mth.DEG_TO_RAD;
		double fx = -Math.sin(angle);
		double fz = Math.cos(angle);
		double rx = -fz;
		double rz = fx;
		double w = size.x / 2;
		double d = size.z / 2;
		double hx = box.getXsize() / 2;
		double hz = box.getZsize() / 2;
		double ox = (box.minX + box.maxX) / 2 - eye.x - fx * d;
		double oz = (box.minZ + box.maxZ) / 2 - eye.z - fz * d;
		return Math.abs(ox * fx + oz * fz) <= d + hx * Math.abs(fx) + hz * Math.abs(fz)
			&& Math.abs(ox * rx + oz * rz) <= w + hx * Math.abs(rx) + hz * Math.abs(rz)
			&& Math.abs(ox) <= hx + w * Math.abs(rx) + d * Math.abs(fx)
			&& Math.abs(oz) <= hz + w * Math.abs(rz) + d * Math.abs(fz);
	}

	private static Vec3 closest(AABB box, Vec3 point) {
		return new Vec3(Mth.clamp(point.x, box.minX, box.maxX), Mth.clamp(point.y, box.minY, box.maxY), Mth.clamp(point.z, box.minZ, box.maxZ));
	}

	public static boolean seen(Player player, LivingEntity entity) {
		Vec3 eye = player.getEyePosition();
		AABB box = entity.getBoundingBox();
		return clear(player, eye, box.getCenter()) || clear(player, eye, closest(box, eye));
	}

	private static boolean clear(Player player, Vec3 from, Vec3 to) {
		return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
	}

	public static void attack(Player player, LivingEntity entity, Move.Hit with) {
		if (with.ignoreIframes()) entity.invulnerableTime = 0;
		AttributeInstance damage = player.getAttribute(Attributes.ATTACK_DAMAGE);
		damage.addTransientModifier(new AttributeModifier(DAMAGE, with.damage() - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		((LivingEntityAccessor) player).ucm$setAttackStrengthTicker(Integer.MAX_VALUE / 2);
		float before = entity.getHealth() + entity.getAbsorptionAmount();
		Move.Hit outerHit = hit;
		LivingEntity outerTarget = target;
		hit = with;
		target = entity;
		try {
			player.attack(entity);
		} finally {
			hit = outerHit;
			target = outerTarget;
			damage.removeModifier(DAMAGE);
			player.resetAttackStrengthTicker();
		}
		if (with.hitstun() > 0 && entity.getHealth() + entity.getAbsorptionAmount() < before) stun(entity, with.hitstun());
	}

	public static boolean attacking() {
		return hit != null;
	}

	public static boolean crit() {
		return hit != null && hit.crit();
	}

	public static float knockback(LivingEntity entity, float strength) {
		return hit != null && entity == target ? strength * hit.knockback() : strength;
	}

	public static void stun(LivingEntity entity, int ticks) {
		Stunnable stunnable = (Stunnable) entity;
		long until = entity.level().getGameTime() + ticks;
		if (until <= stunnable.ucm$stunnedUntil()) return;
		stunnable.ucm$setStunnedUntil(until);
		if (entity instanceof Mob mob) mob.getNavigation().stop();
		if (entity instanceof Creeper creeper) creeper.setSwellDir(-1);
		if (entity instanceof ServerPlayer player) {
			PlayerMoves.interrupt(player);
			PlatformHelper.getInstance().stun(player, ticks);
		}
	}

	public static boolean stunned(LivingEntity entity) {
		return ((Stunnable) entity).ucm$stunnedUntil() > entity.level().getGameTime();
	}

	private Hits() {
	}
}
