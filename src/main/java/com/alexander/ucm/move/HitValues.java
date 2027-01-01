package com.alexander.ucm.move;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

// where a hit shows and what its effect gets told, the animation preview asks the same
public record HitValues(Vec3 at, Map<String, Float> values) {
	public static HitValues of(Vec3 eye, LivingEntity entity, Strike strike, float dealt, int combo) {
		AABB box = entity.getBoundingBox();
		Vec3 middle = box.getCenter();
		Vec3 at = box.clip(eye, middle).orElse(middle), dir = middle.subtract(eye).normalize();
		float speed = 0;
		Vec3 met = strike.points().get(entity.getId());
		if (met != null) {
			// the client may see it somewhere else
			at = Hits.closest(box.inflate(0.5), met);
			dir = strike.dir();
			speed = strike.speed();
		}
		Vec3 normal = at.subtract(middle).multiply(1, 0, 1).normalize();
		Map<String, Float> values = new HashMap<>(Map.of("damage", dealt, "health_share", Mth.clamp(dealt / entity.getMaxHealth(), 0, 1),
			"killed", entity.isDeadOrDying() ? 1F : 0F, "speed", speed,
			"dir_x", (float) dir.x, "dir_y", (float) dir.y, "dir_z", (float) dir.z,
			"normal_x", (float) normal.x, "normal_y", (float) normal.y, "normal_z", (float) normal.z));
		values.put("combo", (float) combo);
		return new HitValues(at, values);
	}
}
