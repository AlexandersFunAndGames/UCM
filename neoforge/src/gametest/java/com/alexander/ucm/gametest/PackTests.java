package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.event.Triggers;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.commons.io.FileUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;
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
		helper.assertTrue(EditorPacks.list(server).contains(new EditorPacks.Pack(pack, "My \"Zombies\"", "my_zombies")), "not listed: " + EditorPacks.list(server));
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
		String jar = EditorFiles.load(server, copied).json(), edited = EVENT.replace("sheep", "cow");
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
				helper.assertFalse(server.getWorldData().getDataConfiguration().dataPacks().getDisabled().contains(open), "/reload would skip the new pack");
				untouched.set(content(otherFolder));
				EditorFiles.save(server, open, List.of(new EditorFiles.Edit("pack_open:animations/wave", "animation.pack_wave", "{\"animation_length\": 1, \"bones\": {}}", "null"),
					new EditorFiles.Edit("pack_open:moves/poke", "", "{\"phases\": [{\"name\": \"poke\", \"duration\": 3}]}", "null")), results::addAll);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(3, results.size(), "waiting for the open pack"))
			.thenExecute(() -> EditorFiles.save(server, open, copied, jar, jar, results::add))
			.thenWaitUntil(() -> helper.assertValueEqual(4, results.size(), "waiting for the copy"))
			.thenExecute(() -> {
				helper.assertValueEqual(List.of("ucm.editor.saved", "ucm.editor.saved", "ucm.editor.saved", "ucm.editor.copied"), results.stream().map(EditorFiles.Result::message).toList(), "messages");
				helper.assertTrue(content(openData).keySet().containsAll(List.of("pack_open/ucm/animations/wave.json", "pack_open/ucm/moves/poke.json", "ucmgametest/ucm/events/join_float.json")), "open pack: " + content(openData).keySet());
				helper.assertTrue(Scripts.current().animation(ResourceLocation.parse("pack_open:pack_wave")) != null && Scripts.current().moves().move(ResourceLocation.parse("pack_open:poke")) != null, "new files didn't load");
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

	@GameTest(template = "empty", batch = "ucm_editor_packs_old", timeoutTicks = 300)
	public static void oldWorld(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		List<String> before = List.copyOf(server.getPackRepository().getSelectedIds());
		Path folder = packs(server).resolve("ucm"), aside = packs(server).resolveSibling("ucm_aside");
		if (!Files.exists(aside) && Files.exists(folder)) Files.move(folder, aside);
		delete(folder);
		String id = "old_world:events/float";
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		AtomicReference<AtomicReference<Boolean>> ready = new AtomicReference<>(select(server, before.stream().filter(pack -> !pack.equals(EditorFiles.PACK)).toList()));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get().get() != null, "waiting for the ucm pack to go"))
			.thenExecute(() -> EditorFiles.save(server, EditorFiles.PACK, id, EVENT, "null", saved::set))
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.saved", saved.get().message(), "message");
				helper.assertValueEqual(EVENT, content(folder).get("data/old_world/ucm/events/float.json"), "saved file");
				helper.assertTrue(loaded(id), "event isn't loaded");
				helper.assertTrue(EditorPacks.list(server).contains(new EditorPacks.Pack(EditorFiles.PACK, "ucm", "old_world")), "not listed: " + EditorPacks.list(server));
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
		for (String gone : List.of("file/pack_gone", "file/../pack_gone", "vanilla", "")) EditorFiles.save(server, gone, "pack_gone:events/x", EVENT, "null", saves::add);
		Map<String, String> after = content(packs(server));
		boolean guarded = Files.exists(packs(server).resolve("pack_guarded")), escaped = Files.exists(packs(server).resolveSibling("pack_gone"));
		delete(taken);
		helper.assertValueEqual(List.of("ucm.editor.no_permission", "ucm.editor.pack.bad_name", "ucm.editor.pack.taken"), made.stream().map(EditorPacks.Made::message).toList(), "refused packs");
		helper.assertTrue(made.stream().noneMatch(EditorPacks.Made::ok), "a refused pack says ok");
		helper.assertTrue(saves.size() == 4 && saves.stream().allMatch(save -> !save.ok() && save.message().equals("ucm.editor.pack.gone")), "saves into packs that aren't there: " + saves.stream().map(EditorFiles.Result::message).toList());
		helper.assertValueEqual(before, after, "files after the refusals");
		helper.assertFalse(guarded || escaped, "a refused one made a folder");
		helper.succeed();
	}
}
