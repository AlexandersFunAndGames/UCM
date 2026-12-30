package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.UCMClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.List;

// runs without LDLib2, keep ui classes out
public final class Guide {
	private static boolean running;
	// a step reached with Back waits for Next
	private static boolean held;
	@Nullable
	private static Showing start;
	private static List<String> mobs = List.of();

	static boolean isRunning() {
		return running;
	}

	@Nullable
	private static GuideStep savedStep() {
		String id = UCMClientConfig.TUTORIAL_STEP.get();
		return GuideStep.ALL.stream().filter(step -> step.id().equals(id)).findFirst().orElse(null);
	}

	static void seen() {
		if (UCMClientConfig.TUTORIAL_OPENED.get()) return;
		UCMClientConfig.TUTORIAL_OPENED.set(true);
		UCMClientConfig.TUTORIAL_OPENED.save();
	}

	static void go(String chapter) {
		seen();
		running = true;
		start = null;
		if (isKept(chapter)) return;
		held = false;
		saveStep(GuideStep.chapter(chapter).getFirst().id());
	}

	static void startOver(String chapter) {
		held = false;
		saveStep(GuideStep.chapter(chapter).getFirst().id());
		go(chapter);
	}

	static boolean isKept(String chapter) {
		GuideStep step = savedStep();
		return step != null && step.chapter().equals(chapter);
	}

	static void stop() {
		running = false;
	}

	public static void leftWorld() {
		running = false;
		mobs = List.of();
	}

	static void skip() {
		GuideStep step = savedStep();
		GuideStep next = step == null ? null : step.next();
		start = null;
		held = false;
		if (next == null) {
			running = false;
		}
		saveStep(next == null ? "" : next.id());
	}

	static void back() {
		// a fast double click lands here again on the first step
		GuideStep previous = savedStep().previous();
		if (previous == null) return;
		start = null;
		held = true;
		saveStep(previous.id());
	}

	static boolean isHeld() {
		return held;
	}

	static void exported() {
		if (running && !held && UCMClientConfig.TUTORIAL_STEP.get().equals("share/export")) skip();
	}

	private static void saveStep(String id) {
		UCMClientConfig.TUTORIAL_STEP.set(id);
		UCMClientConfig.TUTORIAL_STEP.save();
	}

	@Nullable
	static GuideStep tick(Showing now) {
		if ((now.goal() || now.event() || now.ai()) && now.saved()) mobs = now.entities();
		while (running) {
			GuideStep step = savedStep();
			if (step == null) {
				running = false;
				return null;
			}
			boolean otherFile = start != null && step.needs().compares() && (!start.open().equals(now.open()) || !step.needs().comparable(start));
			if (start == null || otherFile) start = now;
			if (held || !step.done().test(start, now)) return step;
			skip();
		}
		return null;
	}

	@Nullable
	static GuideStep outside() {
		GuideStep step = running && !held ? savedStep() : null;
		return step != null && step.needs().isOutside() ? step : null;
	}

	static boolean knowsMob() {
		return !mobs.isEmpty();
	}

	@Nullable
	static EntityType<?> mob() {
		return mobs.size() == 1 ? EntityType.byString(mobs.getFirst()).orElse(null) : null;
	}

	static boolean isTaken() {
		GuideStep step = savedStep();
		if (step != null && !step.needs().hasMob()) return false;
		EntityType<?> mob = mobs.isEmpty() ? EntityType.ZOMBIE : mob();
		return mob != null && !mob.getCategory().isFriendly() && Minecraft.getInstance().level.getDifficulty() == Difficulty.PEACEFUL;
	}

	static boolean isWatched(EntityType<?> type) {
		if (mobs.isEmpty()) return type == EntityType.ZOMBIE;
		return mobs.stream().anyMatch(name -> name.startsWith("#")
			? type.builtInRegistryHolder().tags().anyMatch(tag -> name.equals("#" + tag.location()))
			: EntityType.byString(name).filter(type::equals).isPresent());
	}

	private Guide() {
	}
}
