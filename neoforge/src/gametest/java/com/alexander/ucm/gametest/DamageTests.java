package com.alexander.ucm.gametest;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.script.compile.LoadError;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.apache.commons.io.FileUtils;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class DamageTests {
	private static final String CUT = """
		{"message_id": "ucmgametest.cut", "scaling": "never", "exhaustion": 0.1}""";
	private static final List<String> BROKEN = List.of(
		"{\"message_id\": \"a\", \"exhaustion\": 0}",
		"{\"message_id\": \"a\", \"scaling\": \"never\", \"exhaustion\": 0, \"effects\": \"melting\"}",
		"{\"message_id\": \"a\", \"scaling\": \"never\", \"exhaustion\": \"a lot\"}",
		"{\"message_id\": \"a\", \"scaling\": \"never\", \"exhaustion\": NaN}",
		"{\"neoforge:conditions\": [{\"type\": \"ucmgametest:nothing\"}], \"message_id\": \"a\", \"scaling\": \"never\", \"exhaustion\": 0}",
		"{\"neoforge:conditions\": [{\"type\": \"neoforge:true\"}], \"neoforge:value\": {\"message_id\": \"a\"}}",
		"{\"neoforge:conditions\": [{\"type\": \"neoforge:tag_empty\", \"tag\": \"c:ingots\"}], \"message_id\": \"a\", \"scaling\": \"never\", \"exhaustion\": 0}");
	private static final List<String> CONDITIONAL = List.of(
		"{\"neoforge:conditions\": [{\"type\": \"neoforge:true\"}], \"neoforge:value\": {\"message_id\": \"a\", \"scaling\": \"never\", \"exhaustion\": 0}}",
		"{\"neoforge:conditions\": [{\"type\": \"neoforge:false\"}], \"message_id\": \"a\"}");

	private static byte[] zip(Map<String, String> files) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			for (Map.Entry<String, String> file : files.entrySet()) {
				zip.putNextEntry(new ZipEntry(file.getKey()));
				zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return out.toByteArray();
	}

	private static Path pack(MinecraftServer server, String name) {
		return server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(name);
	}

	private static void write(Path file, String text) {
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, text);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void delete(Path folder) {
		try {
			FileUtils.deleteDirectory(folder.toFile());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static boolean listed(MinecraftServer server, String id) {
		return EditorFiles.list(server).stream().anyMatch(file -> file.id().equals(id));
	}

	private static String messages(List<LoadError> errors) {
		return errors.stream().map(LoadError::message).toList().toString();
	}

	@GameTest(template = "empty", batch = "ucm_damage_files", timeoutTicks = 300)
	public static void files(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String id = "ucmgametest:damage_type/editor_files", renamed = "ucmgametest:damage_type/editor_moved";
		List<EditorFiles.Result> results = new ArrayList<>();
		List<EditorPacks.Imported> imported = new ArrayList<>();
		for (String json : BROKEN) {
			EditorFiles.save(server, EditorFiles.PACK, id, json, "null", results::add);
			EditorFiles.Result refused = results.removeLast();
			helper.assertValueEqual("ucm.editor.bad_damage_type", refused.message(), "broken one");
			helper.assertFalse(refused.errors().isEmpty() || listed(server, id), "written anyway: " + json);
		}
		for (String json : CONDITIONAL) {
			helper.assertValueEqual(List.of(), EditorFiles.check(server, EditorFiles.PACK, id, json), "accepted");
		}
		// a long input can't end up in the packet
		String huge = "{\"message_id\": \"" + "a".repeat(40000) + "\"}";
		helper.assertTrue(EditorFiles.check(server, EditorFiles.PACK, id, huge).getFirst().message().length() < 400, "not cut");
		EditorFiles.save(server, EditorFiles.PACK, id, CUT, "null", results::add);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(1, results.size(), "waiting for the save"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.damage_type.saved", results.getFirst().message(), "saved");
				helper.assertTrue(listed(server, id), "not listed");
				helper.assertFalse(listed(server, "minecraft:damage_type/fall"), "vanilla's are listed");
				helper.assertValueEqual(CUT, EditorFiles.load(server, EditorFiles.PACK, id).json(), "loaded");
				EditorFiles.rename(server, id, renamed, results::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(2, results.size(), "waiting for the rename"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.damage_type.renamed", results.getLast().message(), "renamed");
				helper.assertTrue(listed(server, renamed) && !listed(server, id), "not moved");
				EditorFiles.delete(server, EditorFiles.PACK, renamed, results::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(3, results.size(), "waiting for the delete"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.damage_type.deleted", results.getLast().message(), "deleted");
				helper.assertFalse(listed(server, renamed), "still listed");
				EditorPacks.importZip(server, "broken.zip", zip(Map.of("pack.mcmeta", "{\"pack\": {\"pack_format\": 48, \"description\": \"\"}}",
					"data/broken/damage_type/oops.json", BROKEN.getFirst())), EditorPacks.Choice.ASK, imported::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(1, imported.size(), "waiting for the import"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.zip.bad_damage_type", imported.getFirst().message(), "import");
				helper.assertValueEqual(List.of("data/broken/damage_type/oops.json"), imported.getFirst().shared(), "named file");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_damage_users", timeoutTicks = 400)
	public static void savedButNotLoaded(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String id = "ucmgametest:damage_type/editor_users", to = "ucmgametest:damage_type/editor_users_two";
		String event = "ucmgametest:events/editor_hurt", tag = "ucmgametest:tags/damage_type/editor_tag";
		String hurt = """
			{"trigger": "entity_join", "entities": "minecraft:pig", "actions": [{"type": "hurt", "of": "$this", "amount": 1, "damage_type": "ucmgametest:editor_users"}]}""";
		List<EditorFiles.Result> results = new ArrayList<>();
		EditorFiles.save(server, EditorFiles.PACK, id, CUT, "null", results::add);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(1, results.size(), "waiting for the damage type"))
			.thenExecute(() -> {
				String later = messages(EditorFiles.check(server, EditorFiles.PACK, event, hurt));
				helper.assertTrue(later.contains("loads the next time you open the world"), later);
				String unknown = messages(EditorFiles.check(server, EditorFiles.PACK, event, hurt.replace("editor_users", "nothing")));
				helper.assertTrue(unknown.contains("unknown damage type"), unknown);
				EditorFiles.save(server, EditorFiles.PACK, event, hurt, "null", results::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(2, results.size(), "waiting for the event"))
			.thenExecute(() -> {
				helper.assertTrue(messages(results.getLast().errors()).contains("next time"), "load error: " + results.getLast().errors());
				EditorFiles.save(server, EditorFiles.PACK, tag, "{\"values\": [\"ucmgametest:editor_users\"]}", "null", results::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(3, results.size(), "waiting for the tag"))
			.thenExecute(() -> {
				String missing = messages(results.getLast().errors());
				helper.assertTrue(missing.contains("unknown damage type") && missing.contains("drops the whole tag"), missing);
				helper.assertTrue(listed(server, tag), "tag not listed");
				EditorFiles.rename(server, tag, "ucmgametest:tags/item/editor_tag", results::add);
				helper.assertValueEqual("ucm.editor.bad_id", results.removeLast().message(), "changed kind");
				EditorFiles.rename(server, id, to, results::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(4, results.size(), "waiting for the rename"))
			.thenExecute(() -> {
				helper.assertValueEqual(List.of(event, tag), results.getLast().used(), "users");
				EditorFiles.delete(server, EditorFiles.PACK, to, results::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(5, results.size(), "waiting for the delete"))
			.thenExecute(() -> EditorFiles.delete(server, EditorFiles.PACK, event, results::add))
			.thenWaitUntil(() -> helper.assertValueEqual(6, results.size(), "waiting for the event delete"))
			.thenExecute(() -> EditorFiles.delete(server, EditorFiles.PACK, tag, results::add))
			.thenWaitUntil(() -> helper.assertValueEqual(7, results.size(), "waiting for the tag delete"))
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_damage_guards", timeoutTicks = 400)
	public static void requiredAndOffPacks(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String id = "ucmgametest:damage_type/editor_needed", tag = "ucmgametest:tags/damage_type/editor_needs";
		String off = "file/ucmgametest_off";
		List<EditorFiles.Result> results = new ArrayList<>();
		Path folder = pack(server, "ucmgametest_off");
		// a failed run leaves it behind and the next server turns it on
		delete(folder);
		server.getPackRepository().reload();
		write(folder.resolve("pack.mcmeta"), """
			{"pack": {"pack_format": 48, "description": ""}, "overlays": {"entries": [{"formats": 48, "directory": "over"}]}}""");
		// not an overlay, the game never reads it
		write(folder.resolve("backup/data/ucmgametest/damage_type/old.json"), BROKEN.getFirst());
		write(folder.resolve("over/data/ucmgametest/damage_type/oops.json"), BROKEN.getFirst());
		// a pack needs one of these at its root
		write(folder.resolve("data/ucmgametest/ucm/functions/nothing.txt"), "");
		EditorFiles.save(server, EditorFiles.PACK, id, CUT, "null", results::add);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(1, results.size(), "waiting for the damage type"))
			.thenExecute(() -> EditorFiles.save(server, EditorFiles.PACK, tag, "{\"values\": [\"ucmgametest:editor_needed\"]}", "null", results::add))
			.thenWaitUntil(() -> helper.assertValueEqual(2, results.size(), "waiting for the tag"))
			.thenExecute(() -> {
				EditorFiles.delete(server, EditorFiles.PACK, id, results::add);
				EditorFiles.Result refused = results.removeLast();
				helper.assertValueEqual("ucm.editor.damage_type.delete.required", refused.message(), "delete");
				helper.assertValueEqual(List.of(tag), refused.used(), "named tags");
				EditorFiles.save(server, off, "ucmgametest:damage_type/editor_off", CUT, "null", results::add);
				EditorFiles.Result kept = results.removeLast();
				helper.assertValueEqual("ucm.editor.pack.broken_damage_type", kept.message(), "off pack");
				helper.assertValueEqual(List.of("over/data/ucmgametest/damage_type/oops.json"), kept.used(), "named file");
				helper.assertFalse(Files.exists(folder.resolve("data/ucmgametest/damage_type/editor_off.json")), "written");
				helper.assertFalse(server.getPackRepository().getSelectedIds().contains(off), "turned on");
				EditorFiles.delete(server, EditorFiles.PACK, tag, results::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(3, results.size(), "waiting for the tag delete"))
			.thenExecute(() -> EditorFiles.delete(server, EditorFiles.PACK, id, results::add))
			.thenWaitUntil(() -> helper.assertValueEqual(4, results.size(), "waiting for the delete"))
			.thenExecute(() -> delete(folder))
			.thenSucceed();
	}
}
