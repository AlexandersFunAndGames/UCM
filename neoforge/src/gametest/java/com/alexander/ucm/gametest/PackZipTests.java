package com.alexander.ucm.gametest;

import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.event.Triggers;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.commons.io.FileUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

// one batch each, like PackTests
@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class PackZipTests {
	private static final String EVENT = """
		{"trigger": "entity_join", "entities": "minecraft:sheep", "actions": [{"type": "set", "property": "no_gravity", "of": "$this", "value": true}]}""";
	private static final String META = """
		{"pack": {"pack_format": 48, "description": "Zip bad"}}""";

	private static Path packs(MinecraftServer server) {
		return server.getWorldPath(LevelResource.DATAPACK_DIR);
	}

	private static Path replaced(MinecraftServer server) {
		return packs(server).resolveSibling("ucm_replaced");
	}

	private static void write(Path file, byte[] content) {
		try {
			Files.createDirectories(file.getParent());
			Files.write(file, content);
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

	private static void deleteReplaced(MinecraftServer server, String name) {
		if (!Files.exists(replaced(server))) return;
		try (Stream<Path> all = Files.list(replaced(server))) {
			all.filter(path -> path.getFileName().toString().startsWith(name)).toList().forEach(PackZipTests::delete);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		// only gets deleted when empty
		replaced(server).toFile().delete();
	}

	// hex, so a one byte difference shows
	private static Map<String, String> content(Path folder) {
		Map<String, String> files = new TreeMap<>();
		if (!Files.exists(folder)) return files;
		try (Stream<Path> all = Files.walk(folder)) {
			for (Path path : all.filter(Files::isRegularFile).toList()) files.put(folder.relativize(path).toString(), HexFormat.of().formatHex(Files.readAllBytes(path)));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return files;
	}

	private static List<String> names(Path folder) {
		try (Stream<Path> all = Files.list(folder)) {
			return all.map(path -> path.getFileName().toString()).sorted().toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static Path make(MinecraftServer server, String name) {
		Path folder = packs(server).resolve(EditorPacks.folder(name));
		delete(folder);
		EditorPacks.make(server, name, made -> {
		});
		write(folder.resolve("data/" + EditorPacks.folder(name) + "/ucm/events/first.json"), EVENT.getBytes(StandardCharsets.UTF_8));
		return folder;
	}

	private static AtomicReference<Boolean> select(MinecraftServer server, List<String> packs) {
		AtomicReference<Boolean> done = new AtomicReference<>();
		server.getPackRepository().reload();
		server.reloadResources(packs).whenComplete((ok, error) -> done.set(error == null));
		return done;
	}

	@GameTest(template = "empty", batch = "ucm_editor_zip_round", timeoutTicks = 10000)
	public static void exportAndImport(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<String> before = List.copyOf(server.getPackRepository().getSelectedIds());
		String pack = "file/zip_round";
		Path folder = make(server, "Zip round!");
		byte[] picture = new byte[5000];
		new Random(4).nextBytes(picture);
		write(folder.resolve("pack.png"), picture);
		write(folder.resolve("data/zip_other/function/hello.mcfunction"), "# hi\r\nsay hello\n".getBytes(StandardCharsets.UTF_8));
		write(folder.resolve("data/zip_other/tags/item/things.json"), "{\"values\":[\"minecraft:stick\"]}".getBytes(StandardCharsets.UTF_8));
		write(folder.resolve("data/zip_other/damage_type/zip.json"), "{\"message_id\":\"zip\",\"exhaustion\":0,\"scaling\":\"never\"}".getBytes(StandardCharsets.UTF_8));
		write(folder.resolve("pack.mcmeta"), """
			{"pack": {"pack_format": 48, "description": "There and back"}, "ucm": {"name": "Round trip"}, "overlays": {"entries": [{"formats": 48, "directory": "now"}]},
			"neoforge:overlays": {"entries": [{"formats": [1, 2], "directory": "old"}]}}""".getBytes(StandardCharsets.UTF_8));
		write(folder.resolve("now/data/zip_other/function/over.mcfunction"), "say over".getBytes(StandardCharsets.UTF_8));
		write(folder.resolve("old/data/zip_other/function/over.mcfunction"), "say old".getBytes(StandardCharsets.UTF_8));
		Map<String, String> files = content(folder);
		for (String extra : List.of(".env", ".git/config", "data/.git/config", "data/zip_other/.secret", "now/notes.txt", "other/data/a.json", "notes.txt")) write(folder.resolve(extra), new byte[] {1});
		List<EditorPacks.Exported> exports = new ArrayList<>();
		List<EditorPacks.Imported> imported = new ArrayList<>();
		AtomicReference<AtomicReference<Boolean>> cleaned = new AtomicReference<>();
		EditorPacks.export(server, pack, exports::add);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(1, exports.size(), "waiting for the export"))
			.thenExecute(() -> {
				EditorPacks.Exported exported = exports.getFirst();
				delete(folder);
				helper.assertValueEqual("ucm.editor.zip.exported", exported.message(), "export");
				helper.assertValueEqual("zip_round", exported.folder(), "exported folder");
				// the name a browser gives a repeated download
				EditorPacks.importZip(server, "download (3).zip", exported.zip(), EditorPacks.Choice.ASK, imported::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(1, imported.size(), "waiting for the import"))
			.thenExecute(() -> {
				Map<String, String> after = content(folder);
				boolean loaded = Triggers.ENTITY_JOIN.events().all().stream().anyMatch(event -> event.file().equals(ResourceLocation.parse("zip_round:events/first")));
				boolean function = server.getFunctions().get(ResourceLocation.parse("zip_other:hello")).isPresent();
				boolean overlay = server.getFunctions().get(ResourceLocation.parse("zip_other:over")).isPresent();
				boolean on = server.getWorldData().getDataConfiguration().dataPacks().getEnabled().contains(pack);
				boolean named = EditorPacks.list(server).stream().anyMatch(listed -> listed.id().equals(pack) && listed.name().equals("Round trip") && listed.description().equals("There and back"));
				delete(folder);
				cleaned.set(select(server, before));
				helper.assertValueEqual(new EditorPacks.Imported(pack, true, "ucm.editor.zip.imported.later", List.of(), 0), imported.getFirst(), "answer");
				helper.assertValueEqual(files, after, "files");
				helper.assertTrue(named, "name or description got lost");
				helper.assertTrue(loaded, "event isn't loaded");
				helper.assertTrue(function, "function isn't loaded");
				helper.assertTrue(overlay, "overlay isn't loaded");
				helper.assertTrue(on, "pack is off after coming back");
			})
			.thenWaitUntil(() -> helper.assertTrue(cleaned.get().get() != null, "waiting for the cleanup"))
			.thenSucceed();
	}

	// one bad file each, both errors have to be counted
	@GameTest(template = "empty", batch = "ucm_editor_zip_late", timeoutTicks = 10000)
	public static void lateRegistries(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<String> before = List.copyOf(server.getPackRepository().getSelectedIds());
		Path modifier = packs(server).resolve("zip_modifier"), enchantment = packs(server).resolve("zip_enchantment");
		delete(modifier);
		delete(enchantment);
		List<EditorPacks.Imported> imported = new ArrayList<>();
		AtomicReference<AtomicReference<Boolean>> cleaned = new AtomicReference<>();
		EditorPacks.importZip(server, "Zip modifier.zip", zip("pack.mcmeta", "data/zip_late/neoforge/biome_modifier/a.json"), EditorPacks.Choice.ASK, imported::add);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(1, imported.size(), "waiting for the biome modifier"))
			.thenExecute(() -> EditorPacks.importZip(server, "Zip enchantment.zip", zip("pack.mcmeta", "data/zip_late/enchantment/a.json"), EditorPacks.Choice.ASK, imported::add))
			.thenWaitUntil(() -> helper.assertValueEqual(2, imported.size(), "waiting for the enchantment"))
			.thenExecute(() -> {
				delete(modifier);
				delete(enchantment);
				cleaned.set(select(server, before));
				helper.assertValueEqual(List.of("ucm.editor.zip.imported.later", "ucm.editor.zip.imported.later"), imported.stream().map(EditorPacks.Imported::message).toList(), "answers");
			})
			.thenWaitUntil(() -> helper.assertTrue(cleaned.get().get() != null, "waiting for the cleanup"))
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_zip_taken", timeoutTicks = 10000)
	public static void takenName(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<String> before = List.copyOf(server.getPackRepository().getSelectedIds());
		Path folder = make(server, "Zip taken"), second = packs(server).resolve("zip_taken_2");
		delete(second);
		deleteReplaced(server, "zip_taken");
		Map<String, String> fresh = content(folder);
		byte[] zip = zip(Map.of("pack.mcmeta", read(folder.resolve("pack.mcmeta")), "data/zip_taken/ucm/events/first.json", EVENT.getBytes(StandardCharsets.UTF_8)));
		write(folder.resolve("data/zip_taken/ucm/events/first.json"), EVENT.replace("sheep", "cow").getBytes(StandardCharsets.UTF_8));
		write(folder.resolve("notes.txt"), "mine".getBytes(StandardCharsets.UTF_8));
		Map<String, String> old = content(folder), all = content(packs(server));
		List<EditorPacks.Imported> imported = new ArrayList<>();
		AtomicReference<AtomicReference<Boolean>> cleaned = new AtomicReference<>();
		EditorPacks.importZip(server, "Zip taken.zip", zip, EditorPacks.Choice.ASK, imported::add);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(1, imported.size(), "waiting for the question"))
			.thenExecute(() -> {
				helper.assertValueEqual(new EditorPacks.Imported("file/zip_taken", false, "ucm.editor.zip.taken", List.of(), 0), imported.getFirst(), "answer to a taken name");
				helper.assertValueEqual(all, content(packs(server)), "files before the choice");
				helper.assertFalse(Files.exists(replaced(server)), "moved the old one before the choice");
				EditorPacks.importZip(server, "Zip taken.zip", zip, EditorPacks.Choice.REPLACE, imported::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(2, imported.size(), "waiting for the replace"))
			.thenExecute(() -> {
				helper.assertValueEqual(new EditorPacks.Imported("file/zip_taken", true, "ucm.editor.zip.imported", List.of(), 0), imported.get(1), "answer to replace");
				helper.assertValueEqual(fresh, content(folder), "new files");
				List<String> aside = names(replaced(server));
				helper.assertTrue(aside.size() == 1 && aside.getFirst().matches("zip_taken-\\d{8}-\\d{6}"), "ucm_replaced: " + aside);
				helper.assertValueEqual(old, content(replaced(server).resolve(aside.getFirst())), "old files");
				EditorPacks.importZip(server, "Zip taken.zip", zip, EditorPacks.Choice.KEEP_BOTH, imported::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(3, imported.size(), "waiting for keep both"))
			.thenExecute(() -> {
				Map<String, String> first = content(folder), both = content(second);
				delete(folder);
				delete(second);
				deleteReplaced(server, "zip_taken");
				cleaned.set(select(server, before));
				helper.assertValueEqual(new EditorPacks.Imported("file/zip_taken_2", true, "ucm.editor.zip.imported.shared", List.of("zip_taken:events/first"), 1), imported.get(2), "answer to keep both");
				helper.assertValueEqual(fresh, first, "the one that was there");
				helper.assertValueEqual(fresh, both, "the second one");
			})
			.thenWaitUntil(() -> helper.assertTrue(cleaned.get().get() != null, "waiting for the cleanup"))
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_zip_reload", timeoutTicks = 10000)
	public static void failedReload(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		Path folder = make(server, "Zip reload");
		deleteReplaced(server, "zip_reload");
		Map<String, String> before = content(packs(server));
		List<EditorPacks.Imported> imported = new ArrayList<>();
		Consumer<AddReloadListenerEvent> fail = event -> event.addListener((barrier, manager, prepare, apply, background, game) -> CompletableFuture.failedFuture(new IllegalStateException("made to fail")));
		NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, fail);
		EditorPacks.importZip(server, "Zip reload.zip", zip("pack.mcmeta", "data/zip_reload/ucm/events/other.json"), EditorPacks.Choice.REPLACE, answer -> {
			NeoForge.EVENT_BUS.unregister(fail);
			imported.add(answer);
		});
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(1, imported.size(), "waiting for the import"))
			.thenExecute(() -> {
				Map<String, String> after = content(packs(server));
				delete(folder);
				List<String> aside = names(replaced(server));
				deleteReplaced(server, "zip_reload");
				helper.assertValueEqual(new EditorPacks.Imported("", false, "ucm.editor.zip.reload_failed", List.of(), 0), imported.getFirst(), "answer");
				helper.assertValueEqual(before, after, "files");
				helper.assertTrue(aside.isEmpty(), "still in ucm_replaced: " + aside);
			})
			.thenSucceed();
	}

	private static byte[] read(Path file) {
		try {
			return Files.readAllBytes(file);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static byte[] zip(Map<String, byte[]> files) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			for (Map.Entry<String, byte[]> file : files.entrySet()) {
				zip.putNextEntry(new ZipEntry(file.getKey()));
				zip.write(file.getValue());
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return out.toByteArray();
	}

	private static byte[] zip(String... names) {
		Map<String, byte[]> files = new LinkedHashMap<>();
		for (String name : names) files.put(name, (name.endsWith("pack.mcmeta") ? META : EVENT).getBytes(StandardCharsets.UTF_8));
		return zip(files);
	}

	private static int find(byte[] bytes, String text, int from) {
		return new String(bytes, StandardCharsets.ISO_8859_1).indexOf(text, from);
	}

	@GameTest(template = "empty", batch = "ucm_editor_zip_bad", timeoutTicks = 10000)
	public static void badZips(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String broken = "ucm.editor.zip.broken", noMeta = "ucm.editor.zip.no_meta", badMeta = "ucm.editor.zip.bad_meta", badFile = "ucm.editor.zip.bad_file", tooMuch = "ucm.editor.zip.too_much";
		byte[] good = zip("pack.mcmeta", "data/zip_bad/ucm/events/a.json"), changed = good.clone();
		// flips one byte of a CRC in the central directory
		changed[find(good, "PK\1\2", 0) + 16] ^= 1;
		// claims 16 bytes in the directory but is one over 64 MiB
		byte[] liar = zip(Map.of("pack.mcmeta", META.getBytes(StandardCharsets.UTF_8), "data/big.bin", new byte[64 * 1024 * 1024 + 1]));
		int size = find(liar, "data/big.bin", find(liar, "PK\1\2", 0)) - 46 + 24;
		Arrays.fill(liar, size, size + 4, (byte) 0);
		liar[size] = 16;
		String[] many = new String[4097];
		Arrays.setAll(many, i -> i == 0 ? "pack.mcmeta" : "data/" + i);

		Map<String, byte[]> zips = new LinkedHashMap<>();
		Map<String, String> expected = new LinkedHashMap<>();
		record Bad(String name, byte[] zip, String message) {
		}
		for (Bad bad : List.of(
			new Bad("text", "not a zip".getBytes(StandardCharsets.UTF_8), broken),
			new Bad("nothing", new byte[0], broken),
			new Bad("cut off", Arrays.copyOf(good, good.length - 30), broken),
			new Bad("changed", changed, broken),
			new Bad("no pack.mcmeta", zip("data/zip_bad/ucm/events/a.json"), noMeta),
			new Bad("pack.mcmeta too deep", zip("a/b/pack.mcmeta", "a/b/data/x/ucm/events/a.json"), noMeta),
			new Bad("two packs", zip("a/pack.mcmeta", "b/pack.mcmeta"), noMeta),
			new Bad("pack.mcmeta is text", zip(Map.of("pack.mcmeta", "hello".getBytes(StandardCharsets.UTF_8))), badMeta),
			new Bad("pack.mcmeta without a pack", zip(Map.of("pack.mcmeta", "{}".getBytes(StandardCharsets.UTF_8))), badMeta),
			new Bad("overlays don't parse", zip(Map.of("pack.mcmeta", META.replace("}}", "}, \"overlays\": {}}").getBytes(StandardCharsets.UTF_8))), badMeta),
			new Bad("up", zip("pack.mcmeta", "../zip_evil.txt"), badFile),
			new Bad("up in data", zip("pack.mcmeta", "data/../../../zip_evil.txt"), badFile),
			new Bad("up in a folder", zip("a/pack.mcmeta", "a/data/../../../zip_evil.txt"), badFile),
			new Bad("absolute", zip("pack.mcmeta", "/zip_evil.txt"), badFile),
			new Bad("backslash", zip("pack.mcmeta", "data\\..\\zip_evil.txt"), badFile),
			new Bad("drive", zip("pack.mcmeta", "C:/zip_evil.txt"), badFile),
			new Bad("null", zip("pack.mcmeta", "data/a\0.json"), badFile),
			new Bad("only case", zip("pack.mcmeta", "data/x/ucm/events/a.json", "data/x/ucm/events/A.json"), badFile),
			new Bad("too many", zip(many), tooMuch),
			new Bad("too big", liar, tooMuch),
			new Bad("too big zipped", new byte[8 * 1024 * 1024 + 1], "ucm.editor.zip.too_big"))) {
			zips.put(bad.name(), bad.zip());
			expected.put(bad.name(), bad.message());
		}

		Path world = packs(server).getParent();
		List<String> worldBefore = names(world), packsBefore = names(packs(server));
		Map<String, String> answers = new LinkedHashMap<>();
		importAll(server, zips.entrySet().iterator(), answers);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(zips.size(), answers.size(), "waiting for the answers"))
			.thenExecute(() -> {
				helper.assertValueEqual(expected, answers, "answers");
				helper.assertValueEqual(worldBefore, names(world), "world folder");
				helper.assertValueEqual(packsBefore, names(packs(server)), "datapacks");
				helper.assertFalse(Files.exists(world.resolveSibling("zip_evil.txt")), "a file got out");
			})
			.thenSucceed();
	}

	private static void importAll(MinecraftServer server, Iterator<Map.Entry<String, byte[]>> zips, Map<String, String> answers) {
		if (!zips.hasNext()) return;
		Map.Entry<String, byte[]> next = zips.next();
		EditorPacks.importZip(server, "Zip bad.zip", next.getValue(), EditorPacks.Choice.REPLACE, answer -> {
			answers.put(next.getKey(), answer.ok() ? "imported" : answer.message());
			importAll(server, zips, answers);
		});
	}

	@GameTest(template = "empty", batch = "ucm_editor_zip_refused", timeoutTicks = 10000)
	public static void refusals(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		Path folder = make(server, "Zip guarded");
		List<String> before = names(packs(server));
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		List<EditorPacks.Exported> exports = new ArrayList<>();
		List<EditorPacks.Imported> imports = new ArrayList<>();
		EditorPacks.export(player, "file/zip_guarded", exports::add);
		EditorPacks.importZip(player, "Zip guest.zip", zip("pack.mcmeta", "data/zip_guest/ucm/events/a.json"), EditorPacks.Choice.ASK, imports::add);
		player.discard();
		for (String gone : List.of("file/zip_gone", "file/../datapacks/zip_guarded", "vanilla", "")) EditorPacks.export(server, gone, exports::add);
		byte[] noise = new byte[8 * 1024 * 1024 + 1];
		new Random(4).nextBytes(noise);
		write(folder.resolve("data/noise.bin"), noise);
		EditorPacks.export(server, "file/zip_guarded", exports::add);
		String gone = "ucm.editor.zip.pack_gone";
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(6, exports.size(), "waiting for the export"))
			.thenExecute(() -> {
				List<String> after = names(packs(server));
				delete(folder);
				helper.assertValueEqual(List.of("ucm.editor.zip.no_permission", gone, gone, gone, gone, "ucm.editor.zip.too_big"), exports.stream().map(EditorPacks.Exported::message).toList(), "refused exports");
				helper.assertTrue(exports.stream().allMatch(export -> export.zip().length == 0), "a refused export has a zip");
				helper.assertValueEqual(List.of(new EditorPacks.Imported("", false, "ucm.editor.zip.no_permission", List.of(), 0)), imports, "refused import");
				helper.assertValueEqual(before, after, "datapacks");
			})
			.thenSucceed();
	}
}
