package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.neoforge.AnimationPlayPayload;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class AnimationTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Scripts load(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("functions/play"), JsonParser.parseString("""
				{"params": {"e": "living", "name": "string", "speed": "number"},
				 "body": [{"type": "play_animation", "of": "$e", "animation": "$name", "speed": "$speed", "fade_out": 0}]}"""),
			id("functions/stop"), JsonParser.parseString("""
				{"params": {"e": "living", "name": "string"}, "body": [{"type": "stop_animation", "of": "$e", "animation": "$name"}]}"""),
			id("functions/stop_all"), JsonParser.parseString("""
				{"params": {"e": "living"}, "body": [{"type": "stop_animation", "of": "$e", "fade": 0}]}""")),
			Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		return scripts;
	}

	private static void call(Scripts scripts, String function, Object... args) {
		ScriptFunction fn = scripts.function(id(function));
		fn.invoke(new Ctx(0, 100_000), args);
	}

	private static String ids(Zombie zombie) {
		return Animator.active(zombie).stream().map(playing -> playing.animation().id().getPath()).toList().toString();
	}

	@GameTest(template = "empty")
	public static void playsThenExpires(GameTestHelper helper) {
		helper.assertTrue(Scripts.current().animation(id("test.once")) != null, "gametest pack animations didn't load: " + Scripts.current().errors());
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		long start = helper.getLevel().getGameTime();
		// 0.5 seconds at double speed is 5 ticks
		call(scripts, "play", zombie, "ucmgametest:test.once", 2.0);
		call(scripts, "play", zombie, "ucmgametest:test.loop", 1.0);
		helper.assertValueEqual("[test.once, test.loop]", ids(zombie), "active after play");
		helper.runAfterDelay(3, () -> {
			helper.assertValueEqual("[test.once, test.loop]", ids(zombie), "active before the end");
			for (Playing playing : Animator.active(zombie)) {
				AnimationPlayPayload payload = AnimationPlayPayload.of(zombie, playing);
				helper.assertValueEqual((int) (helper.getLevel().getGameTime() - start), payload.elapsed(), "elapsed of " + payload.animation());
				helper.assertValueEqual(zombie.getId(), payload.entity(), "payload entity");
			}
		});
		helper.runAfterDelay(7, () -> {
			helper.assertValueEqual("[test.loop]", ids(zombie), "one shot gone after length / speed");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void stopOneOrAll(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		call(scripts, "play", zombie, "ucmgametest:test.loop", 1.0);
		call(scripts, "play", zombie, "ucmgametest:test.once", 0.1);
		call(scripts, "play", zombie, "ucmgametest:test.loop", 1.0);
		helper.assertValueEqual("[test.once, test.loop]", ids(zombie), "same id again restarts it");
		call(scripts, "stop", zombie, "ucmgametest:test.loop");
		helper.assertValueEqual("[test.once]", ids(zombie), "after stopping one");
		call(scripts, "play", zombie, "ucmgametest:test.loop", 1.0);
		call(scripts, "stop_all", zombie);
		helper.assertValueEqual("[]", ids(zombie), "after stopping all");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void unknownAnimationErrors(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		try {
			call(scripts, "play", zombie, "ucmgametest:nope", 1.0);
			helper.fail("played an animation that doesn't exist");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("ucmgametest:nope"), "error names the id: " + e.getMessage());
		}
		helper.assertValueEqual("[]", ids(zombie), "nothing active");
		helper.succeed();
	}

	private static int count(LivingEntity entity, String key) {
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(entity).get(DataKey.active(id(key)));
		return entry == null ? 0 : ((Number) entry.value()).intValue();
	}

	private static String counts(Zombie zombie) {
		return count(zombie, "event_start") + " " + count(zombie, "event_middle") + " " + count(zombie, "event_end");
	}

	private static List<Long> watch(GameTestHelper helper, Zombie zombie, String key) {
		List<Long> ticks = new ArrayList<>();
		long start = helper.getLevel().getGameTime();
		helper.onEachTick(() -> {
			while (ticks.size() < count(zombie, key)) ticks.add(helper.getLevel().getGameTime() - start);
		});
		return ticks;
	}

	private static void assertTicks(GameTestHelper helper, List<Integer> expected, List<Long> ticks, String what) {
		boolean close = expected.size() == ticks.size();
		for (int i = 0; close && i < expected.size(); i++) close = Math.abs(expected.get(i) - ticks.get(i)) <= 1;
		helper.assertTrue(close, what + " ran at ticks " + ticks + ", expected " + expected);
	}

	@GameTest(template = "empty")
	public static void eventsRunOnce(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1), stopped = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 1, 1);
		List<Long> start = watch(helper, zombie, "event_start"), middle = watch(helper, zombie, "event_middle"), end = watch(helper, zombie, "event_end");
		call(scripts, "play", zombie, "ucmgametest:events.once", 1.0);
		call(scripts, "play", stopped, "ucmgametest:events.once", 1.0);
		helper.runAfterDelay(3, () -> call(scripts, "stop", stopped, "ucmgametest:events.once"));
		helper.runAfterDelay(20, () -> {
			assertTicks(helper, List.of(0), start, "the event at 0");
			assertTicks(helper, List.of(5), middle, "the event in the middle");
			assertTicks(helper, List.of(10), end, "the event at the end");
			helper.assertValueEqual("1 0 0", counts(stopped), "start, middle and end of the stopped one");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void eventsRunEveryLoop(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		List<Long> ticks = watch(helper, zombie, "event_middle");
		call(scripts, "play", zombie, "ucmgametest:events.loop", 1.0);
		helper.runAfterDelay(18, () -> {
			assertTicks(helper, List.of(4, 14), ticks, "the looping event");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void deathStopsEvents(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1);
		call(scripts, "play", zombie, "ucmgametest:events.once", 1.0);
		helper.runAfterDelay(3, zombie::kill);
		helper.runAfterDelay(15, () -> {
			helper.assertFalse(zombie.isRemoved(), "the body is already gone");
			helper.assertValueEqual("1 0 0", counts(zombie), "start, middle and end of the killed one");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void replayOnTheLastTick(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1);
		long start = helper.getLevel().getGameTime();
		call(scripts, "play", zombie, "ucmgametest:events.once", 1.0);
		call(scripts, "play", zombie, "ucmgametest:events.once", 1.0);
		helper.runAfterDelay(10, () -> {
			helper.assertValueEqual(10L, helper.getLevel().getGameTime() - start, "ticks of the first play");
			call(scripts, "play", zombie, "ucmgametest:events.once", 1.0);
			helper.assertValueEqual("1 1 1", counts(zombie), "start, middle and end of the first play");
		});
		helper.runAfterDelay(25, () -> {
			helper.assertValueEqual("2 2 2", counts(zombie), "start, middle and end after both");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void hitboxInEvent(GameTestHelper helper) {
		Scripts scripts = load(helper);
		// husks don't burn in daylight
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1), near = helper.spawnWithNoFreeWill(EntityType.HUSK, 2, 1, 1);
		call(scripts, "play", zombie, "ucmgametest:events.slam", 1.0);
		// the event is at 0.25 seconds
		helper.runAfterDelay(3, () -> helper.assertValueEqual(near.getMaxHealth(), near.getHealth(), "health before the event"));
		helper.runAfterDelay(8, () -> {
			helper.assertTrue(near.getHealth() < near.getMaxHealth(), "the zombie in range wasn't hurt");
			helper.assertValueEqual(zombie.getMaxHealth(), zombie.getHealth(), "owner health");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void hitboxRowsHitOncePerPass(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 1, 4), near = helper.spawnWithNoFreeWill(EntityType.HUSK, 5, 1, 4), late = helper.spawnWithNoFreeWill(EntityType.HUSK, 8, 1, 4);
		List<Long> ticks = watch(helper, near, "row_hits");
		call(scripts, "play", zombie, "ucmgametest:rows.once", 1.0);
		helper.runAfterDelay(8, () -> late.moveTo(helper.absoluteVec(new Vec3(3.5, 1, 4.5))));
		helper.runAfterDelay(12, () -> {
			helper.assertValueEqual(0, count(late, "row_hits"), "hits on the one who came too late");
			call(scripts, "play", zombie, "ucmgametest:rows.loop", 1.0);
		});
		helper.runAfterDelay(30, () -> {
			assertTicks(helper, List.of(4, 16, 26), ticks, "the actions on the one in range");
			helper.assertValueEqual(0, count(zombie, "row_hits"), "hits on the one playing it");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void hitboxRowsSkipAlliesAndWalls(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 1, 4), other = helper.spawnWithNoFreeWill(EntityType.HUSK, 5, 1, 4);
		Zombie ally = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 1, 4), walled = helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 1, 6);
		for (int x = 3; x <= 5; x++) {
			for (int y = 1; y <= 3; y++) helper.setBlock(x, y, 5, Blocks.STONE);
		}
		Scoreboard scoreboard = helper.getLevel().getScoreboard();
		PlayerTeam team = scoreboard.addPlayerTeam("ucm_rows");
		scoreboard.addPlayerToTeam(zombie.getScoreboardName(), team);
		scoreboard.addPlayerToTeam(ally.getScoreboardName(), team);
		call(scripts, "play", zombie, "ucmgametest:rows.once", 1.0);
		helper.runAfterDelay(12, () -> {
			helper.assertValueEqual("1 0 0", rowHits(other, ally, walled), "hits on the other one, the ally and the one behind the wall");
			call(scripts, "play", zombie, "ucmgametest:rows.everyone", 1.0);
		});
		helper.runAfterDelay(24, () -> {
			helper.assertValueEqual("2 1 1", rowHits(other, ally, walled), "hits with allies and through_walls");
			scoreboard.removePlayerTeam(team);
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void movementRowMovesAMob(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 2, 0, 4);
		// east
		zombie.setYRot(-90);
		zombie.setYHeadRot(-90);
		zombie.setYBodyRot(-90);
		Vec3 start = zombie.position();
		call(scripts, "play", zombie, "ucmgametest:rows.lunge", 1.0);
		helper.runAfterDelay(3, () -> helper.assertTrue(zombie.position().distanceTo(start) < 0.01, "moved before the row, to " + zombie.position().subtract(start)));
		helper.runAfterDelay(16, () -> {
			Vec3 moved = zombie.position().subtract(start);
			helper.assertTrue(moved.distanceTo(new Vec3(2, 0, 0)) < 0.3, "moved " + moved + " instead of 2 blocks east");
			helper.succeed();
		});
	}

	private static String rowHits(Zombie other, Zombie ally, Zombie walled) {
		return count(other, "row_hits") + " " + count(ally, "row_hits") + " " + count(walled, "row_hits");
	}

	private static void play(GameTestHelper helper, LivingEntity entity, String animation, String inputs) {
		Scripts scripts = Scripts.load(Map.of(id("functions/play"), JsonParser.parseString("""
			{"params": {"e": "living"}, "body": [{"type": "play_animation", "of": "$e", "animation": "ucmgametest:%s"%s}]}""".formatted(animation, inputs))),
			Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		call(scripts, "play", entity);
	}

	@GameTest(template = "empty")
	public static void valuesOfAPlay(GameTestHelper helper) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1), other = helper.spawnWithNoFreeWill(EntityType.HUSK, 6, 1, 6);
		Pig near = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 1), nearOther = helper.spawnWithNoFreeWill(EntityType.PIG, 7, 1, 6);
		play(helper, zombie, "values.hurt", "");
		play(helper, other, "values.hurt", """
			, "values": {"damage": 5}""");
		try {
			play(helper, zombie, "values.hurt", """
				, "values": {"reach": 5}""");
			helper.fail("passed a value the animation doesn't have");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("reach") && e.getMessage().contains("ucmgametest:values.hurt"), "error names the value and the animation: " + e.getMessage());
		}
		helper.runAfterDelay(10, () -> {
			helper.assertValueEqual(2F, near.getMaxHealth() - near.getHealth(), "damage with the default");
			helper.assertValueEqual(5F, nearOther.getMaxHealth() - nearOther.getHealth(), "damage with the block's value");
			helper.assertValueEqual("2 5", count(near, "row_hits") + " " + count(nearOther, "row_hits"), "the value in the hitboxes");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void swingTime(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(2);
		play(helper, player, "values.second", """
			, "swing_time": true""");
		helper.assertValueEqual(2F, Animator.active(player).getFirst().speed(), "playing speed");
		helper.runAfterDelay(4, () -> helper.assertValueEqual(0, count(player, "event_middle"), "the event after 4 ticks"));
		helper.runAfterDelay(6, () -> {
			helper.assertValueEqual(1, count(player, "event_middle"), "the event after 6 ticks");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}
}
