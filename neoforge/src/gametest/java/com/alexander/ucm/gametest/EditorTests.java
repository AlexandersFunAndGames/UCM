package com.alexander.ucm.gametest;

import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.store.Table;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.commons.io.FileUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

// reloads swap every loaded event, these tests stay out of the default batch
@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class EditorTests {
	private static final String FLOAT = "ucmgametest:events/editor_float";
	private static final String BROKEN = "ucmgametest:events/editor_broken";
	static final String FLOAT_JSON = """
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

	static boolean loaded(String id) {
		return Triggers.ENTITY_JOIN.events().all().stream().anyMatch(event -> event.file().equals(ResourceLocation.parse(id)));
	}

	private static Path path(MinecraftServer server, String id) {
		ResourceLocation file = ResourceLocation.parse(id);
		return server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm/data/" + file.getNamespace() + "/ucm/" + file.getPath() + ".json");
	}

	static EditorFiles.File file(EditorFiles.Result result, String id) {
		return result.files().stream().filter(file -> file.id().equals(id)).findFirst()
			.orElseThrow(() -> new IllegalStateException(id + " isn't listed"));
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void paths(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		for (String bad : List.of("ns:../x", "..:events/x", "ns:events/../../x", "ns:/events/x", "/abs:events/x", "ns:events\\x", "NS:events/x",
			"ns:events/X",
			"ns:events//x", "ns:events/x/", "ns:events/./x", "ns:stuff/x", "ns:events", "events/x", "ns:events/x:y", "ns:events/" + "a".repeat(300))) {
			EditorFiles.save(server, EditorFiles.PACK, bad, FLOAT_JSON, "null",
				result -> helper.assertValueEqual("ucm.editor.bad_id", result.message(), "answer for " + bad));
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
				helper.assertTrue(result.errors().stream().allMatch(error -> error.file().toString().equals(BROKEN)),
					"other files' errors: " + result.errors());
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
				helper.assertTrue(result.files().stream().noneMatch(file -> file.id().equals(FLOAT) || file.id().equals(BROKEN)),
					"deleted files still listed");
				helper.assertFalse(loaded(FLOAT), "deleted event still loaded");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor", timeoutTicks = 200)
	public static void deletedFilesAreKept(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String id = "ucmgametest:events/editor_binned";
		Path bin = server.getWorldPath(LevelResource.DATAPACK_DIR).resolveSibling("ucm_deleted/ucm/data/ucmgametest/ucm/events");
		Path first = bin.resolve("editor_binned.json"), second = bin.resolve("editor_binned_2.json");
		String again = FLOAT_JSON + "\n";
		try {
			Files.deleteIfExists(first);
			Files.deleteIfExists(second);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		AtomicReference<EditorFiles.Result> deleted = new AtomicReference<>();
		EditorFiles.save(server, EditorFiles.PACK, id, FLOAT_JSON, "null", a -> EditorFiles.delete(server, EditorFiles.PACK, id,
			b -> EditorFiles.save(server, EditorFiles.PACK, id, again, "null",
				c -> EditorFiles.delete(server, EditorFiles.PACK, id, deleted::set))));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(deleted.get() != null, "waiting for the delete reload"))
			.thenExecute(() -> {
				helper.assertTrue(deleted.get().ok(), "delete failed: " + deleted.get().message());
				helper.assertFalse(Files.exists(path(server, id)), "file still in the pack");
				try {
					helper.assertValueEqual(FLOAT_JSON, Files.readString(first), "first deleted file");
					helper.assertValueEqual(again, Files.readString(second), "second deleted file");
					Files.delete(first);
					Files.delete(second);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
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
		EditorFiles.upload(server, EditorFiles.PACK, hit, first, "", "",
			a -> EditorFiles.upload(server, EditorFiles.PACK, hit, second, "", "",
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
				helper.assertValueEqual(List.of("ucm.editor.saved", "ucm.editor.exists", "ucm.editor.saved", "ucm.editor.exists",
					"ucm.editor.asset.bad_lang", "ucm.editor.saved", "ucm.editor.deleted"),
					results.stream().map(EditorFiles.Result::message).toList(), "answers");
				helper.assertTrue(Arrays.equals(first, copied), "the second upload replaced the first");
				helper.assertValueEqual(JsonParser.parseString("{\"hit_copy\": {\"sounds\": [\"ucmgametest_assets:hit_copy\"]}}"),
					JsonParser.parseString(sounds), "sounds.json");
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
							d -> EditorFiles.save(server, EditorFiles.PACK, BARE_USER,
								"{\"actions\": [{\"type\": \"call\", \"function\": \"editor_old\"}]}", "null",
								e -> EditorFiles.save(server, EditorFiles.PACK, KEY_USER, "{\"set_priority\": {\"" + RENAME_FROM + "\": 1}}", "null",
									f -> EditorFiles.save(server, EditorFiles.PACK, OTHER_NAMESPACE,
										"{\"actions\": [{\"type\": \"call\", \"function\": \"editor_old\"}]}", "null", ready::set))))))))
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the files"))
			.thenExecute(() -> {
				EditorFiles.rename(player, RENAME_FROM, RENAME_TO, refused::add);
				EditorFiles.rename(server, RENAME_FROM, TAKEN, refused::add);
				EditorFiles.rename(server, LONG_USER, "ucmgametest:events/join_float", refused::add);
				EditorFiles.rename(server, "ucmgametest:events/join_float", "ucmgametest:events/editor_stolen", refused::add);
				EditorFiles.rename(server, RENAME_FROM, "ucmgametest:events/editor_new", refused::add);
				EditorFiles.rename(server, RENAME_FROM, "ucmgametest:functions/../editor_new", refused::add);
				helper.assertValueEqual(List.of("ucm.editor.no_permission", "ucm.editor.exists", "ucm.editor.exists", "ucm.editor.read_only",
					"ucm.editor.bad_id", "ucm.editor.bad_id"),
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
					for (String id : List.of(RENAME_TO, TAKEN, SHORT_USER, LONG_USER, BARE_USER, KEY_USER, OTHER_NAMESPACE,
						UNHIDING)) Files.delete(path(server, id));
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

	@GameTest(template = "empty", batch = "ucm_editor", timeoutTicks = 200)
	public static void renamedEffectsAndParticlesListTheirUsers(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String spark = "ucmgametest:particles/editor_spark", glint = "ucmgametest:particles/editor_glint";
		String hit = "ucmgametest:effects/editor_hit", smack = "ucmgametest:effects/editor_smack";
		String puff = "ucmgametest:functions/editor_puff";
		Map<String, String> users = Map.of(
			"ucmgametest:animations/editor_swing", "{\"animations\": {\"swing\": {\"ucm\": {\"effects\": [{\"time\": 0, \"effect\": \"editor_hit\"}]}}}}",
			"ucmgametest:functions/editor_attack", "{\"body\": [{\"type\": \"attack\", \"effect\": \"editor_hit\"}]}",
			"ucmgametest:functions/editor_play", "{\"body\": [{\"type\": \"play_effect\", \"effect\": \"ucmgametest:editor_hit\"}]}",
			"ucmgametest:functions/editor_pick", "{\"body\": [{\"type\": \"play_effect\", \"effect\": {\"type\": \"if\", \"condition\": true, \"then\": \"editor_hit\", \"else\": \"editor_miss\"}}]}",
			"ucmgametest:functions/editor_playing", "{\"body\": [{\"type\": \"ucm:effect_playing\", \"effect\": \"editor_hit\"}]}",
			"ucmgametest:functions/editor_start", "{\"body\": [{\"type\": \"start_effect\", \"effect\": \"editor_hit\"}]}",
			"ucmgametest:functions/editor_stop", "{\"body\": [{\"type\": \"stop_effect\", \"effect\": \"editor_hit\"}]}");
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>(), particle = new AtomicReference<>(), effect = new AtomicReference<>();
		// a failed run leaves these behind
		try {
			for (String id : List.of(spark, glint, smack)) Files.deleteIfExists(path(server, id));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		EditorFiles.save(server, EditorFiles.PACK, spark, "{\"texture\": \"minecraft:flame\"}", "null", saved::set);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the particle"))
			.thenExecute(() -> {
				try {
					Files.createDirectories(path(server, hit).getParent());
					Files.writeString(path(server, hit), "{\"layers\": [{\"type\": \"particle\", \"particle\": \"editor_spark\"}]}");
					Files.createDirectories(path(server, puff).getParent());
					Files.writeString(path(server, puff), "{\"body\": [{\"type\": \"custom_particle\", \"particle\": {\"type\": \"if\", \"condition\": true, \"then\": \"editor_spark\", \"else\": \"editor_miss\"}}]}");
					for (var user : users.entrySet()) {
						Files.createDirectories(path(server, user.getKey()).getParent());
						Files.writeString(path(server, user.getKey()), user.getValue());
					}
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				EditorFiles.rename(server, spark, glint, particle::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(particle.get() != null, "waiting for the particle rename"))
			.thenExecute(() -> {
				helper.assertValueEqual(List.of(hit, puff), particle.get().used(), "files using the particle");
				EditorFiles.rename(server, hit, smack, effect::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(effect.get() != null, "waiting for the effect rename"))
			.thenExecute(() -> {
				helper.assertValueEqual(users.keySet().stream().sorted().toList(), effect.get().used(), "files using the effect");
				try {
					Files.delete(path(server, glint));
					Files.delete(path(server, smack));
					Files.delete(path(server, puff));
					for (String id : users.keySet()) Files.delete(path(server, id));
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			})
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
		helper.assertValueEqual(List.of("ucm.editor.no_permission", "ucm.editor.no_permission"),
			results.stream().map(EditorFiles.Result::message).toList(), "non-op replies");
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
				helper.assertTrue(Scripts.current().goals(EntityType.SHEEP).stream()
					.anyMatch(goal -> goal.file().equals(ResourceLocation.parse(GOAL))), "saved goal isn't loaded");
				helper.assertTrue(sheep.goalSelector.getAvailableGoals().stream().anyMatch(wrapped -> wrapped.getPriority() == 11),
					"sheep didn't get the goal");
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
		helper.assertValueEqual(List.of("actions[0].value"), EditorFiles.check(server, EditorFiles.PACK, id, json.formatted(5)).stream()
			.map(LoadError::path).toList(), "error paths");
		helper.assertValueEqual(List.of(), EditorFiles.check(server, EditorFiles.PACK, id, json.formatted("{\"type\": \"vec3\"}")),
			"errors of a good script");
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
			{"input": "key_4", "holding": ["minecraft:feather"], "start": [{"type": "play_animation", "of": "$this",
				"animation": "ucmgametest:attack.poke"}]}""", "null", saved::set);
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
		String from = "ucm:attacks/editor_first", to = "ucm:attacks/editor_opener",
			start = "\"start\": [{\"type\": \"play_animation\", \"of\": \"$this\", \"animation\": \"ucmgametest:attack.poke\"}]}";
		String follows = "ucmgametest:attacks/editor_follows", listed = "ucmgametest:attacks/editor_listed", starts = "ucmgametest:events/editor_starts";
		String named = "ucmgametest:attacks/editor_named", activity = "ucmgametest:ai/editor_activity";
		AtomicReference<EditorFiles.Result> ready = new AtomicReference<>(), renamed = new AtomicReference<>();
		EditorFiles.save(server, EditorFiles.PACK, from, "{\"input\": \"key_4\", " + start, "null",
			a -> EditorFiles.save(server, EditorFiles.PACK, follows, "{\"after\": \"editor_first\", " + start, "null",
				b -> EditorFiles.save(server, EditorFiles.PACK, listed, "{\"after\": [\"ucmgametest:poke\", \"editor_first\"], " + start, "null",
					c -> EditorFiles.save(server, EditorFiles.PACK, starts,
						"{\"actions\": [{\"type\": \"start_attack\", \"of\": \"$this\", \"attack\": \"editor_first\"}]}", "null",
						d -> EditorFiles.save(server, EditorFiles.PACK, named, "{\"name\": \"editor_first\", \"input\": \"key_4\", " + start, "null",
							e -> EditorFiles.save(server, EditorFiles.PACK, activity,
								"{\"brain\": {\"activities\": {\"idle\": {\"after\": \"editor_first\"}}}}", "null", ready::set))))));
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
		String sprinting = "{\"type\": \"get\", \"property\": \"is_sprinting\", \"of\": \"$this\"}",
			stored = "{\"type\": \"has_data\", \"key\": \"mana\", \"of\": \"$this\"}";
		helper.assertValueEqual(List.of(), EditorFiles.check(server, EditorFiles.PACK, ATTACK, json.formatted("windup", sprinting)),
			"errors of a good attack");
		helper.assertValueEqual(List.of("after"), EditorFiles.check(server, EditorFiles.PACK, ATTACK, json.formatted("combo", sprinting)).stream()
			.map(LoadError::path).toList(), "error paths of a window that isn't there");
		helper.assertValueEqual(List.of("can_start.b"), EditorFiles.check(server, EditorFiles.PACK, ATTACK, json.formatted("windup", stored)).stream()
			.map(LoadError::path).toList(), "error paths of a server only block");
		// a reload only knows the animations in its own files
		Scripts reloaded = Scripts.load(Map.of(ResourceLocation.parse(ATTACK), JsonParser.parseString(json.formatted("windup", sprinting))),
			Side.SERVER, server.registryAccess());
		helper.assertTrue(reloaded.errors().stream().anyMatch(error -> error.path().equals("start[0].first_person")),
			"a deleted animation still counts: " + reloaded.errors());
		helper.succeed();
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void checkFollower(GameTestHelper helper) {
		String follower = """
			{"input": "click", "after": {"attack": "ucmgametest:viewed", "window": "windup"}, "start": []}""";
		helper.assertValueEqual(List.of(), EditorFiles.check(helper.getLevel().getServer(), EditorFiles.PACK, ATTACK, follower),
			"errors of an attack after one with a first person");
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

	static AtomicReference<Boolean> addPack(MinecraftServer server, String name, Map<String, String> files) {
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
				helper.assertValueEqual(List.of(), EditorFiles.check(server, EditorFiles.PACK, "ucmgametest:functions/editor_table", function),
					"errors while typing");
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
		String id = "ucmgametest:tables/damage", over = "file/ucm_over", above = "{\"entries\": {\"stab\": 9, \"slash\": 7}}",
			entries = "{\"entries\": {\"stab\": 3, \"poke\": 4}}";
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
				helper.assertFalse(theirs.editable() || file(results.getLast(), id).in(EditorFiles.PACK).editable(),
					"a table only other packs have is editable");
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
			"data/ucmgametest/ucm/animations/editor_batch.json", "{\"format_version\": \"1.8.0\", \"animations\": {\"animation.editor_batch_old\": "
				+ clip + "}}"));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				ResourceManager before = server.getResourceManager();
				List<EditorFiles.Result> results = new ArrayList<>();
				EditorFiles.save(server, EditorFiles.PACK, List.of(new EditorFiles.Edit(clips, "animation.editor_batch_a", clip, "null"),
					new EditorFiles.Edit(clips, "animation.editor_batch_b", clip, "null"),
						new EditorFiles.Edit(clips, "animation.editor_batch_a", rows, "{}", true)), results::addAll);
				helper.assertValueEqual(List.of(clips, clips, clips), results.stream().map(EditorFiles.Result::id).toList(), "result order");
				helper.assertValueEqual(List.of("ucm.editor.saved", "ucm.editor.saved", "ucm.editor.saved"),
					results.stream().map(EditorFiles.Result::message).toList(), "messages");
				helper.assertTrue(server.getResourceManager() == before, "the batch ran a full reload");
				helper.assertTrue(Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_batch_b")) != null,
					"second animation didn't load");
				Path file = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm_batch/data/ucmgametest/ucm/animations/editor_batch.json");
				helper.assertValueEqual(JsonParser.parseString(rows),
					JsonParser.parseString(read(file)).getAsJsonObject().getAsJsonObject("ucm").get("animation.editor_batch_a"), "rows in the file");
			})
			.thenSucceed();
	}

	private static final String PACK_SCRIPT = "data/ucmgametest/ucm/events/editor_pack.json";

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
				helper.assertTrue(EditorFiles.list(server).stream().anyMatch(listed -> listed.id().equals(id) && listed.editable()),
					"folder pack script isn't editable");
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

	@GameTest(template = "empty", batch = "ucm_editor_outside", timeoutTicks = 300)
	public static void changesFromOutside(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String id = "ucm_late:tags/item/late", sound = "ucm_late:sounds/a.ogg";
		Path pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm_outside");
		Path sounds = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm/assets/ucm_late/sounds.json");
		String both = "{\"a\": {\"sounds\": [\"ucm_late:a\", \"ucm_late:b\"]}}";
		AtomicReference<Boolean> ready = addPack(server, "ucm_outside", Map.of());
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				AtomicReference<EditorFiles.Result> refused = new AtomicReference<>();
				try {
					Files.createDirectories(pack.resolve("data/ucm_late/tags/item"));
					Files.writeString(pack.resolve("data/ucm_late/tags/item/late.json"), "{\"values\": []}");
					helper.assertTrue(EditorFiles.list(server).stream().anyMatch(listed -> listed.id().equals(id)), "the new tag isn't listed");
					helper.assertTrue(EditorFiles.load(server, "file/ucm_outside", id) != null, "the new tag doesn't open");
					// another editor added b after this page was loaded
					Files.createDirectories(sounds.getParent());
					Files.writeString(sounds, both);
					EditorFiles.changeSound(server, EditorFiles.PACK, sound, "a", "Text", List.of("ucm_late:a"), List.of("ucm_late:a"), refused::set);
					helper.assertValueEqual("ucm.editor.asset.sound_changed", refused.get().message(), "stale sound list");
					helper.assertValueEqual(both, read(sounds), "sounds after the stale save");
					FileUtils.deleteDirectory(sounds.getParent().toFile());
					FileUtils.deleteDirectory(pack.resolve("data/ucm_late").toFile());
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			})
			.thenSucceed();
	}

	static String read(Path file) {
		try {
			return Files.readString(file);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
