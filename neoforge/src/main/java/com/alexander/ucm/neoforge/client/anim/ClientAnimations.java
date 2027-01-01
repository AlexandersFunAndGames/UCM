package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationCamera;
import com.alexander.ucm.anim.AnimationCarry;
import com.alexander.ucm.anim.AnimationContact;
import com.alexander.ucm.anim.AnimationEffect;
import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.anim.AnimationSkip;
import com.alexander.ucm.anim.AnimationStop;
import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.anim.Pass;
import com.alexander.ucm.anim.PlayRows;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.anim.molang.SentQuery;
import com.alexander.ucm.effect.PlayedEffect;
import com.alexander.ucm.neoforge.AnimationPlayPayload;
import com.alexander.ucm.neoforge.AttackValuesPayload;
import com.alexander.ucm.neoforge.client.ClientEffects;
import com.alexander.ucm.neoforge.client.PoseHold;
import com.alexander.ucm.neoforge.compat.irons_artifice.GunModels;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.state.States;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ClientAnimations {
	private static final Int2ObjectMap<List<Playing>> PLAYING = new Int2ObjectOpenHashMap<>();
	private static Map<ResourceLocation, JsonElement> files = Map.of();
	private static Map<ResourceLocation, Animation> animations = Map.of();
	private static Map<ResourceLocation, List<AnimationMovement>> movements = Map.of();
	private static Map<ResourceLocation, List<HitboxRow>> hitboxes = Map.of();
	private static Map<ResourceLocation, List<HitboxRow>> guessedHitboxes = Map.of();
	private static Map<ResourceLocation, List<AnimationWindow>> windows = Map.of();
	private static Map<Where, Animation> spots = Map.of();
	private static Map<ResourceLocation, List<AnimationStop>> stops = Map.of();
	private static Map<ResourceLocation, List<AnimationSkip>> skips = Map.of();
	private static Map<ResourceLocation, List<AnimationCarry>> carries = Map.of();
	private static Map<ResourceLocation, List<AnimationCamera>> cameras = Map.of();
	private static Map<ResourceLocation, List<AnimationEffect>> effects = Map.of();
	private static Map<ResourceLocation, List<AnimationContact>> contacts = Map.of();
	private static Map<ResourceLocation, PlayRows.Source> playRows = Map.of();
	private static Map<ResourceLocation, Map<String, Float>> values = Map.of();
	// true for the ones that are true or false
	private static Map<ResourceLocation, Boolean> queries = Map.of();
	@Nullable
	private static Animation edited;
	private static Map<String, Float> tests = Map.of();
	// how far the effect rows of each animation have run
	private static final Map<Played, Double> REACHED = new HashMap<>();

	private record Played(int entity, ResourceLocation animation, int number) {
	}

	public static void load(Map<ResourceLocation, String> sent, Map<ResourceLocation, Boolean> sentQueries) {
		queries = sentQueries;
		Map<ResourceLocation, JsonElement> json = new HashMap<>();
		sent.forEach((file, text) -> json.put(file, JsonParser.parseString(text)));
		files = json;
		Map<Animation, JsonObject> replacing = new HashMap<>();
		spots = new HashMap<>();
		animations = Animations.load(json, new ArrayList<>(), replacing, spots, queries.keySet());
		movements = AnimationMovement.load(json, spots);
		hitboxes = HitboxRow.load(json, spots);
		windows = AnimationWindow.load(json, spots);
		stops = AnimationStop.load(json, spots);
		skips = AnimationSkip.load(json, spots);
		carries = AnimationCarry.load(json, spots);
		cameras = AnimationCamera.load(json, spots);
		effects = AnimationEffect.load(json, spots);
		contacts = AnimationContact.load(json, spots);
		playRows = PlayRows.load(json, spots);
		guessedHitboxes = new HashMap<>(hitboxes);
		playRows.forEach((id, source) -> guessedHitboxes.put(id, source.guessHitboxes()));
		values = AnimationValues.load(json, spots);
		replacing.keySet().removeIf(animation -> animation.copyOf().recorded());
		replace(replacing);
		RecordedCopies.replace(animations.values());
	}

	// recorded copies check them every frame, geckolib holds on to its animation
	public static void statesChanged(Entity entity, States states) {
		if (ModList.get().isLoaded("geckolib")) GeckoAnimations.statesChanged(entity, states.on());
	}

	private static void replace(Map<Animation, JsonObject> copies) {
		if (ModList.get().isLoaded("irons_artifice")) GunModels.reset();
		if (ModList.get().isLoaded("geckolib")) GeckoAnimations.replace(copies);
	}

	// as written in its file
	@Nullable
	public static JsonObject json(ResourceLocation id) {
		for (var file : files.entrySet()) {
			for (var entry : file.getValue().getAsJsonObject().getAsJsonObject("animations").entrySet()) {
				Animation animation = spots.get(new Where(file.getKey(), "animations").child(entry.getKey()));
				if (animation != null && animation.id().equals(id)) return entry.getValue().getAsJsonObject();
			}
		}
		return null;
	}

	public static Map<ResourceLocation, JsonElement> files() {
		return files;
	}

	public static Set<ResourceLocation> queries() {
		return queries.keySet();
	}

	public static boolean isFlag(ResourceLocation query) {
		return queries.getOrDefault(query, false);
	}

	public static void sent(Entity entity, Map<ResourceLocation, Float> values) {
		values.forEach((id, value) -> SentQuery.set(entity, id, value, queries.getOrDefault(id, false)));
	}

	public static Set<ResourceLocation> ids() {
		return animations.keySet();
	}

	@Nullable
	public static Animation animation(ResourceLocation id) {
		return edited != null && edited.id().equals(id) ? edited : animations.get(id);
	}

	public static List<AnimationMovement> movements(Playing playing) {
		return playing.rows() == null ? movements.getOrDefault(playing.animation().id(), List.of()) : playing.rows().movements();
	}

	public static List<HitboxRow> hitboxes(Playing playing) {
		return playing.rows() == null ? hitboxes.getOrDefault(playing.animation().id(), List.of()) : playing.rows().hitboxes();
	}

	// has guesses for server calculated rows, only for nearby checks
	public static List<HitboxRow> guessedHitboxes(ResourceLocation id) {
		return guessedHitboxes.getOrDefault(id, List.of());
	}

	public static List<AnimationWindow> windows(ResourceLocation id) {
		return windows.getOrDefault(id, List.of());
	}

	public static List<AnimationStop> stops(ResourceLocation id) {
		return stops.getOrDefault(id, List.of());
	}

	public static List<AnimationSkip> skips(ResourceLocation id) {
		return skips.getOrDefault(id, List.of());
	}

	public static List<AnimationCarry> carries(ResourceLocation id) {
		return carries.getOrDefault(id, List.of());
	}

	public static List<AnimationCamera> cameras(Playing playing) {
		return playing.rows() == null ? cameras.getOrDefault(playing.animation().id(), List.of()) : playing.rows().cameras();
	}

	public static boolean anyContacts() {
		return !contacts.isEmpty();
	}

	public static List<AnimationContact> contacts(ResourceLocation id) {
		return contacts.getOrDefault(id, List.of());
	}

	public static Map<String, Float> values(ResourceLocation id) {
		return values.getOrDefault(id, Map.of());
	}

	public static boolean waits(Playing playing) {
		return playing.rows() == null && playRows.containsKey(playing.animation().id());
	}

	public static boolean previews() {
		return edited != null;
	}

	// the editor rests the bones first, or the own idle of the mob shows through
	static boolean previewsCopy(List<Playing> playing) {
		return edited != null && playing.stream().anyMatch(p -> p.animation().copyOf() != null);
	}

	static boolean edits(Playing playing) {
		return playing.animation() == edited;
	}

	// unsaved editor animations only exist during draw, the open one is last
	public static void preview(int entity, List<Playing> playing, Map<String, Float> tests, Runnable draw) {
		List<Playing> before = PLAYING.put(entity, new ArrayList<>(playing));
		edited = playing.getLast().animation();
		try {
			testing(tests, draw);
		} finally {
			edited = null;
			if (before == null) PLAYING.remove(entity);
			else PLAYING.put(entity, before);
		}
	}

	// only the editor sets these, the game always reads the real values
	public static void testing(Map<String, Float> values, Runnable draw) {
		tests = values;
		try {
			draw.run();
		} finally {
			tests = Map.of();
		}
	}

	static Map<String, Float> tests() {
		return tests;
	}

	public static void play(Level level, AnimationPlayPayload payload) {
		Animation animation = animations.get(payload.animation());
		Entity entity = level.getEntity(payload.entity());
		if (animation == null || entity == null) return;
		List<Playing> list = PLAYING.computeIfAbsent(payload.entity(), id -> new ArrayList<>());
		long now = level.getGameTime(), start = now - payload.elapsed();
		// playing() only prunes rendered entities, so prune here too
		list.removeIf(playing -> playing.done(now));
		list.replaceAll(playing -> payload.move() && playing.move() || playing.animation().id().equals(animation.id())
			? playing.stop(start, payload.fadeIn()) : playing);
		Playing played = new Playing(animation.with(payload.loop()), start, payload.speed(), payload.fadeIn(), payload.fadeOut(), payload.firstPerson().orElse(null),
			payload.model(), payload.move(), payload.lean(), payload.number())
			.lasting(payload.lasts()).stop(start + payload.stopped(), payload.stopFade());
		list.add(PoseHold.freeze(entity, played.with(rows(animation.id(), payload.results()), payload.values())));
		// a late viewer skips the rows that are already over
		REACHED.put(new Played(payload.entity(), animation.id(), played.number()), payload.elapsed() > 0 ? Animator.seconds(played, now) : -1);
	}

	@Nullable
	private static PlayRows rows(ResourceLocation id, List<Double> results) {
		PlayRows.Source source = playRows.get(id);
		return source == null || source.count() != results.size() ? null : source.rows(results, new ArrayList<>());
	}

	public static void workedOut(int player, AttackValuesPayload payload) {
		List<Playing> list = PLAYING.get(player);
		if (list == null) return;
		list.replaceAll(playing -> playing.number() == payload.sequence() && playing.animation().id().equals(payload.animation())
			? playing.with(rows(payload.animation(), payload.results()), payload.values()) : playing);
	}

	public static void stop(long now, int entity, @Nullable ResourceLocation id, int fade) {
		List<Playing> list = PLAYING.get(entity);
		if (list == null) return;
		list.replaceAll(playing -> id == null || playing.animation().id().equals(id) ? playing.stop(now, fade) : playing);
	}

	public static void jump(long now, int entity, ResourceLocation id, int number, double seconds) {
		List<Playing> list = PLAYING.get(entity);
		if (list == null) return;
		// a hitstop row swaps the entries while this runs
		for (int i = 0; i < list.size(); i++) {
			Playing playing = list.get(i);
			if (playing.number() != number || !playing.animation().id().equals(id) || playing.stoppedAt() != Double.POSITIVE_INFINITY) continue;
			runUntilSkip(entity, playing, seconds);
			// jumping thaws it
			list.set(i, PoseHold.freeze(Minecraft.getInstance().level.getEntity(entity), list.get(i).jump(now, seconds)));
		}
		// a jump the server decided can arrive once we are past it
		REACHED.computeIfPresent(new Played(entity, id, number), (played, reached) -> Math.max(reached, seconds - Animator.JUST_BEFORE));
	}

	// the server refused our skip, effects it jumped to play again when they are due
	public static void back(long now, int entity, ResourceLocation id, int number, double seconds, double reached) {
		List<Playing> list = PLAYING.get(entity);
		if (list == null) return;
		list.replaceAll(playing -> playing.number() != number || !playing.animation().id().equals(id) || playing.stoppedAt() != Double.POSITIVE_INFINITY ? playing
			: PoseHold.freeze(Minecraft.getInstance().level.getEntity(entity), playing.jump(now, seconds)));
		REACHED.computeIfPresent(new Played(entity, id, number), (played, old) -> reached);
	}

	// rows before the skip still play
	private static void runUntilSkip(int entity, Playing playing, double target) {
		double before = beforeSkip(playing, target);
		if (before != Double.NEGATIVE_INFINITY) runEffects(entity, playing, before);
	}

	// where the skip to target started, the earliest one when two lead to the same spot
	public static double beforeSkip(Playing playing, double target) {
		double length = playing.animation().length(), back = Double.POSITIVE_INFINITY;
		for (AnimationSkip row : skips(playing.animation().id())) {
			double loops = (target - row.to()) / length;
			if (Math.abs(loops - Math.round(loops)) < Animator.JUST_BEFORE) back = Math.min(back, row.from() - row.to());
		}
		return back == Double.POSITIVE_INFINITY ? Double.NEGATIVE_INFINITY : target + back - Animator.JUST_BEFORE;
	}

	// everyone with something playing
	public static int[] entities() {
		return PLAYING.keySet().toIntArray();
	}

	// for every entity, also the ones that aren't rendered
	public static void tick() {
		Level level = Minecraft.getInstance().level;
		if (level == null || Minecraft.getInstance().isPaused()) return;
		long now = level.getGameTime();
		Set<Played> running = new HashSet<>();
		for (int entity : PLAYING.keySet().toIntArray()) {
			List<Playing> list = playing(entity, now);
			if (list == null) continue;
			// a hitstop row swaps the entries while this runs
			for (int i = 0; i < list.size(); i++) {
				Playing playing = list.get(i);
				// its rows may still be on the way
				if (!waits(playing)) runEffects(entity, playing, seconds(playing, now));
				running.add(new Played(entity, playing.animation().id(), playing.number()));
			}
		}
		REACHED.keySet().retainAll(running);
	}

	private static double seconds(Playing playing, long now) {
		return Animator.seconds(playing, (long) Math.min(now, playing.stoppedAt()));
	}

	private static void runEffects(int entity, Playing playing, double to) {
		Played key = new Played(entity, playing.animation().id(), playing.number());
		Double from = REACHED.get(key);
		if (from == null) return;
		List<AnimationEffect> rows = playing.rows() == null ? effects.getOrDefault(key.animation(), List.of()) : playing.rows().effects();
		if (rows.isEmpty() || to <= from) return;
		REACHED.put(key, to);
		for (Pass pass : playing.passes(from, to)) {
			for (AnimationEffect row : rows) {
				if (row.time() > pass.from() && row.time() <= pass.to())
					ClientEffects.play(new PlayedEffect(row.effect(), entity, Vec3.ZERO, row.values(), PlayedEffect.NO_ENTITY, null));
			}
		}
	}

	public static void freeze(int entity, double at, int ticks) {
		List<Playing> list = PLAYING.get(entity);
		if (list != null) list.replaceAll(playing -> playing.freeze(at, ticks));
	}

	public static boolean frozen(int entity, double now) {
		List<Playing> list = PLAYING.get(entity);
		if (list == null) return false;
		for (Playing playing : list) {
			// the last swing can still fade out under a new one
			if (!playing.over(now) && now > playing.held() && now < playing.until()) return true;
		}
		return false;
	}

	// ticks a freeze has put it behind, it catches up after
	public static double lag(int entity, double now) {
		List<Playing> list = PLAYING.get(entity);
		if (list == null) return 0;
		double lag = 0;
		for (Playing playing : list) {
			if (!playing.over(now)) lag = Math.max(lag, now - playing.shown(now));
		}
		return lag;
	}

	public static void thaw(int entity) {
		List<Playing> list = PLAYING.get(entity);
		if (list != null) list.replaceAll(Playing::thaw);
	}

	// unlike playing() this never prunes, other mods ask in the middle of a frame
	public static boolean overrides(Entity entity) {
		List<Playing> list = PLAYING.get(entity.getId());
		if (list == null) return false;
		double now = entity.level().getGameTime();
		for (Playing playing : list) {
			if (playing.animation().override() && !playing.done(now)) return true;
		}
		return false;
	}

	// a first person only one leaves the body alone
	public static boolean overridesBody(Entity entity) {
		List<Playing> list = PLAYING.get(entity.getId());
		if (list == null) return false;
		double now = entity.level().getGameTime();
		for (Playing playing : list) {
			if (playing.animation().override() && !playing.firstPersonOnly() && !playing.done(now)) return true;
		}
		return false;
	}

	@Nullable
	public static List<Playing> playing(int entity, double now) {
		List<Playing> list = PLAYING.get(entity);
		if (list == null) return null;
		for (int i = list.size() - 1; i >= 0; i--) {
			// the frame after the end can come before the tick that runs the last rows
			if (!list.get(i).done(now)) continue;
			Playing over = list.remove(i);
			// rounded up, the end is rarely on a whole tick
			if (!waits(over)) runEffects(entity, over, seconds(over, (long) Math.ceil(now)));
		}
		if (!list.isEmpty()) return list;
		PLAYING.remove(entity);
		return null;
	}

	public static void remove(Entity entity) {
		PLAYING.remove(entity.getId());
		SentQuery.forget(entity);
	}

	public static void clear() {
		PLAYING.clear();
		REACHED.clear();
		SentQuery.clear();
	}

	public static void reset() {
		clear();
		files = Map.of();
		animations = Map.of();
		movements = Map.of();
		hitboxes = Map.of();
		guessedHitboxes = Map.of();
		windows = Map.of();
		stops = Map.of();
		skips = Map.of();
		carries = Map.of();
		cameras = Map.of();
		effects = Map.of();
		contacts = Map.of();
		playRows = Map.of();
		values = Map.of();
		queries = Map.of();
		replace(Map.of());
		RecordedCopies.replace(List.of());
	}

	private ClientAnimations() {
	}
}
