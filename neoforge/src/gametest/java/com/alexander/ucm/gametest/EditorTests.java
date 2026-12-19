package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class EditorTests {
	private static final String FLOAT = "ucmgametest:events/editor_float";
	private static final String BROKEN = "ucmgametest:events/editor_broken";
	private static final String FLOAT_JSON = """
		{"trigger": "entity_join", "entities": "minecraft:sheep", "actions": [{"type": "set", "property": "no_gravity", "of": "$this", "value": true}]}""";
	private static final String BROKEN_JSON = """
		{"trigger": "entity_join", "entities": "minecraft:sheep", "actions": [{"type": "set", "property": "helth", "of": "$this", "value": 1}]}""";

	private static final String GOAL = "ucmgametest:goals/editor_goal";
	private static final String GOAL_JSON = """
		{"entities": "minecraft:sheep", "priority": 11, "can_start": false, "tick": []}""";

	private static boolean loaded(String id) {
		return Triggers.ENTITY_JOIN.events().all().stream().anyMatch(event -> event.file().equals(ResourceLocation.parse(id)));
	}

	private static EditorFiles.File file(EditorFiles.Result result, String id) {
		return result.files().stream().filter(file -> file.id().equals(id)).findFirst()
			.orElseThrow(() -> new IllegalStateException(id + " isn't listed"));
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void paths(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		Path expected = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm/data/ns/ucm/events/a/b.json").toAbsolutePath().normalize();
		helper.assertValueEqual(expected, EditorFiles.path(server, "ns:events/a/b"), "path for ns:events/a/b");
		for (String bad : List.of("ns:../x", "ns:events/../../x", "ns:/events/x", "/abs:events/x", "ns:events\\x", "NS:events/x", "ns:events/X",
			"ns:events//x", "ns:events/x/", "ns:events/./x", "ns:stuff/x", "ns:events", "events/x", "ns:events/x:y", "ns:events/" + "a".repeat(300))) {
			helper.assertTrue(EditorFiles.path(server, bad) == null, "accepted " + bad);
		}
		String id = "ucmgametest:events/editor_rejected";
		Path path = EditorFiles.path(server, id);
		List<EditorFiles.Result> results = new ArrayList<>();
		EditorFiles.save(server, "ns:../x", FLOAT_JSON, results::add);
		EditorFiles.save(server, id, "[1, 2]", results::add);
		EditorFiles.save(server, id, "{\"trigger\": ", results::add);
		EditorFiles.save(server, id, "{\"pad\": \"" + "a".repeat(EditorFiles.MAX_JSON) + "\"}", results::add);
		helper.assertValueEqual(4, results.size(), "replies");
		helper.assertValueEqual(List.of("ucm.editor.bad_id", "ucm.editor.bad_json", "ucm.editor.bad_json", "ucm.editor.too_large"),
			results.stream().map(EditorFiles.Result::message).toList(), "reject messages");
		helper.assertTrue(results.stream().noneMatch(EditorFiles.Result::ok), "a bad save says ok");
		helper.assertFalse(Files.exists(path), "a rejected save wrote " + path);
		helper.succeed();
	}

	@GameTest(template = "empty", batch = "ucm_editor", timeoutTicks = 200)
	public static void saveAndDelete(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>(), broken = new AtomicReference<>();
		AtomicReference<EditorFiles.Result> deleted = new AtomicReference<>(), refused = new AtomicReference<>();
		EditorFiles.save(server, FLOAT, FLOAT_JSON, saved::set);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> {
				EditorFiles.Result result = saved.get();
				helper.assertTrue(result.ok(), "save failed: " + result.message());
				helper.assertTrue(result.errors().isEmpty(), "unexpected errors: " + result.errors());
				helper.assertTrue(Files.exists(EditorFiles.path(server, FLOAT)), "file wasn't written");
				helper.assertTrue(server.getPackRepository().getSelectedIds().contains(EditorFiles.PACK), "world pack isn't enabled");
				helper.assertTrue(file(result, FLOAT).editable(), "saved file isn't editable");
				helper.assertFalse(file(result, "ucmgametest:events/join_float").editable(), "mod file is editable");
				helper.assertTrue(loaded(FLOAT), "saved event isn't loaded");
				Sheep sheep = helper.spawnWithNoFreeWill(EntityType.SHEEP, 1, 1, 1);
				helper.assertTrue(sheep.isNoGravity(), "saved event didn't run");
				EditorFiles.save(server, BROKEN, BROKEN_JSON, broken::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(broken.get() != null, "waiting for the broken save reload"))
			.thenExecute(() -> {
				EditorFiles.Result result = broken.get();
				helper.assertTrue(result.ok(), "broken save failed: " + result.message());
				helper.assertFalse(result.errors().isEmpty(), "broken file has no errors");
				helper.assertTrue(result.errors().stream().allMatch(error -> error.file().toString().equals(BROKEN)), "other files' errors: " + result.errors());
				helper.assertValueEqual(result.errors().size(), file(result, BROKEN).errors(), "listed error count");
				helper.assertValueEqual(0, file(result, FLOAT).errors(), "float error count");
				helper.assertTrue(loaded(FLOAT), "float event stopped loading");
				EditorFiles.delete(server, "ucmgametest:events/join_float", refused::set);
				EditorFiles.delete(server, BROKEN, first -> EditorFiles.delete(server, FLOAT, deleted::set));
			})
			.thenWaitUntil(() -> helper.assertTrue(deleted.get() != null, "waiting for the delete reload"))
			.thenExecute(() -> {
				helper.assertFalse(refused.get().ok(), "deleted a mod file");
				helper.assertTrue(loaded("ucmgametest:events/join_float"), "mod file is gone");
				EditorFiles.Result result = deleted.get();
				helper.assertTrue(result.ok(), "delete failed: " + result.message());
				helper.assertFalse(Files.exists(EditorFiles.path(server, FLOAT)) || Files.exists(EditorFiles.path(server, BROKEN)), "files still on disk");
				helper.assertTrue(result.files().stream().noneMatch(file -> file.id().equals(FLOAT) || file.id().equals(BROKEN)), "deleted files still listed");
				helper.assertFalse(loaded(FLOAT), "deleted event still loaded");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void needsPermission(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		helper.assertFalse(EditorFiles.allowed(player), "mock player is an op");
		String id = "ucmgametest:events/editor_guarded";
		Path path = EditorFiles.path(server, id);
		List<EditorFiles.Result> results = new ArrayList<>();
		EditorFiles.save(player, id, FLOAT_JSON, results::add);
		helper.assertFalse(Files.exists(path), "non-op save wrote a file");
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, FLOAT_JSON);
			EditorFiles.delete(player, id, results::add);
			helper.assertTrue(Files.exists(path), "non-op delete removed the file");
			Files.delete(path);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		helper.assertTrue(results.isEmpty(), "non-op got a reply: " + results);
		helper.succeed();
	}

	@GameTest(template = "empty", batch = "ucm_editor", timeoutTicks = 200)
	public static void saveGoal(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>(), rejected = new AtomicReference<>(), deleted = new AtomicReference<>();
		EditorFiles.save(server, GOAL, GOAL_JSON, saved::set);
		EditorFiles.save(server, "ucmgametest:stuff/editor_goal", GOAL_JSON, rejected::set);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the goal save reload"))
			.thenExecute(() -> {
				EditorFiles.Result result = saved.get();
				helper.assertTrue(result.ok(), "goal save failed: " + result.message());
				helper.assertTrue(result.errors().isEmpty(), "unexpected errors: " + result.errors());
				helper.assertTrue(file(result, GOAL).editable(), "saved goal isn't editable");
				helper.assertFalse(rejected.get().ok(), "saved into an unknown folder");
				helper.assertValueEqual("ucm.editor.bad_id", rejected.get().message(), "unknown folder message");
				Sheep sheep = helper.spawn(EntityType.SHEEP, 1, 1, 1);
				helper.assertTrue(Scripts.current().goals(EntityType.SHEEP).stream().anyMatch(goal -> goal.file().equals(ResourceLocation.parse(GOAL))), "saved goal isn't loaded");
				helper.assertTrue(sheep.goalSelector.getAvailableGoals().stream().anyMatch(wrapped -> wrapped.getPriority() == 11), "sheep didn't get the goal");
				EditorFiles.delete(server, GOAL, deleted::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(deleted.get() != null, "waiting for the goal delete reload"))
			.thenExecute(() -> {
				helper.assertTrue(deleted.get().ok(), "goal delete failed: " + deleted.get().message());
				helper.assertFalse(Files.exists(EditorFiles.path(server, GOAL)), "goal is still on disk");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void starters(GameTestHelper helper) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (String folder : List.of("goals", "ai")) {
			files.put(ResourceLocation.fromNamespaceAndPath("ucmgametest", folder + "/starter"), JsonParser.parseString(Starters.of(folder)));
		}
		Scripts scripts = Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "starter errors: " + scripts.errors());
		helper.assertValueEqual(1, scripts.goals().size(), "loaded starter goals");
		helper.succeed();
	}

	private static final String SWINGS = "ucmgametest:animations/editor_swings";
	private static final String SWINGS_JSON = """
		{"format_version": "1.8.0", "animations": {
			"animation.editor_a": {"animation_length": 1, "bones": {"head": {"rotation": [10, 0, 0]}}},
			"animation.editor_b": {"animation_length": 2, "bones": {"body": {"rotation": {"0": [0, 0, 0], "1.50": ["math.sin(1)", 0, 0]}}}}}}""";

	@GameTest(template = "empty", batch = "ucm_editor", timeoutTicks = 300)
	public static void saveAnimation(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		Path pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm_swings");
		Path file = pack.resolve("data/ucmgametest/ucm/animations/editor_swings.json");
		Path copy = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm/data/ucmgametest/ucm/animations/editor_swings.json");
		Files.createDirectories(file.getParent());
		Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\": {\"pack_format\": 48, \"description\": \"\"}}");
		Files.writeString(file, SWINGS_JSON);
		server.getPackRepository().reload();
		List<String> packs = new ArrayList<>(server.getPackRepository().getSelectedIds());
		packs.add("file/ucm_swings");
		AtomicReference<Boolean> ready = new AtomicReference<>();
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		server.reloadResources(packs).whenComplete((done, error) -> ready.set(error == null));
		String edited = "{\"animation_length\": 1, \"bones\": {\"head\": {\"rotation\": [45, 0, 0]}}}";
		JsonElement other = JsonParser.parseString(SWINGS_JSON).getAsJsonObject().getAsJsonObject("animations").get("animation.editor_b");
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				List<EditorFiles.Result> refused = new ArrayList<>();
				EditorFiles.saveAnimation(server, "ucmgametest:animations/../../../x", "animation.editor_a", edited, "", refused::add);
				EditorFiles.saveAnimation(server, "ucmgametest:moves/editor_swings", "animation.editor_a", edited, "", refused::add);
				EditorFiles.saveAnimation(server, SWINGS, "animation.nope", edited, "", refused::add);
				EditorFiles.saveAnimation(server, SWINGS, "animation.editor_a", "{\"bones\": {\"head\": {\"rotation\": [1]}}}", "", refused::add);
				EditorFiles.saveAnimation(server, SWINGS, "animation.editor_a", "{\"bones\": ", "", refused::add);
				EditorFiles.saveAnimation(server, SWINGS, "animation.editor_a", edited, edited, refused::add);
				EditorFiles.saveAnimation(server, SWINGS, "animation.editor_a", edited, "null", refused::add);
				ServerPlayer player = helper.makeMockServerPlayerInLevel();
				EditorFiles.saveAnimation(player, SWINGS, "animation.editor_a", edited, "", refused::add);
				player.discard();
				helper.assertValueEqual(List.of("ucm.editor.not_found", "ucm.editor.not_found", "ucm.editor.bad_animation", "ucm.editor.bad_animation", "ucm.editor.bad_json", "ucm.editor.changed_on_disk", "ucm.editor.changed_on_disk", "ucm.editor.no_permission"),
					refused.stream().map(EditorFiles.Result::message).toList(), "reject messages");
				helper.assertValueEqual(SWINGS_JSON, read(file), "file after refused saves");
				EditorFiles.saveAnimation(server, SWINGS, "animation.editor_a", edited, "", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> {
				helper.assertTrue(saved.get().ok() && saved.get().message().equals("ucm.editor.saved"), "save failed: " + saved.get().message());
				JsonElement written = JsonParser.parseString(read(file)).getAsJsonObject().get("animations");
				helper.assertValueEqual(JsonParser.parseString(edited), written.getAsJsonObject().get("animation.editor_a"), "saved animation");
				helper.assertValueEqual(other.toString(), written.getAsJsonObject().get("animation.editor_b").toString(), "the other animation");
				helper.assertFalse(Files.exists(copy), "also wrote a copy to the ucm pack");
				Vector3f head = new Vector3f();
				Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_a")).bones().get("head").rotation().sample(0, new MolangContext(), head);
				helper.assertTrue(Math.abs(head.x - Math.toRadians(45)) < 1e-4, "the reload still has the old pose");
				saved.set(null);
				EditorFiles.saveAnimation(server, SWINGS, "animation.editor_a.first_person", edited, "null", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the new animation"))
			.thenExecute(() -> {
				helper.assertTrue(saved.get().ok(), "new animation refused: " + saved.get().message());
				helper.assertTrue(Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_a.first_person")) != null, "new animation didn't load");
				helper.assertValueEqual(3, JsonParser.parseString(read(file)).getAsJsonObject().getAsJsonObject("animations").size(), "animations in the file");
			})
			.thenSucceed();
	}

	private static final String POKE = "ucmgametest:moves/editor_poke";

	@GameTest(template = "empty", batch = "ucm_editor_move", timeoutTicks = 300)
	public static void saveMove(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		Path pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm_pokes");
		Path file = pack.resolve("data/ucmgametest/ucm/moves/editor_poke.json");
		String old = "{\"cooldown\": 4, \"phases\": [{\"name\": \"poke\", \"duration\": 3, \"hit\": {\"shape\": \"arc\", \"range\": 3}}]}";
		String edited = old.replace("\"range\": 3", "\"range\": 5.5");
		Files.createDirectories(file.getParent());
		Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\": {\"pack_format\": 48, \"description\": \"\"}}");
		Files.writeString(file, old);
		server.getPackRepository().reload();
		List<String> packs = new ArrayList<>(server.getPackRepository().getSelectedIds());
		packs.add("file/ucm_pokes");
		AtomicReference<Boolean> ready = new AtomicReference<>();
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		server.reloadResources(packs).whenComplete((done, error) -> ready.set(error == null));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				List<EditorFiles.Result> refused = new ArrayList<>();
				EditorFiles.saveMove(server, SWINGS, edited, "", refused::add);
				EditorFiles.saveMove(server, POKE, old.replace("\"range\": 3", "\"range\": -1"), old, refused::add);
				EditorFiles.saveMove(server, POKE, "[", old, refused::add);
				EditorFiles.saveMove(server, POKE, edited, edited.replace("5.5", "4"), refused::add);
				ServerPlayer player = helper.makeMockServerPlayerInLevel();
				EditorFiles.saveMove(player, POKE, edited, old, refused::add);
				player.discard();
				helper.assertValueEqual(List.of("ucm.editor.bad_move", "ucm.editor.bad_json", "ucm.editor.changed_on_disk", "ucm.editor.no_permission"),
					refused.stream().skip(1).map(EditorFiles.Result::message).toList(), "reject messages");
				helper.assertValueEqual("ucm.editor.not_found", refused.getFirst().message(), "saving over an animation");
				helper.assertValueEqual(old, read(file), "file after refused saves");
				EditorFiles.saveMove(server, POKE, edited, old, saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.saved", saved.get().message(), "message");
				helper.assertValueEqual(JsonParser.parseString(edited), JsonParser.parseString(read(file)), "saved file");
				helper.assertValueEqual(5.5F, Scripts.current().moves().move(ResourceLocation.parse("ucmgametest:editor_poke")).phases().getFirst().hit().area().range(), "range in the game");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_copy", timeoutTicks = 300)
	public static void saveAnimationCopy(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		Path copy = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm/data/ucmgametest/ucm/animations/test.json");
		List<String> packs = new ArrayList<>(server.getPackRepository().getSelectedIds());
		packs.remove("file/ucm");
		AtomicReference<Boolean> off = new AtomicReference<>(), cleaned = new AtomicReference<>();
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		String mine = "{\"animation_length\": 3, \"bones\": {}}", edited = "{\"animation_length\": 1, \"bones\": {\"head\": {\"rotation\": [45, 0, 0]}}}";
		server.reloadResources(packs).whenComplete((done, error) -> off.set(error == null));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(off.get() != null, "waiting for the pack to turn off"))
			.thenExecute(() -> {
				try {
					Files.createDirectories(copy.getParent());
					Files.writeString(copy, "{\"animations\": {\"animation.mine\": " + mine + "}}");
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				EditorFiles.saveAnimation(server, "ucmgametest:animations/test", "animation.test.once", edited, "", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> {
				JsonObject written = JsonParser.parseString(read(copy)).getAsJsonObject().getAsJsonObject("animations");
				try {
					Files.delete(copy);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((done, error) -> cleaned.set(error == null));
				helper.assertValueEqual("ucm.editor.copied", saved.get().message(), "message");
				helper.assertValueEqual(JsonParser.parseString(mine), written.get("animation.mine"), "the animation that was already there");
				helper.assertValueEqual(JsonParser.parseString(edited), written.get("animation.test.once"), "saved animation");
				helper.assertTrue(written.has("animation.test.loop"), "the jar's other animation is missing");
			})
			.thenWaitUntil(() -> helper.assertTrue(cleaned.get() != null, "waiting for the cleanup reload"))
			.thenSucceed();
	}

	private static String read(Path file) {
		try {
			return Files.readString(file);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
