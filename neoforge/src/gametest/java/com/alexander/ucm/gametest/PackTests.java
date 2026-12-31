package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.PackMirrors;
import com.alexander.ucm.event.Triggers;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.commons.io.FileUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;

// one batch each, a full reload makes every other save wait
@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class PackTests {
	private static final String EVENT = """
		{"trigger": "entity_join", "entities": "minecraft:sheep", "actions": [{"type": "set", "property": "no_gravity", "of": "$this", "value": true}]}""";

	private static Path packs(MinecraftServer server) {
		return server.getWorldPath(LevelResource.DATAPACK_DIR);
	}

	private static boolean loaded(String id) {
		return Triggers.ENTITY_JOIN.events().all().stream().anyMatch(event -> event.file().equals(ResourceLocation.parse(id)));
	}

	private static void make(GameTestHelper helper, String name, String id) {
		MinecraftServer server = helper.getLevel().getServer();
		delete(packs(server).resolve(EditorPacks.folder(name)));
		List<EditorPacks.Made> made = new ArrayList<>();
		EditorPacks.make(server, name, made::add);
		helper.assertValueEqual(List.of(new EditorPacks.Made(id, true, "ucm.editor.pack.made")), made, "answer");
	}

	private static void delete(Path folder) {
		try {
			FileUtils.deleteDirectory(folder.toFile());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static Map<String, String> content(Path folder) {
		Map<String, String> files = new TreeMap<>();
		try (Stream<Path> all = Files.walk(folder)) {
			for (Path path : all.filter(Files::isRegularFile).toList()) files.put(folder.relativize(path).toString(), Files.readString(path));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return files;
	}

	private static AtomicReference<Boolean> select(MinecraftServer server, List<String> packs) {
		AtomicReference<Boolean> done = new AtomicReference<>();
		server.getPackRepository().reload();
		server.reloadResources(packs).whenComplete((ok, error) -> done.set(error == null));
		return done;
	}

	@GameTest(template = "empty", batch = "ucm_editor_packs_make", timeoutTicks = 300)
	public static void makePack(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		List<String> before = List.copyOf(server.getPackRepository().getSelectedIds());
		ResourceManager resources = server.getResourceManager();
		String pack = "file/my_zombies", id = "my_zombies:events/groan";
		make(helper, "My \"Zombies\"", pack);
		Path copied = packs(server).resolve("my_zombies/data/addon/ucm/events/copied.json");
		Files.createDirectories(copied.getParent());
		Files.writeString(copied, EVENT);
		helper.assertTrue(EditorPacks.list(server).contains(new EditorPacks.Pack(pack, "My \"Zombies\"", "", "my_zombies", 1, 0)),
			"not listed: " + EditorPacks.list(server));
		delete(packs(server).resolve("my_zombies/data/addon"));
		helper.assertTrue(server.getResourceManager() == resources, "making a pack reloaded");
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		AtomicReference<AtomicReference<Boolean>> cleaned = new AtomicReference<>();
		EditorFiles.save(server, pack, id, EVENT, "null", saved::set);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.saved", saved.get().message(), "message");
				helper.assertValueEqual(EVENT, content(packs(server)).get("my_zombies/data/my_zombies/ucm/events/groan.json"), "saved file");
				helper.assertTrue(loaded(id), "event isn't loaded");
				helper.assertTrue(server.getPackRepository().getSelectedIds().contains(pack), "pack isn't on");
				helper.assertTrue(server.getWorldData().getDataConfiguration().dataPacks().getEnabled().contains(pack), "pack is off after coming back");
				helper.assertValueEqual(pack, EditorPacks.list(server).getFirst().id(), "pack that changed last");
				delete(packs(server).resolve("my_zombies"));
				cleaned.set(select(server, before));
			})
			.thenWaitUntil(() -> helper.assertTrue(cleaned.get().get() != null, "waiting for the cleanup"))
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_packs_two", timeoutTicks = 400)
	public static void twoPacks(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<String> before = List.copyOf(server.getPackRepository().getSelectedIds());
		String open = "file/pack_open", other = "file/pack_other", id = "pack_other:events/first", copied = "ucmgametest:events/join_float";
		String jar = EditorFiles.load(server, EditorFiles.PACK, copied).json(), edited = EVENT.replace("sheep", "cow");
		make(helper, "Pack open", open);
		make(helper, "Pack other", other);
		Path openData = packs(server).resolve("pack_open/data"), otherFolder = packs(server).resolve("pack_other");
		List<EditorFiles.Result> results = new ArrayList<>();
		AtomicReference<Map<String, String>> untouched = new AtomicReference<>();
		AtomicReference<AtomicReference<Boolean>> cleaned = new AtomicReference<>();
		EditorFiles.save(server, other, id, EVENT, "null", results::add);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(1, results.size(), "waiting for the other pack"))
			.thenExecute(() -> {
				helper.assertFalse(server.getPackRepository().getSelectedIds().contains(open), "saving in one pack turned the other on");
				helper.assertFalse(server.getWorldData().getDataConfiguration().dataPacks().getDisabled().contains(open),
					"/reload would skip the new pack");
				untouched.set(content(otherFolder));
				EditorFiles.save(server, open, List.of(new EditorFiles.Edit("pack_open:animations/wave", "animation.pack_wave",
					"{\"animation_length\": 1, \"bones\": {}}", "null"),
					new EditorFiles.Edit("pack_open:animations/wave", "animation.pack_wave", "{\"carry\": [{\"from\": 0.25, \"to\": 0.5}]}", "{}",
						true)), results::addAll);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(3, results.size(), "waiting for the open pack"))
			.thenExecute(() -> EditorFiles.save(server, open, copied, jar, jar, results::add))
			.thenWaitUntil(() -> helper.assertValueEqual(4, results.size(), "waiting for the copy"))
			.thenExecute(() -> {
				helper.assertValueEqual(List.of("ucm.editor.saved", "ucm.editor.saved", "ucm.editor.saved", "ucm.editor.copied"),
					results.stream().map(EditorFiles.Result::message).toList(), "messages");
				helper.assertTrue(content(openData).keySet().containsAll(List.of("pack_open/ucm/animations/wave.json",
					"ucmgametest/ucm/events/join_float.json")), "open pack: " + content(openData).keySet());
				helper.assertTrue(Scripts.current().animation(ResourceLocation.parse("pack_open:pack_wave")) != null, "new files didn't load");
				helper.assertTrue(content(openData).get("pack_open/ucm/animations/wave.json").contains("carry"), "rows aren't in the file");
				helper.assertValueEqual(untouched.get(), content(otherFolder), "the other pack");
				EditorFiles.save(server, open, id, edited, EVENT, results::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(5, results.size(), "waiting for the save in place"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.saved", results.get(4).message(), "save in place");
				helper.assertValueEqual(edited, content(otherFolder).get("data/pack_other/ucm/events/first.json"), "file in the other pack");
				helper.assertFalse(Files.exists(openData.resolve("pack_other")), "also wrote a copy to the open pack");
				EditorFiles.delete(server, open, id, results::add);
				helper.assertValueEqual("ucm.editor.other_pack", results.get(5).message(), "delete that named the wrong pack");
				helper.assertTrue(Files.exists(otherFolder.resolve("data/pack_other/ucm/events/first.json")), "deleted from a pack nobody named");
				EditorFiles.delete(server, other, id, results::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(7, results.size(), "waiting for the delete"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.deleted", results.get(6).message(), "delete in the other pack");
				helper.assertFalse(content(otherFolder).containsKey("data/pack_other/ucm/events/first.json") || loaded(id), "deleted file is still there");
				delete(openData.getParent());
				delete(otherFolder);
				cleaned.set(select(server, before));
			})
			.thenWaitUntil(() -> helper.assertTrue(cleaned.get().get() != null, "waiting for the cleanup"))
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_packs_change")
	public static void changePack(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		ResourceManager resources = server.getResourceManager();
		String pack = "file/pack_plain";
		make(helper, "Pack plain", pack);
		Path folder = packs(server).resolve("pack_plain");
		Files.writeString(folder.resolve("pack.mcmeta"), """
			{"pack": {"pack_format": 47, "supported_formats": [40, 60], "description": "old"}, "filter": {"block": [{"namespace": "nobody"}]}}""");
		List<EditorPacks.Made> changed = new ArrayList<>();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		EditorPacks.change(player, pack, "Guest", "", null, changed::add);
		player.discard();
		EditorPacks.change(server, "file/../datapacks/pack_plain", "Outside", "", null, changed::add);
		EditorPacks.change(server, pack, "Fancy pack", "What it does", null, changed::add);
		List<EditorPacks.Pack> listed = EditorPacks.list(server);
		Map<String, String> files = content(folder);
		delete(folder);
		helper.assertValueEqual(List.of("ucm.editor.no_permission", "ucm.editor.zip.pack_gone", "ucm.editor.pack.changed"),
			changed.stream().map(EditorPacks.Made::message).toList(), "answers");
		helper.assertValueEqual(JsonParser.parseString("""
			{"pack": {"pack_format": 47, "supported_formats": [40, 60], "description": "What it does"},
				"filter": {"block": [{"namespace": "nobody"}]}, "ucm": {"name": "Fancy pack"}}"""),
			JsonParser.parseString(files.get("pack.mcmeta")), "pack.mcmeta");
		helper.assertTrue(listed.contains(new EditorPacks.Pack(pack, "Fancy pack", "What it does", "pack_plain", 0, 0)), "not listed: " + listed);
		helper.assertTrue(server.getResourceManager() == resources, "a new name reloaded");
		helper.succeed();
	}

	private static byte[] png(int width, int height) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", out);
		return out.toByteArray();
	}

	@GameTest(template = "empty", batch = "ucm_editor_packs_icon")
	public static void packIcon(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		String pack = "file/pack_icon";
		make(helper, "Pack icon", pack);
		Path folder = packs(server).resolve("pack_icon"), icon = folder.resolve("pack.png");
		byte[] png = png(16, 16);
		List<EditorPacks.Made> changed = new ArrayList<>();
		for (byte[] bad : List.of("no picture".getBytes(StandardCharsets.UTF_8), Arrays.copyOf(png, EditorPacks.MAX_ICON + 1), png(16, 8),
			png(513, 513))) {
			EditorPacks.change(server, pack, "Not this", "", bad, changed::add);
		}
		boolean refused = !Files.exists(icon) && !Files.readString(folder.resolve("pack.mcmeta")).contains("Not this");
		EditorPacks.change(server, pack, "Pack icon", "", png, changed::add);
		byte[] written = Files.readAllBytes(icon);
		boolean listed = EditorPacks.list(server).stream().anyMatch(each -> each.id().equals(pack) && each.icon() != 0);
		EditorPacks.change(server, pack, "Pack icon", "", null, changed::add);
		boolean kept = Files.exists(icon);
		EditorPacks.change(server, pack, "Pack icon", "", new byte[0], changed::add);
		boolean removed = !Files.exists(icon);
		// a non empty folder where pack.png goes, so writing the icon fails
		Files.createDirectories(icon.resolve("full"));
		String meta = Files.readString(folder.resolve("pack.mcmeta"));
		EditorPacks.change(server, pack, "Not this", "", png, changed::add);
		boolean whole = Files.readString(folder.resolve("pack.mcmeta")).equals(meta) && !Files.exists(folder.resolve("pack.png.tmp"))
			&& !Files.exists(folder.resolve("pack.mcmeta.tmp"));
		String ok = "ucm.editor.pack.changed";
		helper.assertValueEqual(List.of("ucm.editor.pack.icon.not_png", "ucm.editor.pack.icon.too_big", "ucm.editor.pack.icon.not_square",
			"ucm.editor.pack.icon.too_wide", ok, ok, ok, "ucm.editor.io_failed"), changed.stream().map(EditorPacks.Made::message).toList(),
			"answers");
		helper.assertTrue(refused, "a refused icon changed the pack");
		helper.assertTrue(Arrays.equals(png, written) && listed, "not the same picture, or not listed");
		helper.assertTrue(kept && removed, "kept " + kept + ", removed " + removed);
		helper.assertTrue(whole, "a failed save left half of it");
		helper.succeed();
	}

	private static List<Path> trashed(MinecraftServer server) {
		Path deleted = packs(server).resolveSibling("ucm_deleted");
		if (!Files.exists(deleted)) return List.of();
		try (Stream<Path> all = Files.list(deleted)) {
			return all.filter(path -> path.getFileName().toString().startsWith("pack_trash-")).toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@GameTest(template = "empty", batch = "ucm_editor_packs_trash", timeoutTicks = 1000)
	public static void deletePack(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		List<String> before = List.copyOf(server.getPackRepository().getSelectedIds());
		String trash = "file/pack_trash", id = "pack_trash:events/first";
		Path folder = packs(server).resolve("pack_trash"), dropped = packs(server).resolve("pack_dropped");
		make(helper, "Pack trash", trash);
		trashed(server).forEach(PackTests::delete);
		Files.createDirectories(folder.resolve("data/pack_trash/function"));
		Files.writeString(folder.resolve("data/pack_trash/function/hello.mcfunction"), "say hello");
		List<EditorFiles.Result> saved = new ArrayList<>();
		List<EditorPacks.Deleted> deleted = new ArrayList<>();
		AtomicReference<Map<String, String>> all = new AtomicReference<>(), inTrash = new AtomicReference<>();
		AtomicReference<List<String>> on = new AtomicReference<>(), off = new AtomicReference<>();
		AtomicReference<AtomicReference<Boolean>> cleaned = new AtomicReference<>();
		Consumer<AddReloadListenerEvent> fail = event -> event.addListener((barrier, manager, prepare, apply, background, game) ->
			CompletableFuture.failedFuture(new IllegalStateException("made to fail")));
		EditorFiles.save(server, trash, id, EVENT, "null", saved::add);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(1, saved.size(), "waiting for the save"))
			.thenExecute(() -> {
				helper.assertTrue(loaded(id), "event isn't loaded");
				make(helper, "Pack dropped", "file/pack_dropped");
				all.set(content(packs(server)));
				inTrash.set(content(folder));
				on.set(List.copyOf(server.getPackRepository().getSelectedIds()));
				off.set(server.getWorldData().getDataConfiguration().dataPacks().getDisabled());
				helper.assertTrue(EditorPacks.list(server).contains(new EditorPacks.Pack(trash, "Pack trash", "", "pack_trash", 2, 0)),
					"files in the pack: " + EditorPacks.list(server));
				ServerPlayer player = helper.makeMockServerPlayerInLevel();
				EditorPacks.delete(player, trash, deleted::add);
				player.discard();
				for (String gone : List.of("file/pack_gone", "file/../datapacks/pack_trash", "file/", "vanilla", ""))
					EditorPacks.delete(server, gone, deleted::add);
				helper.assertValueEqual(List.of("ucm.editor.pack.delete.no_permission", "ucm.editor.zip.pack_gone", "ucm.editor.zip.pack_gone",
					"ucm.editor.zip.pack_gone", "ucm.editor.zip.pack_gone", "ucm.editor.zip.pack_gone"),
					deleted.stream().map(EditorPacks.Deleted::message).toList(), "refused");
				helper.assertValueEqual(all.get(), content(packs(server)), "files after the refusals");
				deleted.clear();
				// a read only folder can't be renamed or deleted, but what's in data/pack_trash can
				folder.toFile().setWritable(false);
				EditorPacks.delete(server, trash, deleted::add);
				folder.toFile().setWritable(true);
				helper.assertValueEqual("ucm.editor.pack.delete.failed", deleted.getFirst().message(), "message of the one that's stuck");
				helper.assertValueEqual(all.get(), content(packs(server)), "files after the one that's stuck");
				helper.assertTrue(trashed(server).isEmpty(), "the stuck one left a copy");
				deleted.clear();
				NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, fail);
				EditorPacks.delete(server, trash, answer -> {
					NeoForge.EVENT_BUS.unregister(fail);
					deleted.add(answer);
				});
			})
			.thenWaitUntil(() -> helper.assertValueEqual(1, deleted.size(), "waiting for the reload that fails"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.pack.delete.reload_failed", deleted.getFirst().message(), "message of the failed one");
				helper.assertValueEqual(all.get(), content(packs(server)), "files after the failed one");
				helper.assertValueEqual(on.get(), List.copyOf(server.getPackRepository().getSelectedIds()), "packs that are on after the failed one");
				helper.assertTrue(loaded(id) && trashed(server).isEmpty(), "the failed one deleted something");
				EditorPacks.delete(server, trash, deleted::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(2, deleted.size(), "waiting for the delete"))
			.thenExecute(() -> {
				EditorPacks.Deleted answer = deleted.get(1);
				helper.assertTrue(answer.ok() && answer.name().equals("Pack trash")
					&& answer.files().stream().noneMatch(file -> file.id().equals(id)), "answer: " + answer.message());
				helper.assertValueEqual(1, trashed(server).size(), "folders in ucm_deleted");
				helper.assertValueEqual(inTrash.get(), content(trashed(server).getFirst()), "files in ucm_deleted");
				all.get().keySet().removeIf(file -> file.startsWith("pack_trash/"));
				helper.assertValueEqual(all.get(), content(packs(server)), "the other packs");
				helper.assertFalse(loaded(id), "its event still runs");
				helper.assertValueEqual(on.get().stream().filter(pack -> !pack.equals(trash)).toList(),
					server.getWorldData().getDataConfiguration().dataPacks().getEnabled(), "packs that are on");
				helper.assertValueEqual(off.get(), server.getWorldData().getDataConfiguration().dataPacks().getDisabled(), "packs that are off");
				trashed(server).forEach(PackTests::delete);
				packs(server).resolveSibling("ucm_deleted").toFile().delete();
				delete(dropped);
				cleaned.set(select(server, before));
			})
			.thenWaitUntil(() -> helper.assertTrue(cleaned.get().get() != null, "waiting for the cleanup"))
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_packs_old", timeoutTicks = 300)
	public static void oldWorld(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		List<String> before = List.copyOf(server.getPackRepository().getSelectedIds());
		Path folder = packs(server).resolve("ucm"), aside = packs(server).resolveSibling("ucm_aside");
		// an existing aside folder means the last run stopped halfway, don't overwrite it
		if (!Files.exists(aside) && Files.exists(folder)) Files.move(folder, aside);
		delete(folder);
		String id = "old_world:events/float";
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		AtomicReference<AtomicReference<Boolean>> ready = new AtomicReference<>(select(server,
			before.stream().filter(pack -> !pack.equals(EditorFiles.PACK)).toList()));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get().get() != null, "waiting for the ucm pack to go"))
			.thenExecute(() -> EditorFiles.save(server, EditorFiles.PACK, id, EVENT, "null", saved::set))
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.saved", saved.get().message(), "message");
				helper.assertValueEqual(EVENT, content(folder).get("data/old_world/ucm/events/float.json"), "saved file");
				helper.assertTrue(loaded(id), "event isn't loaded");
				helper.assertTrue(EditorPacks.list(server).contains(new EditorPacks.Pack(EditorFiles.PACK, "ucm", "UCM scripts made in the editor",
					"old_world", 1, 0)), "not listed: " + EditorPacks.list(server));
				delete(folder);
				try {
					if (Files.exists(aside)) Files.move(aside, folder);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				ready.set(select(server, before));
			})
			.thenWaitUntil(() -> helper.assertTrue(ready.get().get() != null, "waiting for the cleanup"))
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_packs_refused")
	public static void refusals(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		Path taken = packs(server).resolve("Pack_Taken");
		Files.createDirectories(taken);
		Files.writeString(taken.resolve("notes.txt"), "mine");
		Map<String, String> before = content(packs(server));
		List<EditorPacks.Made> made = new ArrayList<>();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		EditorPacks.make(player, "Pack guarded", made::add);
		player.discard();
		EditorPacks.make(server, "?! ...", made::add);
		EditorPacks.make(server, "pack taken", made::add);
		List<EditorFiles.Result> saves = new ArrayList<>();
		for (String gone : List.of("file/pack_gone", "file/../pack_gone", "vanilla", ""))
			EditorFiles.save(server, gone, "pack_gone:events/x", EVENT, "null", saves::add);
		Map<String, String> after = content(packs(server));
		boolean guarded = Files.exists(packs(server).resolve("pack_guarded")), escaped = Files.exists(packs(server).resolveSibling("pack_gone"));
		delete(taken);
		helper.assertValueEqual(List.of("ucm.editor.no_permission", "ucm.editor.pack.bad_name", "ucm.editor.pack.taken"),
			made.stream().map(EditorPacks.Made::message).toList(), "refused packs");
		helper.assertTrue(made.stream().noneMatch(EditorPacks.Made::ok), "a refused pack says ok");
		helper.assertTrue(saves.size() == 4 && saves.stream().allMatch(save -> !save.ok() && save.message().equals("ucm.editor.pack.gone")),
			"saves into packs that aren't there: " + saves.stream().map(EditorFiles.Result::message).toList());
		helper.assertValueEqual(before, after, "files after the refusals");
		helper.assertFalse(guarded || escaped, "a refused one made a folder");
		helper.succeed();
	}

	// a guest's save stays in the world, the test server has no owner to save as
	@GameTest(template = "empty", batch = "ucm_editor_packs_folder", timeoutTicks = 400)
	public static void copyToFolder(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		List<String> before = List.copyOf(server.getPackRepository().getSelectedIds());
		String pack = "file/pack_copied", hit = "data/pack_copied/ucm/events/hit.json";
		make(helper, "Pack copied", pack);
		Path source = packs(server).resolve("pack_copied/" + hit), folder = Files.createTempDirectory("ucm_copied"), copy = folder.resolve(hit);
		Files.createDirectories(source.getParent());
		Files.writeString(source, EVENT);
		ServerPlayer guest = helper.makeMockServerPlayerInLevel();
		server.getPlayerList().getOps().add(new ServerOpListEntry(guest.getGameProfile(), 2, false));
		List<PackMirrors.State> states = new ArrayList<>();
		List<EditorFiles.Result> saves = new ArrayList<>();
		AtomicReference<AtomicReference<Boolean>> cleaned = new AtomicReference<>();
		PackMirrors.set(server, pack, folder.toString(), false, states::add);
		EditorFiles.save(guest, pack, "pack_copied:events/busy", EVENT, "null", saves::add);
		EditorPacks.make(server, "Pack busy", made -> helper.assertValueEqual("ucm.editor.busy", made.message(), "new pack while copying"));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(1, states.size(), "waiting for the copy"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.busy", saves.getFirst().message(), "save while copying");
				helper.assertValueEqual("ucm.editor.mirror.on", states.getFirst().message(), "turned on");
				helper.assertValueEqual(Map.of(hit, EVENT), content(folder), "copied files");
				EditorFiles.save(guest, pack, "pack_copied:events/guest", EVENT, "null", saves::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(2, saves.size(), "waiting for the save"))
			.thenExecute(() -> {
				helper.assertTrue(saves.getLast().ok() && saves.getLast().copied().isEmpty(), "guest's save: " + saves.getLast().message());
				helper.assertValueEqual(Map.of(hit, EVENT), content(folder), "files after a guest's save");
				write(copy, "by hand");
				write(source, EVENT.replace("sheep", "cow"));
				PackMirrors.set(server, pack, folder.toString(), false, states::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(2, states.size(), "waiting for the question"))
			.thenExecute(() -> {
				helper.assertValueEqual(List.of(hit), states.getLast().files(), "files it asks about");
				helper.assertValueEqual("by hand", content(folder).get(hit), "changed copy");
				PackMirrors.set(server, pack, "", false, states::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(3, states.size(), "waiting to turn it off"))
			.thenExecute(() -> {
				helper.assertValueEqual("", PackMirrors.state(server, pack).folder(), "folder when it's off");
				PackMirrors.set(server, pack, folder.toString(), true, states::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(4, states.size(), "waiting to turn it on again"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.mirror.on", states.getLast().message(), "turned on again");
				FileUtils.deleteQuietly(packs(server).resolve("pack_copied/pack.mcmeta").toFile());
				EditorFiles.save(guest, pack, "pack_copied:events/guest", EVENT.replace("sheep", "cow"), "", saves::add);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(3, saves.size(), "waiting for the save that remakes the pack"))
			.thenExecute(() -> {
				helper.assertTrue(saves.getLast().ok(), "save that remakes the pack: " + saves.getLast().message());
				helper.assertValueEqual("", PackMirrors.state(server, pack).folder(), "folder of a pack a guest remade");
				server.getPlayerList().deop(guest.getGameProfile());
				guest.discard();
				delete(folder);
				delete(packs(server).resolve("pack_copied"));
				cleaned.set(select(server, before));
			})
			.thenWaitUntil(() -> helper.assertTrue(cleaned.get().get() != null, "waiting for the cleanup"))
			.thenSucceed();
	}

	private static void write(Path file, String text) {
		try {
			Files.writeString(file, text);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
