package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.QuerySync;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.neoforge.AnimationPlayPayload;
import com.alexander.ucm.neoforge.QueryValuesPayload;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.store.DataKey;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class QueryTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static void mana(Entity entity, double value) {
		PlatformHelper.getInstance().dataStore(entity).set(DataKey.active(id("mana")), value, -1);
	}

	private static List<String> heard(ServerPlayer player, Entity about) {
		EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
		channel.flushOutbound();
		List<String> heard = new ArrayList<>();
		for (Object message : channel.outboundMessages()) {
			if (!(message instanceof ClientboundCustomPayloadPacket packet)) continue;
			if (packet.payload() instanceof QueryValuesPayload sent && sent.entity() == about.getId()) heard.add(sent.values().toString());
			if (packet.payload() instanceof AnimationPlayPayload play && play.entity() == about.getId()) heard.add("play");
		}
		return heard;
	}

	// a mock player never confirms its chunks, and entities are only looked at again when it changes sections
	private static ServerPlayer watching(GameTestHelper helper, Entity entity) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(entity.position());
		player.connection.chunkSender.onChunkBatchReceivedByClient(64);
		helper.runAfterDelay(10, () -> player.moveTo(entity.position().add(0, 16, 0)));
		return player;
	}

	@GameTest(template = "empty")
	public static void aQueryFollowsStoredData(GameTestHelper helper) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1);
		ServerPlayer player = watching(helper, zombie);
		mana(zombie, 3);
		String three = "{ucmgametest:rage=3.0}", seven = "{ucmgametest:rage=7.0}";
		helper.runAfterDelay(15, () -> {
			Animator.play(zombie, Scripts.current().animation(id("queries.rage")), 1, 0, 0, Double.POSITIVE_INFINITY, null, false, Map.of());
			helper.assertValueEqual(List.of(three, "play"), heard(player, zombie), "sent at the play");
		});
		helper.runAfterDelay(19, () -> {
			helper.assertValueEqual(List.of(three, "play"), heard(player, zombie), "sent while it stays the same");
			mana(zombie, 7);
		});
		helper.runAfterDelay(20, () -> {
			helper.assertValueEqual(List.of(three, "play", seven), heard(player, zombie), "sent a tick after the change");
			ServerPlayer late = watching(helper, zombie);
			helper.runAfterDelay(15, () -> {
				helper.assertValueEqual(List.of(seven, "play"), heard(late, zombie), "what a late player gets");
				zombie.discard();
				Animator.play(zombie, Scripts.current().animation(id("queries.rage")), 1, 0, 0, 1, null, false, Map.of());
				helper.assertValueEqual(Map.of(), QuerySync.sent(zombie), "kept for a mob that is gone");
				helper.succeed();
			});
		});
	}

	@GameTest(template = "empty")
	public static void aQueryReadsTheValueOfAPlay(GameTestHelper helper) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1);
		ResourceLocation animation = id("query_values.power");
		Animator.play(zombie, Scripts.current().animation(animation), 1, 0, 0, Double.POSITIVE_INFINITY, null, false, Map.of("strength", 4.0));
		helper.assertValueEqual(4F, QuerySync.sent(zombie).get(id("power")), "what it was played with");
		Scripts scripts = MoveTests.load(helper, "functions/strength", """
			{"params": {"e": "living"}, "returns": "number", "value": {"type": "animation_value", "of": "$e",
				"animation": "ucmgametest:query_values.power", "name": "strength", "fallback": -1}}""");
		helper.assertValueEqual(List.of(), scripts.errors(), "errors");
		Animator.stop(zombie, animation, 0);
		helper.assertValueEqual(-1.0, scripts.function(id("strength")).invoke(new Ctx(0, 100_000), zombie), "once it stopped");
		ResourceLocation once = id("query_values.once");
		Animator.play(zombie, Scripts.current().animation(once), 1, 0, 20, Double.POSITIVE_INFINITY, null, false, Map.of("strength", 3.0));
		helper.runAfterDelay(10, () -> {
			helper.assertValueEqual(3F, Animator.value(zombie, once, "strength"), "while it fades out");
			helper.succeed();
		});
	}

	private static String reads(String formula, String more) {
		return "{\"animations\": {\"a\": {" + more + "\"bones\": {\"head\": {\"rotation\": [\"" + formula + "\", 0, 0]}}}}}";
	}

	@GameTest(template = "empty")
	public static void queriesLoadOrSayWhy(GameTestHelper helper) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		Map.of(
			"one:queries/rage", "{\"value\": {\"type\": \"get\", \"property\": \"health\", \"of\": \"$this\"}}",
			"one:queries/health", "{\"value\": 1}",
			"one:queries/words", "{\"value\": \"angry\"}",
			"one:queries/deep/down", "{\"value\": 1}",
			"one:animations/short", reads("q.rage", ""),
			"two:animations/long", reads("q.one.rage", ""),
			"two:animations/short", reads("1 + q.rage", "").replace("\"a\"", "\"b\""),
			"one:animations/copy", reads("q.rage", "\"copy_of\": {\"file\": \"minecraft:animations/cow\", \"animation\": \"walk\"}, ").replace("\"a\"", "\"c\""),
			"one:animations/replaced", reads("q.rage", "\"copy_of\": {\"file\": \"minecraft:animations/cow\", \"animation\": \"idle\"}, \"replaces_original\": true, ")
				.replace("\"a\"", "\"d\"")
		).forEach((file, json) -> files.put(ResourceLocation.parse(file), JsonParser.parseString(json)));
		Scripts scripts = Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.merge(error.file().toString(), error.message(), (a, b) -> a + " and " + b));
		helper.assertValueEqual(Set.of("one:queries/health", "one:queries/words", "one:queries/deep/down", "two:animations/short", "one:animations/replaced"),
			errors.keySet(), "files with errors, they are " + errors);
		helper.assertTrue(errors.get("one:queries/health").contains("built in"), errors.get("one:queries/health"));
		helper.assertTrue(errors.get("one:queries/words").contains("a number or true/false"), errors.get("one:queries/words"));
		helper.assertTrue(errors.get("one:queries/deep/down").contains("no folders"), errors.get("one:queries/deep/down"));
		helper.assertTrue(errors.get("two:animations/short").contains("unknown query 'q.rage' at character 5"), errors.get("two:animations/short"));
		helper.assertTrue(errors.get("one:animations/replaced").contains("Play Animation"), errors.get("one:animations/replaced"));
		helper.assertTrue(scripts.animation(ResourceLocation.parse("one:a")) != null && scripts.animation(ResourceLocation.parse("two:a")) != null
			&& scripts.animation(ResourceLocation.parse("one:c")) != null, "the ones that read it right are there, a copy too");
		helper.succeed();
	}
}
