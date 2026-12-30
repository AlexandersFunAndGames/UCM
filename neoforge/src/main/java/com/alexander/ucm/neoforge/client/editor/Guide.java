package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.platform.PlatformHelper;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.minecraft.client.Minecraft;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

// runs without LDLib2, keep ui classes out
public final class Guide {
	// not in the config, the config screen's Reset would clear it
	private static final Path FILE = PlatformHelper.getInstance().getConfigDir().resolve("ucm-tutorial.json");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static final Saved SAVED = read();
	private static boolean running;
	// a step reached with Back waits for Next
	private static boolean held;
	@Nullable
	private static Showing start;
	private static List<String> mobs = List.of();

	public static final class Saved {
		public boolean offered;
		public boolean opened;
		public String step = "";
	}

	static boolean isRunning() {
		return running;
	}

	@Nullable
	private static GuideStep savedStep() {
		String id = SAVED.step;
		return GuideStep.ALL.stream().filter(step -> step.id().equals(id)).findFirst().orElse(null);
	}

	static void seen() {
		if (SAVED.opened) return;
		SAVED.opened = true;
		save();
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
		if (running && !held && SAVED.step.equals("share/export")) skip();
	}

	private static void saveStep(String id) {
		SAVED.step = id;
		save();
	}

	public static void save() {
		try {
			Files.writeString(FILE, GSON.toJson(SAVED));
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't save {}", FILE, e);
		}
	}

	private static Saved read() {
		if (!Files.exists(FILE)) return new Saved();
		try (Reader reader = Files.newBufferedReader(FILE)) {
			Saved saved = GSON.fromJson(reader, Saved.class);
			return saved == null ? new Saved() : saved;
		} catch (IOException | JsonParseException e) {
			Constants.LOGGER.warn("Couldn't read {}, the tutorial starts over", FILE, e);
			return new Saved();
		}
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
