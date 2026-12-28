package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.neoforge.AnimationPlayPayload;
import com.alexander.ucm.neoforge.HitFeedbackPayload;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// test.once is 10 ticks, test.loop 20 and events.loop 10 with an event near the middle
@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class LoopTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static void play(GameTestHelper helper, LivingEntity entity, String animation, String inputs) {
		Scripts scripts = MoveTests.load(helper, "functions/play", """
			{"params": {"e": "living"}, "body": [{"type": "play_animation", "of": "$e", "animation": "ucmgametest:%s", %s}]}""".formatted(animation, inputs));
		helper.assertTrue(scripts.errors().isEmpty(), "play_animation didn't compile: " + scripts.errors());
		scripts.function(id("play")).invoke(new Ctx(0, 100_000), entity);
	}

	// test.once, test.loop and any
	private static String playing(GameTestHelper helper, Entity entity) {
		Scripts scripts = MoveTests.load(helper,
			"functions/given", """
				{"params": {"e": "living", "name": "string"}, "returns": "boolean",
				 "result": {"type": "animation_playing", "of": "$e", "animation": "$name"}}""",
			"functions/any", """
				{"params": {"e": "living"}, "returns": "boolean", "result": {"type": "animation_playing", "of": "$e"}}""");
		helper.assertTrue(scripts.errors().isEmpty(), "animation_playing didn't compile: " + scripts.errors());
		return scripts.function(id("given")).invoke(new Ctx(0, 100_000), entity, "ucmgametest:test.once") + " "
			+ scripts.function(id("given")).invoke(new Ctx(0, 100_000), entity, "ucmgametest:test.loop") + " "
			+ scripts.function(id("any")).invoke(new Ctx(0, 100_000), entity);
	}

	private static int events(Entity entity) {
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(entity).get(DataKey.active(id("event_middle")));
		return entry == null ? 0 : ((Number) entry.value()).intValue();
	}

	private static AnimationPlayPayload readBack(GameTestHelper helper, Entity entity) {
		AnimationPlayPayload payload = AnimationPlayPayload.of(entity, Animator.visible(entity).getFirst());
		ByteBuf buf = Unpooled.buffer();
		AnimationPlayPayload.CODEC.encode(buf, payload);
		AnimationPlayPayload read = AnimationPlayPayload.CODEC.decode(buf);
		helper.assertValueEqual(payload, read, "payload read back");
		helper.assertValueEqual(0, buf.readableBytes(), "bytes left over");
		buf.release();
		return read;
	}

	@GameTest(template = "empty")
	public static void loopsForAWhile(GameTestHelper helper) {
		Zombie timed = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1), forever = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 1, 1),
			once = helper.spawnWithNoFreeWill(EntityType.HUSK, 5, 1, 1), laps = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 3);
		for (String wrong : List.of("0", "-1", "1e999")) {
			try {
				play(helper, timed, "test.once", "\"duration\": " + wrong);
				helper.fail("played with a duration of " + wrong);
			} catch (ScriptException e) {
				helper.assertTrue(e.getMessage().contains("duration"), wrong + " gave: " + e.getMessage());
			}
		}
		Scripts scripts = MoveTests.load(helper, "functions/unknown", """
			{"params": {"e": "living", "name": "string"}, "body": [{"type": "play_animation", "of": "$e", "animation": "$name"}]}""");
		try {
			scripts.function(id("unknown")).invoke(new Ctx(0, 100_000), timed, null);
			helper.fail("played an empty animation");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("the animation is empty"), "no animation gave: " + e.getMessage());
		}
		play(helper, timed, "test.once", "\"loop\": true, \"duration\": 1");
		play(helper, forever, "test.loop", "\"speed\": 1");
		play(helper, once, "test.loop", "\"loop\": false");
		// runs out in lap 3, right before its event
		play(helper, laps, "events.loop", "\"loop\": true, \"duration\": 1.1");
		helper.runAfterDelay(15, () -> {
			helper.assertValueEqual("true false true", playing(helper, timed), "timed after its own length");
			helper.assertValueEqual("false true true", playing(helper, once), "played once");
			AnimationPlayPayload sent = readBack(helper, timed);
			helper.assertTrue(sent.loop() == Animation.Loop.LOOP && sent.lasts() == 20, "a late player gets " + sent);
		});
		helper.runAfterDelay(21, () -> {
			helper.assertValueEqual("false false false", playing(helper, timed), "timed in its fade out");
			helper.assertValueEqual(1, Animator.visible(timed).size(), "still fading out");
			helper.assertValueEqual("false false false", playing(helper, once), "played once, after its length");
		});
		helper.runAfterDelay(26, () -> helper.assertTrue(Animator.visible(timed).isEmpty(), "timed is still there"));
		helper.runAfterDelay(45, () -> {
			helper.assertValueEqual("false true true", playing(helper, forever), "looping without a duration");
			helper.assertValueEqual(2, events(laps), "events in 2 and a bit laps");
			Animator.stop(forever, id("test.loop"), 10);
			helper.assertValueEqual("false false false", playing(helper, forever), "after the stop");
		});
		helper.runAfterDelay(48, () -> {
			AnimationPlayPayload sent = readBack(helper, forever);
			helper.assertTrue(sent.stopped() == 45 && sent.stopFade() == 10 && sent.elapsed() == 48, "a late player gets " + sent);
		});
		helper.runAfterDelay(57, () -> {
			helper.assertTrue(Animator.visible(forever).isEmpty(), "the stopped one never went away");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void attacksLoopAndCamerasShake(GameTestHelper helper) {
		ServerPlayer player = AttackFileTests.player(helper);
		ChannelAttributes.getOrCreateCommonChannels(player.connection.getConnection(), ConnectionProtocol.PLAY).add(HitFeedbackPayload.TYPE.id());
		Scripts scripts = MoveTests.load(helper, "functions/shake", """
			{"params": {"p": "player", "strength": "number"}, "body": [{"type": "camera_shake", "of": "$p", "strength": "$strength"}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "camera_shake didn't compile: " + scripts.errors());
		for (double strength : new double[] {2, 50, -1}) scripts.function(id("shake")).invoke(new Ctx(0, 100_000), player, strength);
		EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
		channel.flushOutbound();
		List<HitFeedbackPayload> shakes = new ArrayList<>();
		for (Object message : channel.outboundMessages()) {
			if (message instanceof ClientboundCustomPayloadPacket packet && packet.payload() instanceof HitFeedbackPayload shake) shakes.add(shake);
		}
		helper.assertValueEqual(List.of(new HitFeedbackPayload(0, 2), new HitFeedbackPayload(0, 5)), shakes, "shakes");

		helper.assertTrue(PlayerAttacks.play(player, Scripts.current().attacks().attack(id("spin")), true), "the spin didn't start");
		AttackFileTests.steps(helper, player, Map.of(
			15, () -> helper.assertTrue(PlayerAttacks.playing(player, id("spin")), "the attack ended with the first lap"),
			22, () -> helper.assertFalse(PlayerAttacks.playing(player, null), "the attack outlived its duration")));
	}
}
