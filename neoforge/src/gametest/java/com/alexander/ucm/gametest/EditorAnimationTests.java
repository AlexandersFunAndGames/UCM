package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationContact;
import com.alexander.ucm.anim.AnimationEffect;
import com.alexander.ucm.anim.AnimationRows;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.editor.anim.MobAttack;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.EditorErrorsPayload;
import com.alexander.ucm.neoforge.EditorRowCheckPayload;
import com.alexander.ucm.neoforge.EditorRowsPayload;
import com.alexander.ucm.neoforge.EditorSectionPayload;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpList;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

// reloads swap every loaded event, these tests stay out of the default batch
@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class EditorAnimationTests {
	private static void saveAnimation(MinecraftServer server, String id, String name, String json, String base, Consumer<EditorFiles.Result> reply) {
		EditorFiles.save(server, EditorFiles.PACK, List.of(new EditorFiles.Edit(id, name, json, base)), results -> reply.accept(results.getFirst()));
	}

	private static void saveAnimation(ServerPlayer player, String id, String name, String json, String base, Consumer<EditorFiles.Result> reply) {
		EditorFiles.save(player, EditorFiles.PACK, List.of(new EditorFiles.Edit(id, name, json, base)), results -> reply.accept(results.getFirst()));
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
				helper.assertValueEqual(List.of("ucm.editor.not_found", "ucm.editor.not_found", "ucm.editor.bad_animation",
					"ucm.editor.bad_animation", "ucm.editor.bad_json", "ucm.editor.changed_on_disk", "ucm.editor.changed_on_disk",
					"ucm.editor.no_permission"),
					refused.stream().map(EditorFiles.Result::message).toList(), "reject messages");
				helper.assertValueEqual(SWINGS_JSON, EditorTests.read(file), "file after refused saves");
				saveAnimation(server, SWINGS, "animation.editor_a", edited, "", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> {
				helper.assertTrue(saved.get().ok() && saved.get().message().equals("ucm.editor.saved"), "save failed: " + saved.get().message());
				JsonElement written = JsonParser.parseString(EditorTests.read(file)).getAsJsonObject().get("animations");
				helper.assertValueEqual(JsonParser.parseString(edited), written.getAsJsonObject().get("animation.editor_a"), "saved animation");
				helper.assertValueEqual(other.toString(), written.getAsJsonObject().get("animation.editor_b").toString(), "the other animation");
				helper.assertValueEqual(JsonParser.parseString(SWINGS_JSON).getAsJsonObject().get("ucm"),
					JsonParser.parseString(EditorTests.read(file)).getAsJsonObject().get("ucm"), "events in the file");
				helper.assertFalse(Files.exists(copy), "also wrote a copy to the ucm pack");
				Vector3f head = new Vector3f();
				Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_a")).bones().get("head").rotation().sample(0,
					new MolangContext(), head);
				helper.assertTrue(Math.abs(head.x - Math.toRadians(45)) < 1e-4, "the reload still has the old pose");
				saved.set(null);
				saveAnimation(server, SWINGS, "animation.editor_a.first_person", edited, "null", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the new animation"))
			.thenExecute(() -> {
				helper.assertTrue(saved.get().ok(), "new animation refused: " + saved.get().message());
				helper.assertTrue(Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_a.first_person")) != null,
					"new animation didn't load");
				helper.assertValueEqual(3, JsonParser.parseString(EditorTests.read(file)).getAsJsonObject().getAsJsonObject("animations").size(),
					"animations in the file");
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
		JsonObject before = JsonParser.parseString(EditorTests.read(file)).getAsJsonObject();
		String id = "ucmgametest:animations/editor_rows", name = "animation.editor_rows_a", rows = "{\"carry\": [{\"from\": 0.25, \"to\": 0.5}]}";
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				List<EditorFiles.Result> refused = new ArrayList<>();
				saveRows(server, id, "animation.nope", rows, "", refused::add);
				saveRows(server, id, name, "[]", "", refused::add);
				helper.assertValueEqual(List.of("ucm.editor.bad_rows", "ucm.editor.bad_json"),
					refused.stream().map(EditorFiles.Result::message).toList(), "reject messages");
				saveRows(server, id, name, rows, "{}", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.saved", saved.get().message(), "message");
				JsonObject expected = before.deepCopy();
				expected.getAsJsonObject("ucm").add(name, JsonParser.parseString(rows));
				helper.assertValueEqual(expected, JsonParser.parseString(EditorTests.read(file)), "file with the rows");
				helper.assertValueEqual(1, Scripts.current().animationCarries().get(ResourceLocation.parse("ucmgametest:editor_rows_a")).size(),
					"rows in the game");
				saved.set(null);
				saveRows(server, id, name, "{}", rows, saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the second reload"))
			.thenExecute(() -> helper.assertValueEqual(before, JsonParser.parseString(EditorTests.read(file)), "file without them again"))
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_effects", timeoutTicks = 300)
	public static void saveEffectRows(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		AtomicReference<Boolean> ready = new AtomicReference<>();
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		Path effects = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm_editor_effects/data/ucmgametest/ucm/effects");
		Files.createDirectories(effects);
		Files.writeString(effects.resolve("editor_effects.json"),
			"{\"values\": {\"power\": 1}, \"layers\": [{\"type\": \"particle\", \"particle\": \"minecraft:flame\"}]}");
		rowsFile(server, "editor_effects", ready);
		String id = "ucmgametest:animations/editor_effects", name = "animation.editor_effects_a";
		ResourceLocation file = ResourceLocation.parse(id), effect = ResourceLocation.parse("ucmgametest:editor_effects");

		Rows rows = new Rows(file, name, new JsonObject(), 1);
		Rows.Spot played = rows.add(Rows.Kind.EFFECTS, 0.25F), contact = rows.add(Rows.Kind.CONTACTS, 0.5F);
		for (Rows.Spot spot : List.of(played, contact)) rows.set(spot, "effect", new JsonPrimitive("editor_effects"));
		rows.set(played, "values", JsonParser.parseString("{\"power\": 2}"));
		rows.set(contact, "hand", new JsonPrimitive("off"));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> saveRows(server, id, name, rows.json().toString(), "{}", saved::set))
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.saved", saved.get().message(), "message");
				List<LoadError> errors = Scripts.current().errors().stream().filter(error -> error.path().startsWith("ucm." + name)).toList();
				helper.assertValueEqual(List.of(), errors, "errors");
				JsonElement sent = AnimationRows.forClients(Scripts.current().animationFiles().get(file));
				Map<Where, Animation> spots = new HashMap<>();
				Animations.load(Map.of(file, sent), new ArrayList<>(), new HashMap<>(), spots, new HashSet<>());
				ResourceLocation animation = ResourceLocation.parse("ucmgametest:editor_effects_a");
				helper.assertValueEqual(List.of(new AnimationEffect(0.25F, effect, Map.of("power", 2F))),
					AnimationEffect.load(Map.of(file, sent), spots).get(animation), "effects on the client");
				helper.assertValueEqual(List.of(new AnimationContact(0.5F, 0.75F, effect, InteractionHand.OFF_HAND, 0, Map.of())),
					AnimationContact.load(Map.of(file, sent), spots).get(animation), "contacts on the client");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_rows_stale", timeoutTicks = 300)
	public static void saveRowsChanged(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		AtomicReference<Boolean> ready = new AtomicReference<>();
		AtomicReference<EditorFiles.Result> saved = new AtomicReference<>();
		Path file = rowsFile(server, "editor_stale_rows", ready);
		String id = "ucmgametest:animations/editor_stale_rows", name = "animation.editor_stale_rows_b",
			rows = "{\"carry\": [{\"from\": 0.25, \"to\": 0.5}]}";
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				JsonObject opened = JsonParser.parseString(EditorTests.read(file)).getAsJsonObject();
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
				helper.assertValueEqual(opened.toString(), EditorTests.read(file), "file after the refused save");
				saveRows(server, id, name, rows, "", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the save reload"))
			.thenExecute(() -> helper.assertValueEqual(JsonParser.parseString(rows),
				JsonParser.parseString(EditorTests.read(file)).getAsJsonObject().getAsJsonObject("ucm").get(name), "rows after the second save"))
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
				JsonObject root = JsonParser.parseString(EditorTests.read(copy)).getAsJsonObject(), written = root.getAsJsonObject("animations");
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
				helper.assertValueEqual(Set.of("animation.events.slam", "animation.events.loop"), root.getAsJsonObject("ucm").keySet(),
					"animations with events in the copy");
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
		for (String bad : List.of("ucmgametest:animations/../events/x", "ucmgametest:animations/../../../x", "ucmgametest:animations//x",
			"../x:animations/x", "ucmgametest:events/x", "ucmgametest:animationsx/x", "ucmgametest:animations/")) {
			saveAnimation(server, bad, "animation.editor_new_a", empty, "null", refused::add);
		}
		helper.assertValueEqual(List.of("ucm.editor.no_permission", "ucm.editor.not_found", "ucm.editor.bad_animation", "ucm.editor.name_taken"),
			refused.stream().limit(4).map(EditorFiles.Result::message).toList(), "reject messages");
		helper.assertTrue(refused.size() == 11 && refused.stream().skip(4).allMatch(result -> result.message().equals("ucm.editor.bad_id")),
			"bad ids: " + refused.stream().map(EditorFiles.Result::message).toList());
		helper.assertFalse(Files.exists(path), "a refused save wrote " + path);
		saveAnimation(server, NEW, "animation.editor_new_a", empty, "null", saved::set);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the new file"))
			.thenExecute(() -> {
				helper.assertTrue(saved.get().ok() && saved.get().message().equals("ucm.editor.saved"), "new file refused: " + saved.get().message());
				helper.assertTrue(saved.get().errors().isEmpty(), "an empty animation has errors: " + saved.get().errors());
				helper.assertValueEqual(1F, Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_new_a")).length(),
					"length in the game");
				saved.set(null);
				saveAnimation(server, NEW, "animation.editor_new_b", keyed, "null", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the second one"))
			.thenExecute(() -> {
				JsonObject written = JsonParser.parseString(EditorTests.read(path)).getAsJsonObject().getAsJsonObject("animations");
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

	@GameTest(template = "empty", batch = "ucm_editor_off", timeoutTicks = 400)
	public static void savesOverTurnedOffPack(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		Path data = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm/data/ucmgametest/ucm");
		Path animations = data.resolve("animations/editor_off.json"), event = data.resolve("events/editor_off.json");
		String id = "ucmgametest:animations/editor_off", name = "animation.editor_off", eventId = "ucmgametest:events/editor_off";
		String mine = "{\"animation_length\": 3, \"bones\": {}}", edited = "{\"animation_length\": 1, \"bones\": {}}";
		String bats = EditorTests.FLOAT_JSON.replace("sheep", "bat"), parrots = EditorTests.FLOAT_JSON.replace("sheep", "parrot");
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
				helper.assertValueEqual(List.of("ucm.editor.not_found", "ucm.editor.changed_on_disk"),
					refused.stream().map(EditorFiles.Result::message).toList(), "reject messages");
				saveAnimation(server, id, name, edited, "", saved::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(saved.get() != null, "waiting for the overwrite"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.saved", saved.get().message(), "overwriting the animation");
				helper.assertValueEqual(JsonParser.parseString(edited),
					JsonParser.parseString(EditorTests.read(animations)).getAsJsonObject().getAsJsonObject("animations").get(name),
					"saved animation");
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
				String written = EditorTests.read(event);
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

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void mobAttacks(GameTestHelper helper) {
		String json = """
			{"entities": ["minecraft:pig", "#minecraft:skeletons"], "priority": 1, "can_start": false, "phases": [
				{"name": "windup", "duration": 0.5, "start": [{"type": "if", "condition": true,
					"then": [{"type": "play_animation", "of": "$this", "animation": "ucmgametest:test.once"}]}]},
				{"name": "hit", "until": true, "start": [{"type": "play_animation", "of": "$this", "animation": "$phase"}],
					"tick": [{"type": "play_animation", "of": "$this", "animation": "ucmgametest:test.loop"}]}]}""";
		Scripts scripts = Scripts.load(Map.of(ResourceLocation.parse("ucmgametest:goals/editor_attack"), JsonParser.parseString(json)), Side.SERVER,
			helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "errors: " + scripts.errors());
		MobAttack attack = MobAttack.of(scripts).getFirst();
		helper.assertTrue(attack.types().containsAll(List.of(EntityType.PIG, EntityType.SKELETON, EntityType.STRAY))
			&& !attack.types().contains(EntityType.ZOMBIE), "types: " + attack.types());
		helper.assertValueEqual(List.of(new MobAttack.Phase("windup", 0.5F, List.of(ResourceLocation.parse("ucmgametest:test.once"))),
			new MobAttack.Phase("hit", 0, List.of())), attack.phases(), "phases");
		helper.succeed();
	}

	private static List<CustomPacketPayload> answers(ServerPlayer player, Consumer<IPayloadContext> handler) {
		List<CustomPacketPayload> answers = new ArrayList<>();
		handler.accept((IPayloadContext) Proxy.newProxyInstance(EditorAnimationTests.class.getClassLoader(), new Class<?>[]{IPayloadContext.class},
			(proxy, method, args) -> {
			if (method.getName().equals("reply")) answers.add((CustomPacketPayload) args[0]);
			return method.getName().equals("player") ? player : null;
		}));
		return answers;
	}

	private static List<LoadError> rowErrors(ServerPlayer player, String actions) {
		Map<String, ValueType> variables = Map.of("this", ValueType.LIVING, "level", ValueType.LEVEL, "victim", ValueType.LIVING, "power",
			ValueType.NUMBER);
		return ((EditorErrorsPayload) answers(player, new EditorRowCheckPayload(3, SWINGS, actions, Optional.empty(),
			variables)::handle).getFirst()).errors();
	}

	@GameTest(template = "empty", batch = "ucm_editor")
	public static void checkRow(GameTestHelper helper) {
		ServerOpList ops = helper.getLevel().getServer().getPlayerList().getOps();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		String good = """
			[{"type": "attack", "attacker": "$this", "target": "$victim", "damage": "$power"},
				{"type": "call", "function": "ucmgametest:quit", "args": {"this": {"type": "as_player", "entity": "$this"}}}]""";
		helper.assertTrue(answers(player, new EditorRowCheckPayload(1, SWINGS, good, Optional.empty(), Map.of())::handle).isEmpty(),
			"answered someone without rights");
		ops.add(new ServerOpListEntry(player.getGameProfile(), 2, false));
		try {
			helper.assertValueEqual(List.of(), rowErrors(player, good), "errors of a fine row");
			Map<String, String> mistakes = Map.of("actions[0].target", good.replace("$victim", "$target"), "actions[0].damage",
				good.replace("$power", "$victim"),
				"actions[0].hurt", good.replace("\"damage\"", "\"hurt\""), "actions[1].function", good.replace("quit", "qiut"));
			mistakes.forEach((path, actions) -> helper.assertValueEqual(List.of(path),
				rowErrors(player, actions).stream().map(LoadError::path).toList(), "errors of " + actions));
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
		String rows = """
				{"hitboxes": [{"from": 0.1, "to": 0.3, "shape": "sphere", "range": 2,
					"actions": [{"type": "set", "property": "helth", "of": "$target", "value": 1}]}]}""";
		AtomicReference<Boolean> ready = EditorTests.addPack(server, "ucm_faults", Map.of("data/ucmgametest/ucm/animations/editor_faults.json",
			"{\"animations\": {\"" + name + "\": {\"animation_length\": 1, \"bones\": {}}}, \"ucm\": {\"" + name + "\": " + rows + "}}"));
		List<EditorFiles.Result> fixed = new ArrayList<>();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				helper.assertTrue(answers(player, new EditorRowsPayload(id)::handle).isEmpty(), "answered someone without rights");
				// op() gives level 0 on this server
				server.getPlayerList().getOps().add(new ServerOpListEntry(player.getGameProfile(), 2, false));
				EditorSectionPayload answer = (EditorSectionPayload) answers(player, new EditorRowsPayload(id)::handle).getFirst();
				helper.assertValueEqual(List.of("ucm." + name + ".hitboxes[0].actions[0].property"),
					answer.errors().stream().map(LoadError::path).toList(), "errors of the broken row");
				EditorFiles.save(server, EditorFiles.PACK, List.of(new EditorFiles.Edit(id, name, rows.replace("helth", "health"), rows, true)),
					fixed::addAll);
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

	private static final String DELETED_JSON = """
		{"format_version": "1.8.0", "animations": {
			"animation.editor_gone": {"animation_length": 1, "bones": {"head": {"rotation": [10, 0, 0]}}},
			"animation.editor_stays": {"animation_length": 2, "bones": {"body": {"rotation": ["math.sin(1)", 0, 0]}}}},
		"ucm": {"animation.editor_gone": {"carry": [{"from": 0.25, "to": 0.5}]},
			"animation.editor_stays": {"carry": [{"from": 0.5, "to": 1}]}}}""";

	@GameTest(template = "empty", batch = "ucm_editor_delete", timeoutTicks = 300)
	public static void deleteAnimation(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		String id = "ucmgametest:animations/editor_delete", user = "ucmgametest:events/editor_delete_user";
		AtomicReference<Boolean> ready = EditorTests.addPack(server, "ucm_delete", Map.of(
			"data/ucmgametest/ucm/animations/editor_delete.json", DELETED_JSON,
			"data/ucmgametest/ucm/events/editor_delete_user.json", """
				{"trigger": "entity_tick", "actions": [{"type": "play_animation", "of": "$this", "animation": "ucmgametest:editor_gone"}]}"""));
		Path pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm_delete");
		Path file = pack.resolve("data/ucmgametest/ucm/animations/editor_delete.json");
		Path kept = pack.getParent().resolveSibling("ucm_deleted/ucm_delete/data/ucmgametest/ucm/animations/editor_delete.json");
		JsonObject before = JsonParser.parseString(DELETED_JSON).getAsJsonObject();
		AtomicReference<EditorFiles.Result> deleted = new AtomicReference<>();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> {
				List<EditorFiles.Result> refused = new ArrayList<>();
				EditorFiles.delete(player, "file/ucm_delete", id, "animation.editor_gone", refused::add);
				EditorFiles.delete(server, "file/ucm_delete", "ucmgametest:animations/../../../x", "animation.editor_gone", refused::add);
				EditorFiles.delete(server, "file/ucm_delete", id, "animation.nope", refused::add);
				helper.assertValueEqual(List.of("ucm.editor.no_permission", "ucm.editor.bad_id", "ucm.editor.not_found"),
					refused.stream().map(EditorFiles.Result::message).toList(), "reject messages");
				helper.assertValueEqual(before, JsonParser.parseString(EditorTests.read(file)), "file after refusals");
				helper.assertValueEqual(List.of(user), EditorFiles.users(server, id, "animation.editor_gone"), "users");
				EditorFiles.delete(server, "file/ucm_delete", id, "animation.editor_gone", deleted::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(deleted.get() != null, "waiting for the delete reload"))
			.thenExecute(() -> {
				helper.assertValueEqual("ucm.editor.deleted", deleted.get().message(), "message");
				JsonObject expected = before.deepCopy();
				expected.getAsJsonObject("animations").remove("animation.editor_gone");
				expected.getAsJsonObject("ucm").remove("animation.editor_gone");
				helper.assertValueEqual(expected, JsonParser.parseString(EditorTests.read(file)), "file without the animation");
				helper.assertValueEqual(before, JsonParser.parseString(EditorTests.read(kept)), "kept copy");
				helper.assertTrue(Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_gone")) == null, "still loaded");
				helper.assertTrue(Scripts.current().animation(ResourceLocation.parse("ucmgametest:editor_stays")) != null, "other one is gone");
				deleted.set(null);
				EditorFiles.delete(server, "file/ucm_delete", id, "animation.editor_stays", deleted::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(deleted.get() != null, "waiting for the last delete"))
			.thenExecute(() -> {
				helper.assertTrue(deleted.get().ok(), "last delete failed: " + deleted.get().message());
				helper.assertFalse(Files.exists(file), "empty file is still there");
				player.discard();
			})
			.thenSucceed();
	}

	@GameTest(template = "empty", batch = "ucm_editor_play", timeoutTicks = 300)
	public static void playWhileAggressive(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String file = "ucmgametest:animations/husk", goal = "ucmgametest:goals/editor_wave";
		ResourceLocation animation = ResourceLocation.parse("ucmgametest:editor_wave");
		String starter = Starters.playing("minecraft:husk", animation);
		AtomicReference<Boolean> ready = EditorTests.addPack(server, "ucm_play", Map.of("data/ucmgametest/ucm/animations/husk.json",
			"{\"format_version\": \"1.8.0\", \"animations\": {\"animation.editor_wave\": {}, \"animation.editor_nod\": {}}}"));
		Path pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("ucm_play");
		Path written = pack.resolve("data/ucmgametest/ucm/goals/editor_wave.json");
		Path kept = pack.getParent().resolveSibling("ucm_deleted/ucm_play/data/ucmgametest/ucm/goals/editor_wave.json");
		AtomicReference<EditorFiles.Result> result = new AtomicReference<>();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ready.get() != null, "waiting for the pack"))
			.thenExecute(() -> EditorFiles.save(server, "file/ucm_play", goal, starter, "null", result::set))
			.thenWaitUntil(() -> helper.assertTrue(result.get() != null, "waiting for the save"))
			.thenExecute(() -> {
				helper.assertTrue(result.get().ok() && result.get().errors().isEmpty(), "save failed: " + result.get());
				helper.assertTrue(Scripts.current().goals().stream().anyMatch(loaded -> loaded.file().equals(ResourceLocation.parse(goal))), "goal not loaded");
				String changed = starter.replace("\"priority\": 5", "\"priority\": 6");
				helper.assertTrue(Starters.untouched(starter, "minecraft:husk", animation), "starter counts as changed");
				helper.assertFalse(Starters.untouched(changed, "minecraft:husk", animation), "changed goal counts as untouched");
				helper.assertTrue(Starters.plays(changed, animation), "changed goal plays it");
				helper.assertFalse(Starters.plays(changed, animation.withPath("editor_nod")), "plays the other one");
				helper.assertValueEqual(List.of(goal), EditorFiles.starterGoals(server, file, "animation.editor_wave"), "goals of the animation");
				helper.assertValueEqual(List.of(), EditorFiles.starterGoals(server, file, "animation.editor_nod"), "goals of the other one");
				result.set(null);
				EditorFiles.delete(server, "file/ucm_play", goal, result::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(result.get() != null, "waiting for the goal delete"))
			.thenExecute(() -> {
				helper.assertFalse(Files.exists(written), "goal is still there");
				helper.assertTrue(Files.exists(kept), "no copy of the goal");
				result.set(null);
				EditorFiles.save(server, "file/ucm_play", goal, starter, "null", result::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(result.get() != null, "waiting for the second save"))
			.thenExecute(() -> {
				result.set(null);
				EditorFiles.delete(server, "file/ucm_play", file, "animation.editor_wave", result::set);
			})
			.thenWaitUntil(() -> helper.assertTrue(result.get() != null, "waiting for the animation delete"))
			.thenExecute(() -> {
				helper.assertTrue(result.get().ok(), "delete failed: " + result.get().message());
				helper.assertFalse(Files.exists(written), "goal stayed after its animation");
			})
			.thenSucceed();
	}
}
