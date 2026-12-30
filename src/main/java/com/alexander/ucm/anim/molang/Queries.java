package com.alexander.ucm.anim.molang;

import com.alexander.ucm.ai.AiMob;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import javax.annotation.Nullable;
import java.util.List;

final class Queries {
	// for the picker, keep in step with get
	static final List<String> NAMES = List.of("anim_time", "life_time", "delta_time", "ground_speed", "forward_speed",
		"sideways_speed", "vertical_speed",
		"modified_distance_moved", "modified_move_speed", "is_on_ground", "is_in_water", "is_in_water_or_rain", "is_on_fire",
		"is_sneaking", "is_sprinting", "is_moving", "is_using_item", "is_swinging", "swing_progress", "is_alive", "is_baby", "health",
		"max_health", "head_x_rotation", "head_y_rotation", "body_y_rotation", "yaw_speed", "time_of_day", "has_target");

	@Nullable
	static Expr get(String name) {
		return switch (name) {
			case "anim_time" -> c -> c.animTime;
			case "life_time" -> c -> (c.entity.tickCount + c.partialTick) / 20;
			case "delta_time" -> c -> c.deltaTime;
			case "ground_speed" -> c -> groundSpeed(c.entity) * 20;
			case "forward_speed" -> c -> forwardSpeed(c.entity, c.partialTick) * 20;
			case "sideways_speed" -> c -> sidewaysSpeed(c.entity, c.partialTick) * 20;
			case "vertical_speed" -> c -> (float) (c.entity.getY() - c.entity.yo) * 20;
			case "modified_distance_moved" -> c -> c.entity instanceof LivingEntity e ? e.walkAnimation.position(c.partialTick) : 0;
			case "modified_move_speed" -> c -> c.entity instanceof LivingEntity e ? e.walkAnimation.speed(c.partialTick) : 0;
			case "is_on_ground" -> c -> bool(c.entity.onGround());
			case "is_in_water" -> c -> bool(c.entity.isInWater());
			case "is_in_water_or_rain" -> c -> bool(c.entity.isInWaterOrRain());
			case "is_on_fire" -> c -> bool(c.entity.isOnFire());
			case "is_sneaking" -> c -> bool(c.entity.isCrouching());
			case "is_sprinting" -> c -> bool(c.entity.isSprinting());
			case "is_moving" -> c -> bool(groundSpeed(c.entity) > 0.001f);
			case "is_using_item" -> c -> bool(c.entity instanceof LivingEntity e && e.isUsingItem());
			case "is_swinging" -> c -> bool(c.entity instanceof LivingEntity e && e.getAttackAnim(c.partialTick) > 0);
			case "swing_progress" -> c -> c.entity instanceof LivingEntity e ? e.getAttackAnim(c.partialTick) : 0;
			case "is_alive" -> c -> bool(c.entity.isAlive());
			case "is_baby" -> c -> bool(c.entity instanceof LivingEntity e && e.isBaby());
			case "health" -> c -> c.entity instanceof LivingEntity e ? e.getHealth() : 0;
			case "max_health" -> c -> c.entity instanceof LivingEntity e ? e.getMaxHealth() : 0;
			case "head_x_rotation" -> c -> Mth.lerp(c.partialTick, c.entity.xRotO, c.entity.getXRot());
			case "head_y_rotation" -> c -> c.entity instanceof LivingEntity e ? Mth.wrapDegrees(head(e, c.partialTick) - body(e, c.partialTick)) : 0;
			case "body_y_rotation" -> c -> c.entity instanceof LivingEntity e ? body(e, c.partialTick) : c.entity.getYRot();
			case "yaw_speed" -> c -> Mth.wrapDegrees(c.entity.getYRot() - c.entity.yRotO) * 20;
			case "time_of_day" -> c -> (c.entity.level().getDayTime() + 6000) % 24000 / 24000f;
			case "has_target" -> c -> bool(c.entity instanceof Mob mob &&
				(mob.level().isClientSide ? ((AiMob) mob).ucm$hasTarget() : mob.getTarget() != null));
			default -> null;
		};
	}

	private static float groundSpeed(Entity entity) {
		return (float) Math.hypot(entity.getX() - entity.xo, entity.getZ() - entity.zo);
	}

	private static float forwardSpeed(Entity entity, float partialTick) {
		float yaw = facing(entity, partialTick) * Mth.DEG_TO_RAD;
		return (float) (entity.getZ() - entity.zo) * Mth.cos(yaw) - (float) (entity.getX() - entity.xo) * Mth.sin(yaw);
	}

	// right is positive
	private static float sidewaysSpeed(Entity entity, float partialTick) {
		float yaw = facing(entity, partialTick) * Mth.DEG_TO_RAD;
		return -(float) (entity.getX() - entity.xo) * Mth.cos(yaw) - (float) (entity.getZ() - entity.zo) * Mth.sin(yaw);
	}

	private static float facing(Entity entity, float partialTick) {
		return entity instanceof LivingEntity e ? body(e, partialTick) : entity.getYRot();
	}

	private static float head(LivingEntity entity, float partialTick) {
		return Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot);
	}

	private static float body(LivingEntity entity, float partialTick) {
		return Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
	}

	private static float bool(boolean value) {
		return value ? 1 : 0;
	}

	private Queries() {
	}
}
