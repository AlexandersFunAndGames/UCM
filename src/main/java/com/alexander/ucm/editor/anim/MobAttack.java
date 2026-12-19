package com.alexander.ucm.editor.anim;

import com.alexander.ucm.ai.GoalScript;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import java.util.List;

public record MobAttack(ResourceLocation goal, List<EntityType<?>> types, List<Phase> phases) {
	public static final int MAX = 256, MAX_TYPES = 1024, MAX_PHASES = 64, MAX_ANIMATIONS = 16, MAX_NAME = 64;

	// seconds is 0 when only a condition ends the phase
	public record Phase(String name, float seconds, List<ResourceLocation> animations) {
		static Phase of(GoalScript.Phase phase) {
			String name = phase.name().length() > MAX_NAME ? phase.name().substring(0, MAX_NAME) : phase.name();
			List<ResourceLocation> animations = phase.animations().stream().filter(id -> id.toString().length() <= EditorFiles.MAX_ID).limit(MAX_ANIMATIONS).toList();
			return new Phase(name, Math.max(0, phase.duration()) / 20F, animations);
		}
	}

	public static List<MobAttack> of(Scripts scripts) {
		return scripts.goals().stream().limit(MAX).map(goal -> new MobAttack(goal.file(),
			BuiltInRegistries.ENTITY_TYPE.stream().filter(goal::matches).<EntityType<?>>map(type -> type).limit(MAX_TYPES).toList(),
			goal.phases().stream().limit(MAX_PHASES).map(Phase::of).toList())).toList();
	}

	public boolean plays(ResourceLocation animation) {
		return phases.stream().anyMatch(phase -> phase.animations.contains(animation));
	}
}
