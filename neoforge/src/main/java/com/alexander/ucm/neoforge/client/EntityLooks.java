package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.EffectLife;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class EntityLooks {
	// the pose a resized entity had before, its name tag and leash go back to it
	@Nullable
	public static Unscaled unscaled;
	// in the order they started
	private final Map<Entity, List<Shown>> shown = new IdentityHashMap<>();
	private final EffectStage stage;

	EntityLooks(EffectStage stage) {
		this.stage = stage;
	}

	Shown show(Entity entity, EffectFile.EntityLook layer, boolean held, int age, EffectLife life) {
		Shown next = new Shown(stage, layer, held, age);
		next.start(life);
		shown.computeIfAbsent(entity, key -> new ArrayList<>()).add(next);
		return next;
	}

	void tick() {
		shown.forEach((entity, looks) -> {
			looks.forEach(Shown::tick);
			looks.removeIf(Shown::over);
		});
		shown.entrySet().removeIf(entry -> entry.getKey().isRemoved() || entry.getValue().isEmpty());
	}

	void clear() {
		shown.clear();
	}

	Set<Entity> entities() {
		return shown.keySet();
	}

	// everything that draws a look asks here, the config switch is in it
	public List<Shown> of(Entity entity) {
		List<Shown> looks = shown.get(entity);
		return looks == null || !UCMClientConfig.ENTITY_EFFECTS.get() ? List.of() : looks;
	}

	// the newest one wins, the outline shader has no alpha so it can't fade
	@Nullable
	public Integer outline(Entity entity) {
		List<Shown> looks = of(entity);
		for (int i = looks.size() - 1; i >= 0; i--) {
			Shown look = looks.get(i);
			if (look.layer.look() == EffectFile.EntityLook.Look.OUTLINE && look.amount() > 0) return look.layer.color();
		}
		return null;
	}

	public float size(Entity entity) {
		float size = 1;
		for (Shown look : of(entity)) {
			// 1 with no fade, the strength with all of it
			if (look.layer.look() == EffectFile.EntityLook.Look.SIZE) size *= 1 + look.amount() - look.fade();
		}
		return size;
	}

	public record Unscaled(Entity entity, PoseStack.Pose pose) {
	}

	public static final class Shown extends FadedLayer<EffectFile.EntityLook> {
		// when the last afterimage was left
		double copied = Double.NEGATIVE_INFINITY;
		// what an overlay shader's formulas say this tick
		final Map<String, Float> inputs = new HashMap<>();

		private Shown(EffectStage stage, EffectFile.EntityLook layer, boolean held, int age) {
			super(stage, layer, held, age);
		}

		@Override
		void read(EffectLife life) {
			super.read(life);
			layer.inputs().forEach((name, formula) -> inputs.put(name, life.get(formula)));
		}

		@Override
		float shape(float value, float seconds) {
			float pulse = EffectFile.EntityLook.pulse(seconds, layer.pulse(), layer.pulseDepth());
			// a size swings back toward 1, not toward 0
			if (layer.look() == EffectFile.EntityLook.Look.SIZE) return 1 + (Mth.clamp(value, 0.1F, 4) - 1) * pulse;
			return Mth.clamp(value, 0, 1) * pulse;
		}
	}
}
