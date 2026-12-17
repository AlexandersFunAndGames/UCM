package com.alexander.ucm.mixin;

import com.mojang.datafixers.util.Pair;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.schedule.Activity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;
import java.util.Set;

@Mixin(Brain.class)
public interface BrainAccessor {
	@Accessor("availableBehaviorsByPriority")
	Map<Integer, Map<Activity, Set<BehaviorControl<?>>>> ucm$behaviors();

	@Accessor("activityRequirements")
	Map<Activity, Set<Pair<MemoryModuleType<?>, MemoryStatus>>> ucm$requirements();

	@Accessor("coreActivities")
	Set<Activity> ucm$coreActivities();

	@Accessor("defaultActivity")
	Activity ucm$defaultActivity();

	@Invoker("activityRequirementsAreMet")
	boolean ucm$requirementsMet(Activity activity);
}
