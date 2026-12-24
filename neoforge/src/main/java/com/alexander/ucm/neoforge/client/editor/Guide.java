package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.UCMClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.List;

public final class Guide {
	private static boolean running;
	@Nullable
	private static Showing start;
	private static List<String> mobs = List.of();

	static boolean isRunning() {
		return running;
	}

	@Nullable
	private static GuideStep kept() {
		String id = UCMClientConfig.TUTORIAL_STEP.get();
		return GuideStep.ALL.stream().filter(step -> step.id().equals(id)).findFirst().orElse(null);
	}

	static void go(String chapter) {
		running = true;
		start = null;
		if (!isKept(chapter)) keep(GuideStep.chapter(chapter).getFirst().id());
	}

	static void startOver(String chapter) {
		keep(GuideStep.chapter(chapter).getFirst().id());
		go(chapter);
	}

	static boolean isKept(String chapter) {
		GuideStep step = kept();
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
		GuideStep step = kept();
		GuideStep next = step == null ? null : step.next();
		start = null;
		if (next == null) running = false;
		keep(next == null ? "" : next.id());
	}

	static void exported() {
		if (running && UCMClientConfig.TUTORIAL_STEP.get().equals("share/export")) skip();
	}

	private static void keep(String id) {
		UCMClientConfig.TUTORIAL_STEP.set(id);
		UCMClientConfig.TUTORIAL_STEP.save();
	}

	@Nullable
	static GuideStep tick(Showing now) {
		if ((now.goal() || now.event() || now.ai()) && now.saved()) mobs = now.entities();
		while (running) {
			GuideStep step = kept();
			if (step == null) {
				running = false;
				return null;
			}
			boolean other = start != null && step.needs().compares() && (!start.open().equals(now.open()) || !step.needs().comparable(start));
			if (start == null || other) start = now;
			if (!step.done().test(start, now)) return step;
			skip();
		}
		return null;
	}

	@Nullable
	static GuideStep outside() {
		GuideStep step = running ? kept() : null;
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
		GuideStep step = kept();
		if (step != null && !step.needs().hasMob()) return false;
		EntityType<?> mob = mobs.isEmpty() ? EntityType.ZOMBIE : mob();
		return mob != null && !mob.getCategory().isFriendly() && Minecraft.getInstance().level.getDifficulty() == Difficulty.PEACEFUL;
	}

	static boolean isWatched(EntityType<?> type) {
		if (mobs.isEmpty()) return type == EntityType.ZOMBIE;
		return mobs.stream().anyMatch(name -> name.startsWith("#") ? type.builtInRegistryHolder().tags().anyMatch(tag -> name.equals("#" + tag.location()))
			: EntityType.byString(name).filter(type::equals).isPresent());
	}

	static Component about() {
		GuideStep step = kept();
		return step == null || running ? Component.translatable("ucm.editor.start.tutorial.about")
			: Component.translatable("ucm.editor.start.tutorial.go_on", Component.translatable("ucm.tutorial." + step.chapter()));
	}

	private Guide() {
	}
}
