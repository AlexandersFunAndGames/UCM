package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.PlayedEffect;
import com.alexander.ucm.neoforge.api.EffectEvent;
import com.alexander.ucm.neoforge.api.StateEvent;
import com.alexander.ucm.neoforge.api.UcmApi;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Frame;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class ApiTests {
	private static final ResourceLocation STRIKE = ResourceLocation.parse("ucmgametest:strike");
	private static final ResourceLocation AURA = ResourceLocation.parse("ucmgametest:aura");
	private static final ResourceLocation RAGE = ResourceLocation.parse("ucmgametest:rage");

	private static Object run(Scripts scripts, String function, Object... args) {
		return scripts.function(ResourceLocation.parse("ucmgametest:" + function)).invoke(new Ctx(0, 100_000), args);
	}

	private static String strikeJson() {
		return Scripts.current().effects().get(STRIKE).json().toString();
	}

	@GameTest(template = "empty")
	public static void apiDoesWhatTheBlocksDo(GameTestHelper helper) {
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 1, 1);
		ServerPlayer near = EffectTests.player(helper, pig.position().add(5, 0, 0));
		helper.setBlock(new BlockPos(3, 1, 3), Blocks.STONE);
		Scripts scripts = MoveTests.load(helper, "effects/strike", strikeJson(),
			"functions/play", """
				{"params": {"e": "entity"}, "body": [{"type": "play_effect", "effect": "strike", "at": "$e", "from": "$e", "values": {"speed": 2}}]}""",
			"functions/entity_material", """
				{"params": {"e": "entity"}, "returns": "string", "result": {"type": "material_of", "of": "$e"}}""",
			"functions/item_material", """
				{"params": {"s": "item_stack"}, "returns": "string", "result": {"type": "item_material", "stack": "$s"}}""",
			"functions/block_material", """
				{"params": {"l": "level", "p": "vec3"}, "returns": "string", "result": {"type": "block_material", "level": "$l", "at": "$p"}}""");
		helper.assertTrue(scripts.errors().isEmpty(), "the blocks didn't compile: " + scripts.errors());

		UcmApi.playEffect(pig, STRIKE, Map.of("speed", 2F), pig);
		run(scripts, "play", pig);
		List<PlayedEffect> got = EffectTests.sent(near);
		helper.assertValueEqual(2, got.size(), "effects sent");
		helper.assertValueEqual(got.get(1), got.get(0), "the API's effect against the block's");

		helper.assertValueEqual(false, UcmApi.effectPlaying(pig, AURA), "playing before startEffect");
		UcmApi.startEffect(pig, AURA, Map.of());
		helper.assertValueEqual(true, UcmApi.effectPlaying(pig, AURA), "playing after startEffect");
		UcmApi.stopEffect(pig, AURA);
		helper.assertValueEqual(false, UcmApi.effectPlaying(pig, AURA), "playing after stopEffect");

		helper.assertValueEqual(-1.0, UcmApi.stateSecondsLeft(zombie, RAGE), "time left before the state");
		UcmApi.startState(zombie, RAGE, 2);
		helper.assertValueEqual(true, UcmApi.hasState(zombie, RAGE), "hasState after startState");
		double left = UcmApi.stateSecondsLeft(zombie, RAGE);
		helper.assertTrue(left >= 1.5 && left <= 2, "seconds left " + left);
		UcmApi.stopState(zombie, RAGE);
		helper.assertValueEqual(false, UcmApi.hasState(zombie, RAGE), "hasState after stopState");

		Vec3 stone = helper.absoluteVec(new Vec3(3.5, 1.5, 3.5));
		helper.assertValueEqual(run(scripts, "entity_material", zombie), Objects.toString(UcmApi.entityMaterial(zombie), ""), "zombie material");
		helper.assertValueEqual(run(scripts, "item_material", new ItemStack(Items.IRON_SWORD)),
			Objects.toString(UcmApi.itemMaterial(new ItemStack(Items.IRON_SWORD)), ""), "sword material");
		helper.assertValueEqual(run(scripts, "block_material", helper.getLevel(), stone),
			Objects.toString(UcmApi.blockMaterial(Blocks.STONE.defaultBlockState()), ""), "stone material");

		ResourceLocation nope = ResourceLocation.parse("ucmgametest:nope");
		try {
			UcmApi.playEffect(pig, nope, Map.of(), null);
			helper.fail("an unknown effect played");
		} catch (IllegalArgumentException e) {
			helper.assertTrue(e.getMessage().contains("ucmgametest:nope"), "message " + e.getMessage());
		}
		helper.getLevel().getServer().getPlayerList().remove(near);
		helper.succeed();
	}

	private static String log(Entity entity) {
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(entity).get(DataKey.active(ResourceLocation.parse("ucmgametest:state_log")));
		return entry == null ? "" : entry.value().toString();
	}

	@GameTest(template = "empty")
	public static void eventsSeeAndCancel(GameTestHelper helper) {
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		Zombie refused = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 1, 1);
		Zombie expiring = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 1, 1), stopped = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 4, 1, 1);
		Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 3);
		Zombie again = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 1, 3);
		ServerPlayer near = EffectTests.player(helper, pig.position().add(5, 0, 0));
		List<String> ended = new ArrayList<>();
		List<EffectEvent.Play> played = new ArrayList<>();
		// the other tests run at the same time, only touch this one's entities
		NeoForge.EVENT_BUS.addListener(EffectEvent.Play.class, event -> {
			if (event.getEntity() != pig) return;
			played.add(event);
			if (event.getEffect().equals(STRIKE) && event.getSource() == null) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener(EffectEvent.Start.class, event -> {
			if (event.getEntity() == pig) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener(StateEvent.Start.class, event -> {
			if (event.getEntity() == refused) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener(StateEvent.End.class, event -> {
			if (event.getEntity() == expiring || event.getEntity() == stopped) ended.add(event.getEntity().getId() + " " + event.isExpired());
			// only the stop below, the restart runs out after the test
			if (event.getEntity() == again && !event.isExpired()) UcmApi.startState(again, RAGE, 5);
		});

		UcmApi.playEffect(pig, STRIKE, Map.of(), null);
		helper.assertValueEqual(List.of(), EffectTests.sent(near), "sent for the canceled effect");
		UcmApi.playEffect(pig, AURA, Map.of(), null);
		helper.assertValueEqual(List.of(AURA), EffectTests.sent(near).stream().map(PlayedEffect::effect).toList(), "sent for the other one");

		UcmApi.startEffect(pig, AURA, Map.of());
		helper.assertValueEqual(false, UcmApi.effectPlaying(pig, AURA), "playing after a canceled start");

		double base = refused.getAttributeValue(Attributes.ATTACK_DAMAGE);
		UcmApi.startState(refused, RAGE, 0);
		helper.assertValueEqual(false, UcmApi.hasState(refused, RAGE), "hasState after a canceled start");
		helper.assertValueEqual(base, refused.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage");
		helper.assertValueEqual("", log(refused), "what ran for a canceled state");

		UcmApi.startState(again, RAGE, 0);
		double raging = again.getAttributeValue(Attributes.ATTACK_DAMAGE);
		UcmApi.stopState(again, RAGE);
		helper.assertValueEqual(true, UcmApi.hasState(again, RAGE), "hasState after a restart from the end event");
		helper.assertValueEqual(raging, again.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage after the restart");
		helper.assertValueEqual("start started end:false ended:false start started ", log(again), "order of on_start and on_end");

		Scripts scripts = MoveTests.load(helper, "effects/strike", strikeJson(),
			"functions/hit", """
				{"params": {"a": "living", "t": "living"}, "body": [{"type": "attack", "attacker": "$a", "target": "$t", "effect": "strike"}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		played.clear();
		run(scripts, "hit", husk, pig);
		helper.assertValueEqual(1, played.size(), "play events for the hit");
		helper.assertTrue(played.getFirst().getSource() == husk, "source of the hit's effect is " + played.getFirst().getSource());

		UcmApi.startState(expiring, RAGE, 0);
		UcmApi.startState(stopped, RAGE, 0);
		UcmApi.stopState(stopped, RAGE);
		helper.assertValueEqual(List.of(stopped.getId() + " false"), ended, "ended by stopState");
		helper.getLevel().getServer().getPlayerList().remove(near);
		helper.runAfterDelay(25, () -> {
			helper.assertValueEqual(List.of(stopped.getId() + " false", expiring.getId() + " true"), ended, "ended in the end");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void effectsOnAJoiningEntityWaitForIt(GameTestHelper helper) {
		Arrow arrow = EntityType.ARROW.create(helper.getLevel());
		arrow.setPos(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
		List<Entity> seen = new ArrayList<>();
		NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, event -> {
			if (event.getEntity() == arrow) UcmApi.playEffect(arrow, AURA, Map.of(), null);
		});
		NeoForge.EVENT_BUS.addListener(EffectEvent.Play.class, event -> {
			if (event.getEntity() == arrow) seen.add(arrow);
		});
		helper.getLevel().addFreshEntity(arrow);
		helper.assertValueEqual(List.of(), seen, "played while joining");
		helper.runAfterDelay(2, () -> {
			helper.assertValueEqual(List.of(arrow), seen, "played once it was there");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void outsideBlocksAndTriggers(GameTestHelper helper) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Scripts scripts = MoveTests.load(helper, "events/ping", """
			{"trigger": "ucmgametest:ping", "actions": [{"type": "ucmgametest:mark", "on": "$this", "tag": "$note"}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		UCMGameTest.PING.use(scripts.events(UCMGameTest.PING));
		Frame frame = UCMGameTest.PING.frame(zombie);
		frame.obj(UCMGameTest.PING_NOTE.slot(), "pinged");
		UCMGameTest.PING.fire(zombie, frame, 1000);
		helper.assertTrue(zombie.getTags().contains("pinged"), "tags " + zombie.getTags());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void addonLayersLoadOrSayWhy(GameTestHelper helper) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		Stream.of(
			Map.entry("one:effects/mark", "{\"layers\": [{\"type\": \"ucm_test:mark\", \"time\": 0.5, \"material\": \"ucm:metal\", \"text\": \"hi\"}]}"),
			Map.entry("one:effects/bad", "{\"layers\": [{\"type\": \"ucm_test:mark\"}]}"),
			Map.entry("one:effects/nobody", "{\"layers\": [{\"type\": \"ucm_test:nope\"}, {\"type\": \"flash\"}]}"),
			Map.entry("one:effects/broken", "{\"layers\": [{\"type\": \"ucm_test:broken\", \"radius\": \"x\"}]}"),
			Map.entry("one:effects/built_in", """
				{"layers": [{"type": "sound", "sound": "minecraft:ui.button.click"}, {"type": "particle", "particle": "minecraft:flame"},
					{"type": "trail", "length": 0.3}, {"type": "hitstop"}, {"type": "flash"}, {"type": "camera"}, {"type": "screen", "look": "tint"},
					{"type": "entity", "look": "tint"}, {"type": "photon", "fx": "a:b"}, {"type": "world", "look": "ring", "length": 0.5}]}""")
		).forEach(entry -> files.put(ResourceLocation.parse(entry.getKey()), JsonParser.parseString(entry.getValue())));
		Scripts scripts = Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.merge(error.file().getPath(), error.path() + ": " + error.message(), (a, b) -> a + " and " + b));
		String broken = errors.remove("effects/broken");
		helper.assertTrue(broken != null && broken.startsWith("layers[0].type: ucm_test:broken couldn't read this layer") && broken.contains("radius"),
			"error for a reader that throws: " + broken);
		helper.assertValueEqual(Map.of("effects/bad", "layers[0].text: a mark needs a text",
			"effects/nobody", "layers[0].type: unknown layer type 'ucm_test:nope', is the mod that adds it installed?"), errors, "errors");
		helper.assertValueEqual(10, scripts.effects().get(ResourceLocation.parse("one:built_in")).layers().size(), "built in layers");

		EffectFile.Custom mark = (EffectFile.Custom) scripts.effects().get(ResourceLocation.parse("one:mark")).layers().getFirst();
		helper.assertValueEqual(0.5F, mark.time(), "time");
		helper.assertValueEqual(Set.of(ResourceLocation.parse("ucm:metal")), mark.filter().material(), "material");
		helper.assertValueEqual(JsonParser.parseString("{\"text\": \"hi\"}"), mark.data(), "what the reader got");

		// clients parse what they're sent again, without materials
		Map<ResourceLocation, JsonElement> sent = new HashMap<>();
		scripts.effects().values().forEach(effect -> sent.put(effect.file(), JsonParser.parseString(effect.json().toString())));
		// from a server that has a mod this client doesn't
		sent.put(ResourceLocation.parse("one:effects/nobody"), files.get(ResourceLocation.parse("one:effects/nobody")));
		List<LoadError> clientErrors = new ArrayList<>();
		Map<ResourceLocation, EffectFile> client = EffectFile.load(sent, Map.of(), Set.of(), null, file -> new Parser(file, clientErrors));
		helper.assertValueEqual(List.of(), clientErrors, "client errors");
		helper.assertValueEqual(mark, client.get(ResourceLocation.parse("one:mark")).layers().getFirst(), "the client's layer");
		List<EffectFile.Layer> rest = client.get(ResourceLocation.parse("one:nobody")).layers();
		helper.assertTrue(rest.size() == 1 && rest.getFirst() instanceof EffectFile.Flash, "a client without the mod kept " + rest);
		helper.succeed();
	}
}
