package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.editor.anim.MobAttack;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.EditorErrorsPayload;
import com.alexander.ucm.neoforge.EditorRowCheckPayload;
import com.alexander.ucm.neoforge.EditorRowsPayload;
import com.alexander.ucm.neoforge.EditorSectionPayload;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.store.Table;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.players.ServerOpList;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.apache.commons.io.FileUtils;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

// reloads swap every loaded event, these tests stay out of the default batch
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

	private static final String RENAME_FROM = "ucmgametest:functions/editor_old";
	private static final String RENAME_TO = "ucmgametest:functions/editor_new";
	private static final String TAKEN = "ucmgametest:functions/editor_taken";
	private static final String SHORT_USER = "ucmgametest:events/editor_short_user";
	private static final String LONG_USER = "ucmgametest:events/editor_long_user";
	private static final String BARE_USER = "ucmgametest:events/editor_bare_user";
	private static final String KEY_USER = "ucmgametest:ai/editor_key_user";
	private static final String OTHER_NAMESPACE = "ucmgametest_other:events/editor_bare";
	// same id as a file in the mod's jar, a saved copy hides that one
	private static final String HIDING = "ucmgametest:data/spawn_count";
	private static final String UNHIDING = "ucmgametest:data/editor_count";
	// odd spacing shows a move doesn't rewrite the file
	private static final String FUNCTION_JSON = """
		{"actions":   []}""";
	private static final String EXTRA_PACK = "ucmgametest_rename";

	private static boolean loaded(String id) {
		return Triggers.ENTITY_JOIN.events().all().stream().anyMatch(event -> event.file().equals(ResourceLocation.parse(id)));
	}

	private static Path path(MinecraftServer server, String id) {
		ResourceLocation file = ResourceLocation.parse(id);
		return server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm/data/" + file.getNamespace() + "/ucm/" + file.getPath() + ".json");
	}

	private static EditorFiles.File file(EditorFiles.Result result, String id) {
		return result.files().stream().filter(file -> file.id().equals(id)).findFirst()
			.orElseThrow(() -> new IllegalStateException(id + " isn't listed"));
	}

	private static void saveAnimation(MinecraftServer server, String id, String name, String json, String base, Consumer<EditorFiles.Result> reply) {
		EditorFiles.save(server, EditorFiles.PACK, List.of(new EditorFiles.Edit(id, name, json, base)), results -> reply.accept(results.getFirst()));
	}

	private static void saveAnimation(ServerPlayer player, String id, String name, String json, String base, Consumer<EditorFiles.Result> reply) {
		EditorFiles.save(player, EditorFiles.PACK, List.of(new EditorFiles.Edit(id, name, json, base)), results -> reply.accept(results.getFirst()));
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void paths(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		for (String bad : List.of("ns:../x", "..:events/x", "ns:events/../../x", "ns:/events/x", "/abs:events/x", "ns:events\\x", "NS:events/x", "ns:events/X",
			"ns:events//x", "ns:events/x/", "ns:events/./x", "ns:stuff/x", "ns:events", "events/x", "ns:events/x:y", "ns:events/" + "a".repeat(300))) {
			EditorFiles.save(server, EditorFiles.PACK, bad, FLOAT_JSON, "null", result -> helper.assertValueEqual("ucm.editor.bad_id", result.message(), "answer for " + bad));
		}
		String id = "ucmgametest:events/editor_rejected";
		Path path = path(server, id);
		List<EditorFiles.Result> results = new ArrayList<>();
		EditorFiles.save(server, EditorFiles.PACK, "ns:../x", FLOAT_JSON, "null", results::add);
		EditorFiles.save(server, EditorFiles.PACK, id, "[1, 2]", "null", results::add);
		EditorFiles.save(server, EditorFiles.PACK, id, "{\"trigger\": ", "null", results::add);
		EditorFiles.save(server, EditorFiles.PACK, id, "{\"pad\": \"" + "a".repeat(EditorFiles.MAX_JSON) + "\"}", "null", results::add);
		helper.assertValueEqual(4, results.size(), "replies");
		helper.assertValueEqual(List.of("ucm.editor.bad_id", "ucm.editor.bad_json", "ucm.editor.bad_json", "ucm.editor.too_large"),
			results.stream().map(EditorFiles.Result::message).toList(), "reject messages");
		helper.assertTrue(results.stream().noneMatch(EditorFiles.Result::ok), "a bad save says ok");
		helper.assertFalse(Files.exists(path), "a rejected save wrote " + path);
		helper.succeed();
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void refusesMovesAndWeapons(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		for (String id : List.of("ucmgametest:moves/editor_refused", "ucmgametest:weapons/editor_refused")) {
			List<EditorFiles.Result> results = new ArrayList<>();
			EditorFiles.save(server, EditorFiles.PACK, List.of(new EditorFiles.Edit(id, "", "{}", "null")), results::addAll);
			helper.assertValueEqual(List.of("ucm.editor.bad_id"), results.stream().map(EditorFiles.Result::message).toList(), "answer for " + id);
			helper.assertFalse(Files.exists(path(server, id)), "it wrote " + id);
		}
		helper.succeed();
	}

	@GameTest(template = "empty", batch = "ucm_editor", timeoutTicks = 200)
	public static void saveAndDelete(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>(), broken = new AtomicReference<>();
		AtomicReference<EditorFiles.Result> deleted = new AtomicReference<>(), refused = new AtomicReference<>();
		EditorFiles.save(server, EditorFiles.PACK, FLOAT, FLOAT_JSON, "null", saved::set);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> {
				EditorFiles.Result result = saved.get();
				helper.assertTrue(result.ok(), "save failed: " + result.message());
				helper.assertTrue(result.errors().isEmpty(), "unexpected errors: " + result.errors());
				helper.assertTrue(Files.exists(path(server, FLOAT)), "file wasn't written");
				helper.assertTrue(server.getPackRepository().getSelectedIds().contains(EditorFiles.PACK), "world pack isn't enabled");
				helper.assertTrue(file(result, FLOAT).editable(), "saved file isn't editable");
				helper.assertFalse(file(result, "ucmgametest:events/join_float").editable(), "mod file is editable");
				helper.assertTrue(loaded(FLOAT), "saved event isn't loaded");
				Sheep sheep = helper.spawnWithNoFreeWill(EntityType.SHEEP, 1, 1, 1);
				helper.assertTrue(sheep.isNoGravity(), "saved event didn't run");
				EditorFiles.save(server, EditorFiles.PACK, BROKEN, BROKEN_JSON, "null", broken::set);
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
				EditorFiles.delete(server, file(result, "ucmgametest:events/join_float").pack(), "ucmgametest:events/join_float", refused::set);
				EditorFiles.delete(server, EditorFiles.PACK, BROKEN, first -> EditorFiles.delete(server, EditorFiles.PACK, FLOAT, deleted::set));
			})
			.thenWaitUntil(() -> helper.assertTrue(deleted.get() != null, "waiting for the delete reload"))
			.thenExecute(() -> {
				helper.assertFalse(refused.get().ok(), "deleted a mod file");
				helper.assertTrue(loaded("ucmgametest:events/join_float"), "mod file is gone");
				EditorFiles.Result result = deleted.get();
				helper.assertTrue(result.ok(), "delete failed: " + result.message());
				helper.assertFalse(Files.exists(path(server, FLOAT)) || Files.exists(path(server, BROKEN)), "files still on disk");
				helper.assertTrue(result.files().stream().noneMatch(file -> file.id().equals(FLOAT) || file.id().equals(BROKEN)), "deleted files still listed");
				helper.assertFalse(loaded(FLOAT), "deleted event still loaded");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_assets", timeoutTicks = 400)
	public static void assets(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		Path assets = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm/assets/ucmgametest_assets");
		String hit = "ucmgametest_assets:sounds/hit.ogg", copy = "ucmgametest_assets:sounds/hit_copy.ogg", lang = "ucmgametest_assets:lang/en_us";
		byte[] first = {'O', 'g', 'g', 'S', 1}, second = {'O', 'g', 'g', 'S', 2};
		List<EditorFiles.Result> results = new ArrayList<>();
		EditorFiles.upload(server, EditorFiles.PACK, hit, first,
			a -> EditorFiles.upload(server, EditorFiles.PACK, hit, second,
				b -> EditorFiles.copy(server, EditorFiles.PACK, hit, copy,
					c -> EditorFiles.copy(server, EditorFiles.PACK, hit, copy,
						d -> EditorFiles.save(server, EditorFiles.PACK, lang, "{\"mine.count\": 5}", "null",
							e -> EditorFiles.save(server, EditorFiles.PACK, lang, "{\"mine.hello\": \"Hello\"}", "null",
								f -> EditorFiles.delete(server, EditorFiles.PACK, hit, g -> results.addAll(List.of(a, b, c, d, e, f, g)))))))));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertFalse(results.isEmpty(), "waiting for the files"))
			.thenExecute(() -> {
				byte[] copied;
				String sounds;
				try {
					copied = Files.readAllBytes(assets.resolve("sounds/hit_copy.ogg"));
					sounds = Files.readString(assets.resolve("sounds.json"));
					FileUtils.deleteDirectory(assets.toFile());
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				helper.assertValueEqual(List.of("ucm.editor.saved", "ucm.editor.exists", "ucm.editor.saved", "ucm.editor.exists", "ucm.editor.asset.bad_lang", "ucm.editor.saved", "ucm.editor.deleted"),
					results.stream().map(EditorFiles.Result::message).toList(), "answers");
				helper.assertTrue(Arrays.equals(first, copied), "the second upload replaced the first");
				helper.assertValueEqual(JsonParser.parseString("{\"hit_copy\": {\"sounds\": [\"ucmgametest_assets:hit_copy\"]}}"), JsonParser.parseString(sounds), "sounds.json");
				helper.assertValueEqual("mine.count", results.get(4).errors().getFirst().path(), "the bad key");
				helper.assertTrue(file(results.getLast(), copy).editable() && file(results.getLast(), lang).editable(), "assets aren't editable");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor", timeoutTicks = 400)
	public static void rename(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		Path extra = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(EXTRA_PACK);
		Path other = extra.resolve("data/ucmgametest/ucm/functions/editor_other.json");
		Path moved = other.resolveSibling("sub/editor_moved.json");
		try {
			Files.createDirectories(other.getParent());
			Files.writeString(extra.resolve("pack.mcmeta"), "{\"pack\": {\"pack_format\": 48, \"description\": \"\"}}");
			Files.writeString(other, FUNCTION_JSON);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		AtomicReference<EditorFiles.Result> ready = new AtomicReference<>(), renamed = new AtomicReference<>(), elsewhere = new AtomicReference<>();
		AtomicReference<EditorFiles.Result> copied = new AtomicReference<>(), uncovered = new AtomicReference<>();
		AtomicReference<Boolean> enabled = new AtomicReference<>();
		List<EditorFiles.Result> refused = new ArrayList<>();
		List<String> selected = new ArrayList<>(server.getPackRepository().getSelectedIds());
		server.getPackRepository().reload();
		selected.add("file/" + EXTRA_PACK);
		server.reloadResources(selected).thenRun(() -> enabled.set(true));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(enabled.get() != null, "waiting for the extra pack"))
			.thenExecute(() -> EditorFiles.save(server, EditorFiles.PACK, RENAME_FROM, FUNCTION_JSON, "null",
				a -> EditorFiles.save(server, EditorFiles.PACK, TAKEN, "{\"actions\": [], \"type\": \"editor_old\"}", "null",
					b -> EditorFiles.save(server, EditorFiles.PACK, SHORT_USER, "{\"uses\": [\"ucmgametest:editor_old\"]}", "null",
						c -> EditorFiles.save(server, EditorFiles.PACK, LONG_USER, "{\"uses\": {\"file\": \"" + RENAME_FROM + "\"}}", "null",
							d -> EditorFiles.save(server, EditorFiles.PACK, BARE_USER, "{\"actions\": [{\"type\": \"call\", \"function\": \"editor_old\"}]}", "null",
								e -> EditorFiles.save(server, EditorFiles.PACK, KEY_USER, "{\"set_priority\": {\"" + RENAME_FROM + "\": 1}}", "null",
									f -> EditorFiles.save(server, EditorFiles.PACK, OTHER_NAMESPACE, "{\"actions\": [{\"type\": \"call\", \"function\": \"editor_old\"}]}", "null", ready::set))))))))
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the files"))
			.thenExecute(() -> {
				EditorFiles.rename(player, RENAME_FROM, RENAME_TO, refused::add);
				EditorFiles.rename(server, RENAME_FROM, TAKEN, refused::add);
				EditorFiles.rename(server, LONG_USER, "ucmgametest:events/join_float", refused::add);
				EditorFiles.rename(server, "ucmgametest:events/join_float", "ucmgametest:events/editor_stolen", refused::add);
				EditorFiles.rename(server, RENAME_FROM, "ucmgametest:events/editor_new", refused::add);
				EditorFiles.rename(server, RENAME_FROM, "ucmgametest:functions/../editor_new", refused::add);
				helper.assertValueEqual(List.of("ucm.editor.no_permission", "ucm.editor.exists", "ucm.editor.exists", "ucm.editor.read_only", "ucm.editor.bad_id", "ucm.editor.bad_id"),
					refused.stream().map(EditorFiles.Result::message).toList(), "refused renames");
				helper.assertTrue(Files.exists(path(server, RENAME_FROM)) && Files.exists(path(server, TAKEN))
					&& Files.exists(path(server, LONG_USER)), "a refused rename moved a file");
				EditorFiles.rename(server, RENAME_FROM, RENAME_TO, renamed::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(renamed.get() != null, "waiting for the rename"))
			.thenExecute(() -> {
				EditorFiles.Result result = renamed.get();
				helper.assertTrue(result.ok(), "rename failed: " + result.message());
				helper.assertValueEqual(RENAME_TO, result.id(), "renamed id");
				helper.assertValueEqual(List.of(KEY_USER, BARE_USER, LONG_USER, SHORT_USER), result.used(), "files using the old id");
				helper.assertFalse(Files.exists(path(server, RENAME_FROM)), "old file is still there");
				helper.assertTrue(result.files().stream().noneMatch(file -> file.id().equals(RENAME_FROM)), "old id still listed");
				helper.assertTrue(file(result, RENAME_TO).editable(), "new id isn't editable");
				helper.assertValueEqual(FUNCTION_JSON, EditorFiles.load(server, EditorFiles.PACK, RENAME_TO).json(), "content");
				List<EditorFiles.Result> late = new ArrayList<>();
				EditorFiles.save(server, EditorFiles.PACK, RENAME_FROM, "{}", FUNCTION_JSON, late::add);
				helper.assertValueEqual("ucm.editor.not_found", late.getFirst().message(), "save under the old id");
				helper.assertFalse(Files.exists(path(server, RENAME_FROM)), "a late save brought the old file back");
				EditorFiles.rename(server, "ucmgametest:functions/editor_other", "ucmgametest:functions/sub/editor_moved", elsewhere::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(elsewhere.get() != null, "waiting for the other pack"))
			.thenExecute(() -> {
				EditorFiles.Result result = elsewhere.get();
				helper.assertTrue(result.ok(), "rename in another pack failed: " + result.message());
				helper.assertTrue(result.used().isEmpty(), "unused file has users: " + result.used());
				helper.assertTrue(Files.exists(moved) && !Files.exists(other), "file didn't stay in its pack");
				helper.assertValueEqual("file/" + EXTRA_PACK, file(result, "ucmgametest:functions/sub/editor_moved").pack(), "pack");
				String json = EditorFiles.load(server, EditorFiles.PACK, HIDING).json();
				EditorFiles.save(server, EditorFiles.PACK, HIDING, json, json, a -> {
					copied.set(a);
					EditorFiles.rename(server, HIDING, UNHIDING, uncovered::set);
				});
			})
			.thenWaitUntil(() -> helper.assertTrue(uncovered.get() != null, "waiting for the copy"))
			.thenExecute(() -> {
				EditorFiles.Result result = uncovered.get();
				helper.assertTrue(copied.get().ok() && result.ok(), "renaming a copy failed: " + copied.get().message() + " " + result.message());
				helper.assertValueEqual(EditorFiles.PACK, file(copied.get(), HIDING).pack(), "pack of the copy");
				helper.assertValueEqual(EditorFiles.PACK, file(result, UNHIDING).pack(), "pack of the renamed copy");
				helper.assertFalse(file(result, HIDING).editable(), "the mod's file isn't back");
				helper.assertValueEqual(List.of("ucmgametest:events/spawn_count"), result.used(), "files using the data key");
				try {
					for (String id : List.of(RENAME_TO, TAKEN, SHORT_USER, LONG_USER, BARE_USER, KEY_USER, OTHER_NAMESPACE, UNHIDING)) Files.delete(path(server, id));
					Files.delete(moved);
					Files.delete(moved.getParent());
					for (Path path = other.getParent(); !path.equals(extra.getParent()); path = path.getParent()) {
						Files.deleteIfExists(path.resolve("pack.mcmeta"));
						Files.delete(path);
					}
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				List<String> left = new ArrayList<>(server.getPackRepository().getSelectedIds());
				left.remove("file/" + EXTRA_PACK);
				server.getPackRepository().reload();
				enabled.set(null);
				server.reloadResources(left).thenRun(() -> enabled.set(true));
			})
			.thenWaitUntil(() -> helper.assertTrue(enabled.get() != null, "waiting for the cleanup reload"))
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void needsPermission(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		helper.assertFalse(EditorFiles.allowed(player), "mock player is an op");
		String id = "ucmgametest:events/editor_guarded";
		Path path = path(server, id);
		List<EditorFiles.Result> results = new ArrayList<>();
		EditorFiles.save(player, EditorFiles.PACK, id, FLOAT_JSON, "null", results::add);
		helper.assertFalse(Files.exists(path), "non-op save wrote a file");
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, FLOAT_JSON);
			EditorFiles.delete(player, EditorFiles.PACK, id, results::add);
			helper.assertTrue(Files.exists(path), "non-op delete removed the file");
			Files.delete(path);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		helper.assertValueEqual(List.of("ucm.editor.no_permission", "ucm.editor.no_permission"), results.stream().map(EditorFiles.Result::message).toList(), "non-op replies");
		helper.succeed();
	}

	@GameTest(template = "empty", batch = "ucm_editor", timeoutTicks = 200)
	public static void saveGoal(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>(), rejected = new AtomicReference<>(), deleted = new AtomicReference<>();
		EditorFiles.save(server, EditorFiles.PACK, GOAL, GOAL_JSON, "null", saved::set);
		EditorFiles.save(server, EditorFiles.PACK, "ucmgametest:stuff/editor_goal", GOAL_JSON, "null", rejected::set);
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
				EditorFiles.delete(server, EditorFiles.PACK, GOAL, deleted::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(deleted.get() != null, "waiting for the goal delete reload"))
			.thenExecute(() -> {
				helper.assertTrue(deleted.get().ok(), "goal delete failed: " + deleted.get().message());
				helper.assertFalse(Files.exists(path(server, GOAL)), "goal is still on disk");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void checkUnsaved(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		Scripts before = Scripts.current();
		String id = "ucmgametest:events/unsaved", json = """
			{"trigger": "entity_tick", "actions": [{"type": "set", "property": "motion", "of": "$this", "value": %s}]}""";
		helper.assertValueEqual(List.of("actions[0].value"), EditorFiles.check(server, EditorFiles.PACK, id, json.formatted(5)).stream().map(LoadError::path).toList(), "error paths");
		helper.assertValueEqual(List.of(), EditorFiles.check(server, EditorFiles.PACK, id, json.formatted("{\"type\": \"vec3\"}")), "errors of a good script");
		helper.assertTrue(Scripts.current() == before, "checking swapped the scripts");
		helper.assertFalse(Files.exists(path(server, id)), "checking wrote the file");
		helper.succeed();
	}

	private static final String ATTACK = "ucmgametest:attacks/editor_attack";

	@GameTest(template = "empty", batch = "ucm_editor", timeoutTicks = 200)
	public static void saveAttack(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ResourceLocation attack = ResourceLocation.parse("ucmgametest:editor_attack");
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>(), deleted = new AtomicReference<>();
		EditorFiles.save(server, EditorFiles.PACK, ATTACK, """
			{"input": "key_4", "holding": ["minecraft:feather"], "start": [{"type": "play_animation", "of": "$this", "animation": "ucmgametest:attack.poke"}]}""", "null", saved::set);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> {
				helper.assertTrue(saved.get().ok(), "save failed: " + saved.get().message());
				helper.assertValueEqual(List.of(), saved.get().errors(), "errors of the saved attack");
				helper.assertTrue(Files.exists(path(server, ATTACK)), "file wasn't written");
				helper.assertTrue(Scripts.current().attacks().attack(attack) != null, "saved attack isn't loaded");
				helper.assertValueEqual(Move.Trigger.KEY_4, Scripts.current().attacks().attack(attack).input(), "input of the saved attack");
				EditorFiles.delete(server, EditorFiles.PACK, ATTACK, deleted::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(deleted.get() != null, "waiting for the delete reload"))
			.thenExecute(() -> {
				helper.assertTrue(deleted.get().ok(), "delete failed: " + deleted.get().message());
				helper.assertFalse(Files.exists(path(server, ATTACK)), "file is still on disk");
				helper.assertTrue(Scripts.current().attacks().attack(attack) == null, "deleted attack is still loaded");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor", timeoutTicks = 200)
	public static void renameAttack(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String from = "ucm:attacks/editor_first", to = "ucm:attacks/editor_opener", start = "\"start\": [{\"type\": \"play_animation\", \"of\": \"$this\", \"animation\": \"ucmgametest:attack.poke\"}]}";
		String follows = "ucmgametest:attacks/editor_follows", listed = "ucmgametest:attacks/editor_listed", starts = "ucmgametest:events/editor_starts";
		String named = "ucmgametest:attacks/editor_named", activity = "ucmgametest:ai/editor_activity";
		AtomicReference<EditorFiles.Result> ready = new AtomicReference<>(), renamed = new AtomicReference<>();
		EditorFiles.save(server, EditorFiles.PACK, from, "{\"input\": \"key_4\", " + start, "null",
			a -> EditorFiles.save(server, EditorFiles.PACK, follows, "{\"after\": \"editor_first\", " + start, "null",
				b -> EditorFiles.save(server, EditorFiles.PACK, listed, "{\"after\": [\"ucmgametest:poke\", \"editor_first\"], " + start, "null",
					c -> EditorFiles.save(server, EditorFiles.PACK, starts, "{\"actions\": [{\"type\": \"start_attack\", \"of\": \"$this\", \"attack\": \"editor_first\"}]}", "null",
						d -> EditorFiles.save(server, EditorFiles.PACK, named, "{\"name\": \"editor_first\", \"input\": \"key_4\", " + start, "null",
							e -> EditorFiles.save(server, EditorFiles.PACK, activity, "{\"brain\": {\"activities\": {\"idle\": {\"after\": \"editor_first\"}}}}", "null", ready::set))))));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the files"))
			.thenExecute(() -> EditorFiles.rename(server, from, to, renamed::set))
			.thenWaitUntil(() -> helper.assertTrue(renamed.get() != null, "waiting for the rename"))
			.thenExecute(() -> {
				EditorFiles.Result result = renamed.get();
				try {
					for (String id : List.of(to, follows, listed, starts, named, activity)) Files.delete(path(server, id));
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				ScriptReloadListener.reload(server);
				helper.assertTrue(result.ok(), "rename failed: " + result.message());
				helper.assertValueEqual(List.of(follows, listed, starts), result.used(), "files using the old attack");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void checkAttack(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		// heavy's animation only has a windup window
		String json = """
			{"input": "click", "after": {"attack": "ucmgametest:heavy", "window": "%s"}, "can_start": {"type": "and", "a": true, "b": %s},
				"start": [{"type": "play_animation", "of": "$this", "animation": "ucmgametest:attack.heavy", "first_person": "ucmgametest:attack.poke"}]}""";
		String sprinting = "{\"type\": \"get\", \"property\": \"is_sprinting\", \"of\": \"$this\"}", stored = "{\"type\": \"has_data\", \"key\": \"mana\", \"of\": \"$this\"}";
		helper.assertValueEqual(List.of(), EditorFiles.check(server, EditorFiles.PACK, ATTACK, json.formatted("windup", sprinting)), "errors of a good attack");
		helper.assertValueEqual(List.of("after"), EditorFiles.check(server, EditorFiles.PACK, ATTACK, json.formatted("combo", sprinting)).stream().map(LoadError::path).toList(), "error paths of a window that isn't there");
		helper.assertValueEqual(List.of("can_start.b"), EditorFiles.check(server, EditorFiles.PACK, ATTACK, json.formatted("windup", stored)).stream().map(LoadError::path).toList(), "error paths of a server only block");
		// a reload only knows the animations in its own files
		Scripts reloaded = Scripts.load(Map.of(ResourceLocation.parse(ATTACK), JsonParser.parseString(json.formatted("windup", sprinting))), Side.SERVER, server.registryAccess());
		helper.assertTrue(reloaded.errors().stream().anyMatch(error -> error.path().equals("start[0].first_person")), "a deleted animation still counts: " + reloaded.errors());
		helper.succeed();
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void checkFollower(GameTestHelper helper) {
		// viewed has a first_person
		String follower = """
			{"input": "click", "after": {"attack": "ucmgametest:viewed", "window": "windup"}, "start": []}""";
		helper.assertValueEqual(List.of(), EditorFiles.check(helper.getLevel().getServer(), EditorFiles.PACK, ATTACK, follower), "errors of an attack after one with a first person");
		helper.succeed();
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
			"animation.editor_b": {"animation_length": 2, "bones": {"body": {"rotation": {"0": [0, 0, 0], "1.50": ["math.sin(1)", 0, 0]}}}}},
		"ucm": {"animation.editor_a": {"events": {"0.50": [{"type": "heal", "of": "$this", "amount": 1}]}}}}""";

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
				saveAnimation(server, "ucmgametest:animations/../../../x", "animation.editor_a", edited, "", refused::add);
				saveAnimation(server, "ucmgametest:moves/editor_swings", "animation.editor_a", edited, "", refused::add);
				saveAnimation(server, SWINGS, "animation.nope", edited, "", refused::add);
				saveAnimation(server, SWINGS, "animation.editor_a", "{\"bones\": {\"head\": {\"rotation\": [1]}}}", "", refused::add);
				saveAnimation(server, SWINGS, "animation.editor_a", "{\"bones\": ", "", refused::add);
				saveAnimation(server, SWINGS, "animation.editor_a", edited, edited, refused::add);
				saveAnimation(server, SWINGS, "animation.editor_a", edited, "null", refused::add);
				ServerPlayer player = helper.makeMockServerPlayerInLevel();
				saveAnimation(player, SWINGS, "animation.editor_a", edited, "", refused::add);
				player.discard();
				helper.assertValueEqual(List.of("ucm.editor.not_found", "ucm.editor.not_found", "ucm.editor.bad_animation", "ucm.editor.bad_animation", "ucm.editor.bad_json", "ucm.editor.changed_on_disk", "ucm.editor.changed_on_disk", "ucm.editor.no_permission"),
					refused.stream().map(EditorFiles.Result::message).toList(), "reject messages");
				helper.assertValueEqual(SWINGS_JSON, read(file), "file after refused saves");
				saveAnimation(server, SWINGS, "animation.editor_a", edited, "", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> {
				helper.assertTrue(saved.get().ok() && saved.get().message().equals("ucm.editor.saved"), "save failed: " + saved.get().message());
				JsonElement written = JsonParser.parseString(read(file)).getAsJsonObject().get("animations");
				helper.assertValueEqual(JsonParser.parseString(edited), written.getAsJsonObject().get("animation.editor_a"), "saved animation");
				helper.assertValueEqual(other.toString(), written.getAsJsonObject().get("animation.editor_b").toString(), "the other animation");
				helper.assertValueEqual(JsonParser.parseString(SWINGS_JSON).getAsJsonObject().get("ucm"), JsonParser.parseString(read(file)).getAsJsonObject().get("ucm"), "events in the file");
				helper.assertFalse(Files.exists(copy), "also wrote a copy to the ucm pack");
				Vector3f head = new Vector3f();
				Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_a")).bones().get("head").rotation().sample(0, new MolangContext(), head);
				helper.assertTrue(Math.abs(head.x - Math.toRadians(45)) < 1e-4, "the reload still has the old pose");
				saved.set(null);
				saveAnimation(server, SWINGS, "animation.editor_a.first_person", edited, "null", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the new animation"))
			.thenExecute(() -> {
				helper.assertTrue(saved.get().ok(), "new animation refused: " + saved.get().message());
				helper.assertTrue(Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_a.first_person")) != null, "new animation didn't load");
				helper.assertValueEqual(3, JsonParser.parseString(read(file)).getAsJsonObject().getAsJsonObject("animations").size(), "animations in the file");
			})
			.thenSucceed();
	}

	private static final String ROWS_JSON = """
		{"format_version": "1.8.0", "mine": [1, 2], "animations": {
			"animation.%1$s_a": {"animation_length": 1, "bones": {"head": {"rotation": {"0.50": ["math.sin(1)", 0, 0]}}}},
			"animation.%1$s_b": {"animation_length": 2, "bones": {}}},
		"ucm": {"animation.%1$s_b": {"evnts": 1, "carry": {"from": 0.5, "to": 1}}}}""";

	private static void saveRows(MinecraftServer server, String id, String name, String json, String base, Consumer<EditorFiles.Result> reply) {
		EditorFiles.save(server, EditorFiles.PACK, List.of(new EditorFiles.Edit(id, name, json, base, true)), results -> reply.accept(results.getFirst()));
	}

	private static Path rowsFile(MinecraftServer server, String name, AtomicReference<Boolean> ready) throws IOException {
		Path pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm_" + name);
		Path file = pack.resolve("data/ucmgametest/ucm/animations/" + name + ".json");
		Files.createDirectories(file.getParent());
		Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\": {\"pack_format\": 48, \"description\": \"\"}}");
		Files.writeString(file, ROWS_JSON.formatted(name));
		server.getPackRepository().reload();
		List<String> packs = new ArrayList<>(server.getPackRepository().getSelectedIds());
		packs.add("file/ucm_" + name);
		server.reloadResources(packs).whenComplete((done, error) -> ready.set(error == null));
		return file;
	}

	@GameTest(template = "empty", batch = "ucm_editor_rows", timeoutTicks = 300)
	public static void saveRows(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		AtomicReference<Boolean> ready = new AtomicReference<>();
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		Path file = rowsFile(server, "editor_rows", ready);
		JsonObject before = JsonParser.parseString(read(file)).getAsJsonObject();
		String id = "ucmgametest:animations/editor_rows", name = "animation.editor_rows_a", rows = "{\"carry\": [{\"from\": 0.25, \"to\": 0.5}]}";
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				List<EditorFiles.Result> refused = new ArrayList<>();
				saveRows(server, id, "animation.nope", rows, "", refused::add);
				saveRows(server, id, name, "[]", "", refused::add);
				helper.assertValueEqual(List.of("ucm.editor.bad_rows", "ucm.editor.bad_json"), refused.stream().map(EditorFiles.Result::message).toList(), "reject messages");
				saveRows(server, id, name, rows, "{}", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.saved", saved.get().message(), "message");
				JsonObject expected = before.deepCopy();
				expected.getAsJsonObject("ucm").add(name, JsonParser.parseString(rows));
				helper.assertValueEqual(expected, JsonParser.parseString(read(file)), "file with the rows");
				helper.assertValueEqual(1, Scripts.current().animationCarries().get(ResourceLocation.parse("ucmgametest:editor_rows_a")).size(), "rows in the game");
				saved.set(null);
				saveRows(server, id, name, "{}", rows, saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the second reload"))
			.thenExecute(() -> helper.assertValueEqual(before, JsonParser.parseString(read(file)), "file without them again"))
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_rows_stale", timeoutTicks = 300)
	public static void saveRowsChanged(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		AtomicReference<Boolean> ready = new AtomicReference<>();
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		Path file = rowsFile(server, "editor_stale_rows", ready);
		String id = "ucmgametest:animations/editor_stale_rows", name = "animation.editor_stale_rows_b", rows = "{\"carry\": [{\"from\": 0.25, \"to\": 0.5}]}";
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				JsonObject opened = JsonParser.parseString(read(file)).getAsJsonObject();
				String base = opened.getAsJsonObject("ucm").get(name).toString();
				opened.getAsJsonObject("ucm").getAsJsonObject(name).addProperty("evnts", 2);
				try {
					Files.writeString(file, opened.toString());
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				List<EditorFiles.Result> refused = new ArrayList<>();
				saveRows(server, id, name, rows, base, refused::add);
				helper.assertValueEqual(EditorFiles.CHANGED, refused.getFirst().message(), "message");
				helper.assertValueEqual(opened.toString(), read(file), "file after the refused save");
				saveRows(server, id, name, rows, "", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> helper.assertValueEqual(JsonParser.parseString(rows), JsonParser.parseString(read(file)).getAsJsonObject().getAsJsonObject("ucm").get(name), "rows after the second save"))
			.thenSucceed();
	}

	// the copy from the mod jar lands on a file the disabled ucm pack already has
	@GameTest(template = "empty", batch = "ucm_editor_copy", timeoutTicks = 300)
	public static void saveAnimationCopy(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		Path copy = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm/data/ucmgametest/ucm/animations/events.json");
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
					Files.writeString(copy, "{\"animations\": {\"animation.mine\": " + mine + ", \"animation.events.once\": " + mine + "}}");
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				saveAnimation(server, "ucmgametest:animations/events", "animation.events.slam", edited, "", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> {
				JsonObject root = JsonParser.parseString(read(copy)).getAsJsonObject(), written = root.getAsJsonObject("animations");
				try {
					Files.delete(copy);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((done, error) -> cleaned.set(error == null));
				helper.assertValueEqual("ucm.editor.copied", saved.get().message(), "message");
				helper.assertValueEqual(JsonParser.parseString(mine), written.get("animation.mine"), "the animation that was already there");
				helper.assertValueEqual(JsonParser.parseString(edited), written.get("animation.events.slam"), "saved animation");
				helper.assertTrue(written.has("animation.events.loop"), "the jar's other animation is missing");
				helper.assertValueEqual(JsonParser.parseString(mine), written.get("animation.events.once"), "the one both have");
				helper.assertTrue(root.has("ucm"), "the events didn't come along");
				helper.assertValueEqual(Set.of("animation.events.slam", "animation.events.loop"), root.getAsJsonObject("ucm").keySet(), "animations with events in the copy");
			})
			.thenWaitUntil(() -> helper.assertTrue(cleaned.get() != null, "waiting for the cleanup reload"))
			.thenSucceed();
	}

	private static final String NEW = "ucmgametest:animations/editor_new";

	@GameTest(template = "empty", batch = "ucm_editor_new", timeoutTicks = 300)
	public static void newAnimation(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		Path path = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm/data/ucmgametest/ucm/animations/editor_new.json");
		String empty = "{\"animation_length\": 1, \"bones\": {}}", keyed = "{\"animation_length\": 1, \"bones\": {\"head\": {\"rotation\": [45, 0, 0]}}}";
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		AtomicReference<Boolean> cleaned = new AtomicReference<>();
		List<EditorFiles.Result> refused = new ArrayList<>();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		saveAnimation(player, NEW, "animation.editor_new_a", empty, "null", refused::add);
		player.discard();
		saveAnimation(server, NEW, "animation.editor_new_a", empty, "", refused::add);
		saveAnimation(server, NEW, "animation.Bad Name", empty, "null", refused::add);
		saveAnimation(server, NEW, "animation.test.once", empty, "null", refused::add);
		for (String bad : List.of("ucmgametest:animations/../events/x", "ucmgametest:animations/../../../x", "ucmgametest:animations//x", "../x:animations/x", "ucmgametest:events/x", "ucmgametest:animationsx/x", "ucmgametest:animations/")) {
			saveAnimation(server, bad, "animation.editor_new_a", empty, "null", refused::add);
		}
		helper.assertValueEqual(List.of("ucm.editor.no_permission", "ucm.editor.not_found", "ucm.editor.bad_animation", "ucm.editor.name_taken"), refused.stream().limit(4).map(EditorFiles.Result::message).toList(), "reject messages");
		helper.assertTrue(refused.size() == 11 && refused.stream().skip(4).allMatch(result -> result.message().equals("ucm.editor.bad_id")), "bad ids: " + refused.stream().map(EditorFiles.Result::message).toList());
		helper.assertFalse(Files.exists(path), "a refused save wrote " + path);
		saveAnimation(server, NEW, "animation.editor_new_a", empty, "null", saved::set);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the new file"))
			.thenExecute(() -> {
				helper.assertTrue(saved.get().ok() && saved.get().message().equals("ucm.editor.saved"), "new file refused: " + saved.get().message());
				helper.assertTrue(saved.get().errors().isEmpty(), "an empty animation has errors: " + saved.get().errors());
				helper.assertValueEqual(1F, Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_new_a")).length(), "length in the game");
				saved.set(null);
				saveAnimation(server, NEW, "animation.editor_new_b", keyed, "null", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the second one"))
			.thenExecute(() -> {
				JsonObject written = JsonParser.parseString(read(path)).getAsJsonObject().getAsJsonObject("animations");
				helper.assertTrue(saved.get().ok(), "second one refused: " + saved.get().message());
				helper.assertValueEqual(JsonParser.parseString(empty), written.get("animation.editor_new_a"), "the first animation");
				helper.assertValueEqual(JsonParser.parseString(keyed), written.get("animation.editor_new_b"), "the second animation");
				helper.assertTrue(Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_new_b")) != null, "second one didn't load");
				try {
					Files.delete(path);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((done, error) -> cleaned.set(error == null));
			})
			.thenWaitUntil(() -> helper.assertTrue(cleaned.get() != null, "waiting for the cleanup reload"))
			.thenSucceed();
	}

	// the disabled ucm pack has files nothing else has
	@GameTest(template = "empty", batch = "ucm_editor_off", timeoutTicks = 400)
	public static void savesOverTurnedOffPack(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		Path data = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm/data/ucmgametest/ucm");
		Path animations = data.resolve("animations/editor_off.json"), event = data.resolve("events/editor_off.json");
		String id = "ucmgametest:animations/editor_off", name = "animation.editor_off", eventId = "ucmgametest:events/editor_off";
		String mine = "{\"animation_length\": 3, \"bones\": {}}", edited = "{\"animation_length\": 1, \"bones\": {}}";
		String bats = FLOAT_JSON.replace("sheep", "bat"), parrots = FLOAT_JSON.replace("sheep", "parrot");
		List<String> packs = new ArrayList<>(server.getPackRepository().getSelectedIds());
		packs.remove("file/ucm");
		AtomicReference<Boolean> off = new AtomicReference<>(), cleaned = new AtomicReference<>();
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		server.reloadResources(packs).whenComplete((done, error) -> off.set(error == null));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(off.get() != null, "waiting for the pack to turn off"))
			.thenExecute(() -> {
				List<EditorFiles.Result> refused = new ArrayList<>();
				try {
					Files.createDirectories(animations.getParent());
					Files.createDirectories(event.getParent());
					Files.writeString(animations, "{\"animations\": {\"" + name + "\": " + mine + "}}");
					EditorFiles.save(server, EditorFiles.PACK, eventId, parrots, bats, refused::add);
					Files.writeString(event, bats);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				saveAnimation(server, id, name, edited, "null", refused::add);
				helper.assertValueEqual(List.of("ucm.editor.not_found", "ucm.editor.changed_on_disk"), refused.stream().map(EditorFiles.Result::message).toList(), "reject messages");
				saveAnimation(server, id, name, edited, "", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the overwrite"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.saved", saved.get().message(), "overwriting the animation");
				helper.assertValueEqual(JsonParser.parseString(edited), JsonParser.parseString(read(animations)).getAsJsonObject().getAsJsonObject("animations").get(name), "saved animation");
				helper.assertValueEqual(1F, Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_off")).length(), "length in the game");
				off.set(null);
				server.reloadResources(packs).whenComplete((done, error) -> off.set(error == null));
			})
			.thenWaitUntil(() -> helper.assertTrue(off.get() != null, "waiting for the pack to turn off again"))
			.thenExecute(() -> {
				saved.set(null);
				EditorFiles.save(server, EditorFiles.PACK, eventId, parrots, "", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the event"))
			.thenExecute(() -> {
				String written = read(event);
				try {
					Files.delete(animations);
					Files.delete(event);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((done, error) -> cleaned.set(error == null));
				helper.assertValueEqual("ucm.editor.saved", saved.get().message(), "overwriting the event");
				helper.assertValueEqual(JsonParser.parseString(parrots), JsonParser.parseString(written), "saved event");
			})
			.thenWaitUntil(() -> helper.assertTrue(cleaned.get() != null, "waiting for the cleanup reload"))
			.thenSucceed();
	}

	// ids, tags and lists all resolve to entity types, only attack names written in start count
	@GameTest(template = "empty", batch = "ucm_editor")
	public static void mobAttacks(GameTestHelper helper) {
		String json = """
			{"entities": ["minecraft:pig", "#minecraft:skeletons"], "priority": 1, "can_start": false, "phases": [
				{"name": "windup", "duration": 0.5, "start": [{"type": "if", "condition": true, "then": [{"type": "play_animation", "of": "$this", "animation": "ucmgametest:test.once"}]}]},
				{"name": "hit", "until": true, "start": [{"type": "play_animation", "of": "$this", "animation": "$phase"}], "tick": [{"type": "play_animation", "of": "$this", "animation": "ucmgametest:test.loop"}]}]}""";
		Scripts scripts = Scripts.load(Map.of(ResourceLocation.parse("ucmgametest:goals/editor_attack"), JsonParser.parseString(json)), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "errors: " + scripts.errors());
		MobAttack attack = MobAttack.of(scripts).getFirst();
		helper.assertTrue(attack.types().containsAll(List.of(EntityType.PIG, EntityType.SKELETON, EntityType.STRAY)) && !attack.types().contains(EntityType.ZOMBIE), "types: " + attack.types());
		helper.assertValueEqual(List.of(new MobAttack.Phase("windup", 0.5F, List.of(ResourceLocation.parse("ucmgametest:test.once"))), new MobAttack.Phase("hit", 0, List.of())), attack.phases(), "phases");
		helper.succeed();
	}

	private static AtomicReference<Boolean> addPack(MinecraftServer server, String name, Map<String, String> files) {
		Path pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(name);
		try {
			Files.createDirectories(pack);
			Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\": {\"pack_format\": 48, \"description\": \"\"}}");
			for (Map.Entry<String, String> file : files.entrySet()) {
				Path path = pack.resolve(file.getKey());
				Files.createDirectories(path.getParent());
				Files.writeString(path, file.getValue());
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		server.getPackRepository().reload();
		List<String> packs = new ArrayList<>(server.getPackRepository().getSelectedIds());
		packs.add("file/" + name);
		AtomicReference<Boolean> ready = new AtomicReference<>();
		server.reloadResources(packs).whenComplete((done, error) -> ready.set(error == null));
		return ready;
	}

	@GameTest(template = "empty", batch = "ucm_editor_tables", timeoutTicks = 300)
	public static void tableInTwoPacks(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		// the test mod's table is the lower pack, the added one wins for bash
		AtomicReference<Boolean> ready = addPack(server, "ucm_tables", Map.of("data/ucmgametest/ucm/tables/damage.json", "{\"entries\": {\"bash\": 5}}"));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				Table table = Scripts.current().tables().get(ResourceLocation.parse("ucmgametest:damage"));
				helper.assertValueEqual(List.of(1.0), table.matches("slash"), "entry of the lower pack");
				helper.assertValueEqual(List.of(5.0), table.matches("bash"), "entry both packs have");
				String function = "{\"returns\": \"number\", \"value\": {\"type\": \"lookup\", \"table\": \"damage\", \"of\": \"slash\"}}";
				helper.assertValueEqual(List.of(), EditorFiles.check(server, EditorFiles.PACK, "ucmgametest:functions/editor_table", function), "errors while typing");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_add_entries", timeoutTicks = 300)
	public static void addEntriesInMyPack(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String id = "ucmgametest:tables/damage", entries = "{\"entries\": {\"slash\": 7, \"stab\": 3}}";
		List<EditorFiles.Result> results = new ArrayList<>();
		EditorFiles.add(server, EditorFiles.PACK, "ucmgametest:functions/quit", results::add);
		helper.assertFalse(results.removeFirst().ok(), "added to a function, those don't merge");
		EditorFiles.add(server, EditorFiles.PACK, id, results::add);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertFalse(results.isEmpty(), "waiting for the copy"))
			.thenExecute(() -> {
				helper.assertTrue(results.getFirst().ok(), "couldn't add: " + results.getFirst().message());
				EditorFiles.Source mine = EditorFiles.load(server, EditorFiles.PACK, id);
				helper.assertValueEqual(JsonParser.parseString("{\"entries\": {}}"), JsonParser.parseString(mine.json()), "new copy");
				helper.assertTrue(mine.editable() && mine.others().contains("slash"), "the other packs' entries: " + mine.others());
				EditorFiles.save(server, EditorFiles.PACK, id, entries, mine.json(), results::add);
				helper.assertValueEqual("ucm.editor.saved", results.getLast().message(), "save");
				Table table = Scripts.current().tables().get(ResourceLocation.parse("ucmgametest:damage"));
				helper.assertValueEqual(List.of(3.0), table.matches("stab"), "entry of the editor's pack");
				helper.assertFalse(table.matches("bash").isEmpty(), "entry of the lower pack is gone");
				EditorFiles.delete(server, EditorFiles.PACK, id, results::add);
				helper.assertTrue(results.getLast().ok(), "delete: " + results.getLast().message());
				table = Scripts.current().tables().get(ResourceLocation.parse("ucmgametest:damage"));
				helper.assertTrue(table.matches("stab").isEmpty() && !table.matches("bash").isEmpty(), "delete took more than the editor's copy");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_table_below", timeoutTicks = 300)
	public static void tableBelowAnotherPack(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String id = "ucmgametest:tables/damage", over = "file/ucm_over", above = "{\"entries\": {\"stab\": 9, \"slash\": 7}}", entries = "{\"entries\": {\"stab\": 3, \"poke\": 4}}";
		Path overFile = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm_over/data/ucmgametest/ucm/tables/damage.json");
		List<EditorFiles.Result> results = new ArrayList<>();
		AtomicReference<AtomicReference<Boolean>> ready = new AtomicReference<>();
		EditorFiles.add(server, EditorFiles.PACK, id, results::add);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertFalse(results.isEmpty(), "waiting for the copy"))
			.thenExecute(() -> ready.set(addPack(server, "ucm_over", Map.of("data/ucmgametest/ucm/tables/damage.json", above))))
			.thenWaitUntil(() -> helper.assertTrue(ready.get().get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				EditorFiles.Source mine = EditorFiles.load(server, EditorFiles.PACK, id);
				helper.assertValueEqual(JsonParser.parseString("{\"entries\": {}}"), JsonParser.parseString(mine.json()), "opened copy");
				List<LoadError> found = EditorFiles.check(server, EditorFiles.PACK, id, "{\"entries\": {\"poke\": \"x\"}}");
				helper.assertTrue(found.size() == 1 && found.getFirst().message().endsWith("(in file/ucm)"), "errors while typing: " + found);
				EditorFiles.save(server, EditorFiles.PACK, id, entries, mine.json(), results::add);
				helper.assertValueEqual("ucm.editor.saved", results.getLast().message(), "save");
				helper.assertValueEqual(over, file(results.getLast(), id).pack(), "pack on top");
				helper.assertValueEqual(entries, read(path(server, id)), "saved copy");
				Table table = Scripts.current().tables().get(ResourceLocation.parse("ucmgametest:damage"));
				helper.assertValueEqual(List.of(9.0), table.matches("stab"), "entry both have");
				helper.assertValueEqual(List.of(7.0), table.matches("slash"), "entry the test mod has too");
				helper.assertValueEqual(List.of(4.0), table.matches("poke"), "entry of the lower one");
				EditorFiles.rename(server, id, "ucmgametest:tables/moved", results::add);
				helper.assertValueEqual("ucm.editor.rename.shared", results.getLast().message(), "rename");
				EditorFiles.delete(server, EditorFiles.PACK, id, results::add);
				helper.assertTrue(results.getLast().ok() && !Files.exists(path(server, id)), "delete: " + results.getLast().message());
				helper.assertValueEqual(above, read(overFile), "the other pack's file");

				EditorFiles.Source theirs = EditorFiles.load(server, EditorFiles.PACK, id);
				helper.assertFalse(theirs.editable() || file(results.getLast(), id).in(EditorFiles.PACK).editable(), "a table only other packs have is editable");
				EditorFiles.save(server, EditorFiles.PACK, id, entries, theirs.json(), results::add);
				helper.assertValueEqual("ucm.editor.copied", results.getLast().message(), "copy to the open pack");
				helper.assertValueEqual(above, read(overFile), "the other pack's file after the copy");
				EditorFiles.delete(server, EditorFiles.PACK, id, results::add);
				EditorFiles.delete(server, over, id, results::add);
				helper.assertTrue(results.getLast().ok() && !Files.exists(overFile), "cleanup: " + results.getLast().message());
			})
			.thenSucceed();
	}

	private static final String FAST = "ucmgametest:events/editor_fast";

	// the first save loads the ucm pack, after that a save only rereads ucm's files
	@GameTest(template = "empty", batch = "ucm_editor_fast", timeoutTicks = 300)
	public static void saveWithoutReload(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String first = "ucmgametest:events/editor_fast_first";
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		EditorFiles.save(server, EditorFiles.PACK, first, FLOAT_JSON.replace("sheep", "pig"), "null", saved::set);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the first save"))
			.thenExecute(() -> {
				helper.assertTrue(saved.get().ok(), "first save failed: " + saved.get().message());
				ResourceManager before = server.getResourceManager();
				saved.set(null);
				EditorFiles.save(server, EditorFiles.PACK, FAST, FLOAT_JSON.replace("sheep", "mooshroom"), "null", saved::set);
				helper.assertTrue(saved.get() != null && saved.get().ok(), "the save waited for a reload: " + saved.get());
				helper.assertTrue(server.getResourceManager() == before, "the save ran a full reload");
				helper.assertTrue(loaded(FAST), "saved event isn't loaded");
				Cow cow = helper.spawnWithNoFreeWill(EntityType.MOOSHROOM, 1, 1, 1);
				helper.assertTrue(cow.isNoGravity(), "saved event didn't run");
				List<EditorFiles.Result> deleted = new ArrayList<>();
				EditorFiles.delete(server, EditorFiles.PACK, FAST, deleted::add);
				EditorFiles.delete(server, EditorFiles.PACK, first, deleted::add);
				helper.assertTrue(deleted.size() == 2 && deleted.stream().allMatch(EditorFiles.Result::ok), "deletes: " + deleted);
				helper.assertTrue(server.getResourceManager() == before, "the delete ran a full reload");
				helper.assertFalse(loaded(FAST), "deleted event still loaded");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_batch", timeoutTicks = 300)
	public static void saveBatch(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String clips = "ucmgametest:animations/editor_batch";
		String rows = "{\"carry\": [{\"from\": 0.25, \"to\": 0.5}]}";
		String clip = "{\"animation_length\": 1, \"bones\": {}}";
		AtomicReference<Boolean> ready = addPack(server, "ucm_batch", Map.of(
			"data/ucmgametest/ucm/animations/editor_batch.json", "{\"format_version\": \"1.8.0\", \"animations\": {\"animation.editor_batch_old\": " + clip + "}}"));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				ResourceManager before = server.getResourceManager();
				List<EditorFiles.Result> results = new ArrayList<>();
				EditorFiles.save(server, EditorFiles.PACK, List.of(new EditorFiles.Edit(clips, "animation.editor_batch_a", clip, "null"),
					new EditorFiles.Edit(clips, "animation.editor_batch_b", clip, "null"), new EditorFiles.Edit(clips, "animation.editor_batch_a", rows, "{}", true)), results::addAll);
				helper.assertValueEqual(List.of(clips, clips, clips), results.stream().map(EditorFiles.Result::id).toList(), "result order");
				helper.assertValueEqual(List.of("ucm.editor.saved", "ucm.editor.saved", "ucm.editor.saved"), results.stream().map(EditorFiles.Result::message).toList(), "messages");
				helper.assertTrue(server.getResourceManager() == before, "the batch ran a full reload");
				helper.assertTrue(Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_batch_b")) != null, "second animation didn't load");
				Path file = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm_batch/data/ucmgametest/ucm/animations/editor_batch.json");
				helper.assertValueEqual(JsonParser.parseString(rows), JsonParser.parseString(read(file)).getAsJsonObject().getAsJsonObject("ucm").get("animation.editor_batch_a"), "rows in the file");
			})
			.thenSucceed();
	}

	private static final String PACK_SCRIPT = "data/ucmgametest/ucm/events/editor_pack.json";

	// an edit to a script from a folder pack goes into that pack, not the ucm pack
	@GameTest(template = "empty", batch = "ucm_editor_pack", timeoutTicks = 300)
	public static void saveScriptInPack(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String id = "ucmgametest:events/editor_pack", old = FLOAT_JSON.replace("sheep", "pig"), edited = old.replace("true", "false");
		Path file = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("testpack").resolve(PACK_SCRIPT);
		AtomicReference<Boolean> ready = addPack(server, "testpack", Map.of(PACK_SCRIPT, old));
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				helper.assertTrue(EditorFiles.list(server).stream().anyMatch(listed -> listed.id().equals(id) && listed.editable()), "folder pack script isn't editable");
				EditorFiles.save(server, EditorFiles.PACK, id, edited, old, saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.saved", saved.get().message(), "message");
				helper.assertValueEqual(JsonParser.parseString(edited), JsonParser.parseString(read(file)), "script in the pack");
				helper.assertFalse(Files.exists(path(server, id)), "also wrote a copy to the ucm pack");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_stale", timeoutTicks = 300)
	public static void saveStaleScript(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String id = "ucmgametest:events/editor_stale", old = FLOAT_JSON.replace("sheep", "pig"), edited = old.replace("true", "false");
		Path file = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm_stale/data/ucmgametest/ucm/events/editor_stale.json");
		AtomicReference<Boolean> ready = addPack(server, "ucm_stale", Map.of("data/ucmgametest/ucm/events/editor_stale.json", old));
		AtomicReference<EditorFiles.Result> stale = new AtomicReference<>(), saved = new AtomicReference<>();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				EditorFiles.save(server, EditorFiles.PACK, id, edited, old.replace("pig", "cow"), stale::set);
				helper.assertValueEqual(EditorFiles.CHANGED, stale.get().message(), "stale base");
				helper.assertValueEqual(old, read(file), "file after the stale save");
				EditorFiles.save(server, EditorFiles.PACK, id, edited, "", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the overwrite"))
			.thenExecute(() -> {
				helper.assertTrue(saved.get().ok(), "overwrite failed: " + saved.get().message());
				helper.assertValueEqual(edited, read(file), "overwritten script");
				try {
					Files.writeString(file, "{\"trigger\": ");
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				saved.set(null);
				EditorFiles.save(server, EditorFiles.PACK, id, edited, "{\"trigger\": ", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the fix"))
			.thenExecute(() -> {
				helper.assertTrue(saved.get().ok(), "couldn't fix a broken file: " + saved.get().message());
				helper.assertValueEqual(edited, read(file), "fixed script");
			})
			.thenSucceed();
	}

	private static List<CustomPacketPayload> answers(ServerPlayer player, Consumer<IPayloadContext> handler) {
		List<CustomPacketPayload> answers = new ArrayList<>();
		handler.accept((IPayloadContext) Proxy.newProxyInstance(EditorTests.class.getClassLoader(), new Class<?>[]{IPayloadContext.class}, (proxy, method, args) -> {
			if (method.getName().equals("reply")) answers.add((CustomPacketPayload) args[0]);
			return method.getName().equals("player") ? player : null;
		}));
		return answers;
	}

	private static List<LoadError> rowErrors(ServerPlayer player, String actions) {
		Map<String, ValueType> variables = Map.of("this", ValueType.LIVING, "level", ValueType.LEVEL, "victim", ValueType.LIVING, "power", ValueType.NUMBER);
		return ((EditorErrorsPayload) answers(player, new EditorRowCheckPayload(3, SWINGS, actions, Optional.empty(), variables)::handle).getFirst()).errors();
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void checkRow(GameTestHelper helper) {
		ServerOpList ops = helper.getLevel().getServer().getPlayerList().getOps();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		String good = """
			[{"type": "attack", "attacker": "$this", "target": "$victim", "damage": "$power"}, {"type": "call", "function": "ucmgametest:quit", "args": {"this": {"type": "as_player", "entity": "$this"}}}]""";
		helper.assertTrue(answers(player, new EditorRowCheckPayload(1, SWINGS, good, Optional.empty(), Map.of())::handle).isEmpty(), "answered someone without rights");
		ops.add(new ServerOpListEntry(player.getGameProfile(), 2, false));
		try {
			helper.assertValueEqual(List.of(), rowErrors(player, good), "errors of a fine row");
			Map<String, String> mistakes = Map.of("actions[0].target", good.replace("$victim", "$target"), "actions[0].damage", good.replace("$power", "$victim"),
				"actions[0].hurt", good.replace("\"damage\"", "\"hurt\""), "actions[1].function", good.replace("quit", "qiut"));
			mistakes.forEach((path, actions) -> helper.assertValueEqual(List.of(path), rowErrors(player, actions).stream().map(LoadError::path).toList(), "errors of " + actions));
			helper.assertValueEqual(List.of(), rowErrors(player, "[{"), "errors of half a list");
		} finally {
			ops.remove(player.getGameProfile());
			player.discard();
		}
		helper.succeed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_faults", timeoutTicks = 300)
	public static void rowsAnswerHasErrors(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		String id = "ucmgametest:animations/editor_faults", name = "animation.editor_faults";
		String rows = "{\"hitboxes\": [{\"from\": 0.1, \"to\": 0.3, \"shape\": \"sphere\", \"range\": 2, \"actions\": [{\"type\": \"set\", \"property\": \"helth\", \"of\": \"$target\", \"value\": 1}]}]}";
		AtomicReference<Boolean> ready = addPack(server, "ucm_faults", Map.of("data/ucmgametest/ucm/animations/editor_faults.json",
			"{\"animations\": {\"" + name + "\": {\"animation_length\": 1, \"bones\": {}}}, \"ucm\": {\"" + name + "\": " + rows + "}}"));
		List<EditorFiles.Result> fixed = new ArrayList<>();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				helper.assertTrue(answers(player, new EditorRowsPayload(id)::handle).isEmpty(), "answered someone without rights");
				// op() gives level 0 on this server
				server.getPlayerList().getOps().add(new ServerOpListEntry(player.getGameProfile(), 2, false));
				EditorSectionPayload answer = (EditorSectionPayload) answers(player, new EditorRowsPayload(id)::handle).getFirst();
				helper.assertValueEqual(List.of("ucm." + name + ".hitboxes[0].actions[0].property"), answer.errors().stream().map(LoadError::path).toList(), "errors of the broken row");
				EditorFiles.save(server, EditorFiles.PACK, List.of(new EditorFiles.Edit(id, name, rows.replace("helth", "health"), rows, true)), fixed::addAll);
			})
			.thenWaitUntil(() -> helper.assertFalse(fixed.isEmpty(), "waiting for the fix"))
			.thenExecute(() -> {
				helper.assertTrue(fixed.getFirst().ok(), "couldn't fix the row: " + fixed.getFirst().message());
				EditorSectionPayload answer = (EditorSectionPayload) answers(player, new EditorRowsPayload(id)::handle).getFirst();
				helper.assertValueEqual(List.of(), answer.errors(), "errors of the fixed row");
				server.getPlayerList().getOps().remove(player.getGameProfile());
				player.discard();
			})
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
