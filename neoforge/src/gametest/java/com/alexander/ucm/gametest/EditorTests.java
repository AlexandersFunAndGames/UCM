package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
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
}
