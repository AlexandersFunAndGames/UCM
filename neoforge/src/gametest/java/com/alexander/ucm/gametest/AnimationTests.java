package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.anim.AnimationRows;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.anim.Walk;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Strike;
import com.alexander.ucm.neoforge.AnimationPlayPayload;
import com.alexander.ucm.neoforge.MoveCarryPayload;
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
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;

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

	@GameTest(template = "empty")
	public static void tooFastErrors(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		try {
			call(scripts, "play", zombie, "ucmgametest:test.loop", 100.5);
			helper.fail("played at 100.5 times the speed");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("speed can't be 100.5"), "error names the speed: " + e.getMessage());
		}
		helper.assertValueEqual("[]", ids(zombie), "nothing active");
		call(scripts, "play", zombie, "ucmgametest:test.loop", 100.0);
		helper.assertValueEqual("[test.loop]", ids(zombie), "active at the limit");
		helper.succeed();
	}

	private static int count(LivingEntity entity, String key) {
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(entity).get(DataKey.active(id(key)));
		return entry == null ? 0 : ((Number) entry.value()).intValue();
	}

	private static String counts(LivingEntity entity) {
		return count(entity, "event_start") + " " + count(entity, "event_middle") + " " + count(entity, "event_end");
	}

	// ticks since this call at which the count went up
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
		// a dead mob's body stays for 20 ticks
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
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1), near = helper.spawnWithNoFreeWill(EntityType.HUSK, 2, 1, 1);
		call(scripts, "play", zombie, "ucmgametest:events.slam", 1.0);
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
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 1, 4), near = helper.spawnWithNoFreeWill(EntityType.HUSK, 5, 1, 4),
			late = helper.spawnWithNoFreeWill(EntityType.HUSK, 8, 1, 4);
		List<Long> ticks = watch(helper, near, "row_hits");
		// rows are active from 0.2 to 0.3 seconds, ticks 4 to 6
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
	public static void arcRowsReachAsHighAsTheySay(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 1, 4), above = helper.spawnWithNoFreeWill(EntityType.HUSK, 5, 4, 4),
			raised = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 2, 4);
		zombie.setNoGravity(true);
		above.setNoGravity(true);
		raised.setNoGravity(true);
		raised.moveTo(helper.absoluteVec(new Vec3(3.5, 2.5, 4.5)));
		call(scripts, "play", zombie, "ucmgametest:rows.tall", 1.0);
		helper.runAfterDelay(12, () -> {
			helper.assertValueEqual(10, count(above, "row_hits"), "hits on the one above the head");
			helper.assertValueEqual(11, count(raised, "row_hits"), "hits on the raised one");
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
		zombie.setYRot(-90);
		zombie.setYHeadRot(-90);
		zombie.setYBodyRot(-90);
		Vec3 start = zombie.position();
		call(scripts, "play", zombie, "ucmgametest:rows.lunge", 1.0);
		// the row runs from 0.2 to 0.5 seconds, ticks 4 to 10
		helper.runAfterDelay(3, () -> helper.assertTrue(zombie.position().distanceTo(start) < 0.01,
			"moved before the row, to " + zombie.position().subtract(start)));
		helper.runAfterDelay(16, () -> {
			Vec3 moved = zombie.position().subtract(start);
			helper.assertTrue(moved.distanceTo(new Vec3(2, 0, 0)) < 0.3, "moved " + moved + " instead of 2 blocks east");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void aimedMovementStopsAtTheTarget(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 2, 0, 4);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 4, 0, 4);
		// facing away from it
		zombie.setYRot(0);
		zombie.setYHeadRot(0);
		zombie.setYBodyRot(0);
		Vec3 start = zombie.position();
		pig.setPos(start.add(2.25, 0, 0));
		zombie.setTarget(pig);
		call(scripts, "play", zombie, "ucmgametest:rows.aim", 1.0);
		helper.runAfterDelay(16, () -> {
			double gap = pig.getBoundingBox().minX - zombie.getBoundingBox().maxX;
			helper.assertTrue(Math.abs(gap - 0.5) < 0.05 && Math.abs(zombie.getZ() - start.z) < 0.05,
				"gap " + gap + " after moving " + zombie.position().subtract(start));
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void flatMovementRowsFallInTheAir(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie falls = helper.spawnWithNoFreeWill(EntityType.HUSK, 2, 0, 1), holds = helper.spawnWithNoFreeWill(EntityType.HUSK, 2, 12, 5);
		for (Zombie husk : List.of(falls, holds)) {
			husk.setYRot(-90);
			husk.setYHeadRot(-90);
			husk.setYBodyRot(-90);
		}
		Vec3 start = falls.position();
		call(scripts, "play", falls, "ucmgametest:rows.sink", 1.0);
		call(scripts, "play", holds, "ucmgametest:rows.hang", 1.0);
		double[] held = new double[1];
		helper.runAfterDelay(6, () -> held[0] = holds.getY());
		helper.runAfterDelay(9, () -> helper.assertTrue(Math.abs(held[0] - holds.getY()) < 0.1,
			"didn't hold its height, fell " + (held[0] - holds.getY())));
		// falls is pushed up first, its flat row is ticks 10 to 16 and it is still airborne after
		Vec3 end = Move.Movement.turned(walk(1, Scripts.current().animationMovements().get(id("rows.sink"))).spots().get(17), -90);
		helper.runAfterDelay(17, () -> {
			helper.assertTrue(Math.abs(holds.getX() - start.x - 2) < 0.3, "moved " + (holds.getX() - start.x) + " instead of 2 blocks east");
			Vec3 moved = falls.position().subtract(start);
			helper.assertTrue(moved.y > 0.5 && moved.distanceTo(end) < 0.1, "moved " + moved + ", the preview " + end);
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void movementRowsEndWhereThePreviewDoes(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 2, 0, 4);
		zombie.setYRot(-90);
		zombie.setYHeadRot(-90);
		zombie.setYBodyRot(-90);
		Vec3 start = zombie.position();
		call(scripts, "play", zombie, "ucmgametest:rows.hop", 1.0);
		Walk walk = walk(1.5F, Scripts.current().animationMovements().get(id("rows.hop")));
		Vec3 end = Move.Movement.turned(walk.spots().getLast(), -90);
		helper.runAfterDelay(32, () -> {
			Vec3 moved = zombie.position().subtract(start);
			helper.assertTrue(moved.x > 2 && moved.distanceTo(end) < 0.1, "moved " + moved + ", the preview " + end);
			helper.succeed();
		});
	}

	// hits from 0.1 to 0.2 seconds, moves 5 blocks east from 0.3 to 0.8 and carries that long
	@GameTest(template = "empty")
	public static void carryRowsTakeAlong(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie carrier = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 0, 1), stopped = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 0, 7);
		Pig touched = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 0, 1), dropped = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 0, 7),
			far = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 0, 4);
		Vec3 start = touched.position(), droppedStart = dropped.position(), farStart = far.position();
		for (Zombie husk : List.of(carrier, stopped)) {
			husk.setYRot(-90);
			husk.setYHeadRot(-90);
			husk.setYBodyRot(-90);
			call(scripts, "play", husk, "ucmgametest:carry.dash", 1.0);
		}
		Vec3[] let = new Vec3[1];
		helper.runAfterDelay(12, () -> {
			helper.assertTrue(dropped.position().distanceTo(droppedStart) > 1,
				"not carried before the stop, at " + dropped.position().subtract(droppedStart));
			Animator.stop(stopped, id("carry.dash"), 0);
			let[0] = dropped.position();
			// a still carried mob would follow this teleport
			stopped.moveTo(stopped.position().subtract(3, 0, 0));
		});
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(Math.abs(touched.distanceTo(carrier) - 1.35) < 0.2, touched.distanceTo(carrier) + " blocks away after the row");
			helper.assertTrue(touched.position().distanceTo(start) > 4, "only carried by " + touched.position().subtract(start));
			helper.assertTrue(far.position().distanceTo(farStart) < 0.01, "took one along it never touched");
			helper.assertTrue(dropped.position().distanceTo(let[0]) < 0.01, "moved after the stop by " + dropped.position().subtract(let[0]));
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void aPlayerTakesAlong(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		ChannelAttributes.getOrCreateCommonChannels(player.connection.getConnection(), ConnectionProtocol.PLAY).add(MoveCarryPayload.TYPE.id());
		player.moveTo(helper.absoluteVec(new Vec3(1.5, 0, 1.5)), -90, 0);
		player.setYHeadRot(-90);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 0, 1), other = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 0, 2);
		Vec3 start = pig.position(), otherStart = other.position();
		play(helper, player, "carry.dash", "");
		int number = Animator.active(player).getFirst().number();
		helper.runAfterDelay(4, () -> {
			Animator.hit(player, id("carry.dash"), number, 0, List.of(pig.getId()), Strike.NONE);
			helper.assertValueEqual(1, count(pig, "row_hits"), "hits after the report");
		});
		for (int i = 8; i < 12; i++) helper.runAfterDelay(i, () -> player.moveTo(player.position().add(1, 0, 0)));
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(pig.position().distanceTo(start) > 3, "only carried by " + pig.position().subtract(start));
			helper.assertTrue(Math.abs(pig.distanceTo(player) - 1.35) < 0.2, pig.distanceTo(player) + " blocks away after the row");
			helper.assertTrue(other.position().distanceTo(otherStart) < 0.01, "took one along nobody reported");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void playersReportTheirRows(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(helper.absoluteVec(new Vec3(3.5, 0, 0.5)), 0, 0);
		player.setYHeadRot(0);
		Pig near = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 0, 1), other = helper.spawnWithNoFreeWill(EntityType.PIG, 4, 0, 1),
			far = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 0, 6);
		ResourceLocation rows = id("rows.player");
		play(helper, player, "rows.player", "");
		int number = Animator.active(player).getFirst().number();
		// the arc is active from 0.2 to 0.3 seconds, ticks 4 to 6
		Animator.hit(player, rows, number, 1, List.of(near.getId()), Strike.NONE);
		helper.assertValueEqual(0, count(near, "row_hits"), "hits before the row");
		helper.runAfterDelay(6, () -> {
			helper.assertValueEqual("0 0 0", pigHits(near, other, far), "hits without a report");
			Animator.hit(player, rows, number, 1, List.of(-1, player.getId(), far.getId(), near.getId(), near.getId()), Strike.NONE);
			helper.assertValueEqual("1 0 0", pigHits(near, other, far), "hits after a report for the near and the far one");
			Animator.hit(player, rows, number, 1, List.of(near.getId()), Strike.NONE);
			Animator.hit(player, rows, number, 0, List.of(other.getId()), Strike.NONE);
			Animator.hit(player, rows, number, -1, List.of(other.getId()), Strike.NONE);
			Animator.hit(player, rows, number, 3, List.of(other.getId()), Strike.NONE);
			Animator.hit(player, id("rows.once"), number, 0, List.of(other.getId()), Strike.NONE);
			Animator.hit(player, id("nope"), number, 0, List.of(other.getId()), Strike.NONE);
			helper.assertValueEqual("1 0 0", pigHits(near, other, far), "hits after the same again, the wrong rows and animations that aren't playing");
			Animator.hit(player, rows, number, 2, List.of(near.getId(), far.getId()), Strike.NONE);
			helper.assertValueEqual("1 0 1", pigHits(near, other, far), "hits after a report for the blade");
		});
		helper.runAfterDelay(12, () -> {
			Animator.hit(player, rows, number, 1, List.of(other.getId()), Strike.NONE);
			helper.assertValueEqual("1 0 1", pigHits(near, other, far), "hits after a late report");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void hitboxRowsCleave(GameTestHelper helper) {
		Zombie husk = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 0, 1);
		husk.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
		Pig near = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 0, 1), far = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 0, 3);
		call(load(helper), "play", husk, "ucmgametest:rows.cleave", 1.0);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(helper.absoluteVec(new Vec3(6.5, 0, 0.5)), 0, 0);
		player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
		Pig first = helper.spawnWithNoFreeWill(EntityType.PIG, 6, 0, 1), second = helper.spawnWithNoFreeWill(EntityType.PIG, 7, 0, 1);
		play(helper, player, "rows.cleave", "");
		int number = Animator.active(player).getFirst().number();
		helper.runAfterDelay(6, () -> {
			Animator.hit(player, id("rows.cleave"), number, 0, List.of(first.getId()), Strike.NONE);
			Animator.hit(player, id("rows.cleave"), number, 0, List.of(second.getId()), Strike.NONE);
			helper.assertValueEqual("6.0 8.0", near.getHealth() + " " + far.getHealth(), "health after the husk's row");
			helper.assertValueEqual("6.0 8.0", first.getHealth() + " " + second.getHealth(), "health after the player's row");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void lateReports(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		Player mover = helper.makeMockPlayer(GameType.SURVIVAL);
		for (Player each : List.of(player, mover)) each.moveTo(helper.absoluteVec(new Vec3(3.5, 0, 0.5)), 0, 0);
		Pig near = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 0, 1);
		ResourceLocation late = id("rows.late"), stopped = id("rows.stopped");
		int first = playLate(helper, player);
		int[] number = new int[1];
		helper.runAfterDelay(7, () -> {
			helper.assertTrue(Animator.active(player).isEmpty(), "still playing after its end");
			Animator.hit(player, late, first, 0, List.of(near.getId()), Strike.NONE);
			helper.assertValueEqual(1, count(near, "row_hits"), "hits after a report for the one that ended");
			Animator.hit(player, late, first, 0, List.of(near.getId()), Strike.NONE);
			helper.assertValueEqual(1, count(near, "row_hits"), "hits after the same report again");
			number[0] = playLate(helper, player);
		});
		helper.runAfterDelay(12, () -> {
			Animator.hit(player, late, first, 0, List.of(near.getId()), Strike.NONE);
			helper.assertValueEqual(1, count(near, "row_hits"), "hits after a report for the play before");
			Animator.hit(player, late, number[0], 0, List.of(near.getId()), Strike.NONE);
			helper.assertValueEqual(2, count(near, "row_hits"), "hits after a report for the new play");
			number[0] = playLate(helper, player);
		});
		helper.runAfterDelay(17, () -> {
			Animator.stop(player, late, 0);
			Animator.hit(player, late, number[0], 0, List.of(near.getId()), Strike.NONE);
			helper.assertValueEqual(2, count(near, "row_hits"), "hits after a report for a stopped one");
			number[0] = playLate(helper, player);
		});
		helper.runAfterDelay(24, () -> {
			Animator.stop(player, late, 0);
			Animator.hit(player, late, number[0], 0, List.of(near.getId()), Strike.NONE);
			helper.assertValueEqual(2, count(near, "row_hits"), "hits after a report for one that ended and got stopped");
			helper.assertTrue(PlayerAttacks.play(mover, Scripts.current().attacks().attack(id("late")), false), "the attack didn't start");
			number[0] = Animator.active(mover).getFirst().number();
		});
		helper.runAfterDelay(29, () -> {
			for (int i = 0; i < 5; i++) PlayerAttacks.tick(mover);
			PlayerAttacks.stopRow(mover, stopped, number[0], 0);
			helper.assertFalse(PlayerAttacks.playing(mover, null), "the attack is still going");
		});
		helper.runAfterDelay(31, () -> {
			Animator.hit(mover, stopped, number[0], 1, List.of(near.getId()), Strike.NONE);
			helper.assertValueEqual(2, count(near, "row_hits"), "hits after a report for a row the attack never got to");
			Animator.hit(mover, stopped, number[0], 0, List.of(near.getId()), Strike.NONE);
			helper.assertValueEqual(3, count(near, "row_hits"), "hits after a report for the finished attack");
			helper.assertTrue(PlayerAttacks.play(mover, Scripts.current().attacks().attack(id("late")), false), "the attack didn't start again");
			number[0] = Animator.active(mover).getFirst().number();
		});
		helper.runAfterDelay(36, () -> {
			for (int i = 0; i < 5; i++) PlayerAttacks.tick(mover);
			PlayerAttacks.stop(mover);
			Animator.hit(mover, stopped, number[0], 0, List.of(near.getId()), Strike.NONE);
			helper.assertValueEqual(3, count(near, "row_hits"), "hits after a report for a finished attack and a stop");
			PlayerAttacks.forget(mover);
			Animator.forget(mover);
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	private static int playLate(GameTestHelper helper, ServerPlayer player) {
		play(helper, player, "rows.late", """
			, "fade_out": 0""");
		return Animator.active(player).getFirst().number();
	}

	private static String pigHits(Pig near, Pig other, Pig far) {
		return count(near, "row_hits") + " " + count(other, "row_hits") + " " + count(far, "row_hits");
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
	public static void ticksRows(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1), stopped = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 1, 1),
			looping = helper.spawnWithNoFreeWill(EntityType.HUSK, 5, 1, 1);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		call(scripts, "play", zombie, "ucmgametest:ticks.once", 1.0);
		call(scripts, "play", stopped, "ucmgametest:ticks.once", 1.0);
		call(scripts, "play", player, "ucmgametest:ticks.once", 1.0);
		call(scripts, "play", looping, "ucmgametest:ticks.loop", 7.0);
		helper.runAfterDelay(1, () -> helper.assertValueEqual("1 0 0", counts(zombie), "the rows after the first tick"));
		helper.runAfterDelay(4, () -> {
			helper.assertValueEqual("1 2 0", counts(stopped), "the rows before the stop");
			call(scripts, "stop", stopped, "ucmgametest:ticks.once");
		});
		helper.runAfterDelay(10, () -> helper.assertValueEqual(10, count(looping, "event_middle"), "a looping row after 10 ticks"));
		helper.runAfterDelay(25, () -> {
			// the last row fits between two ticks and adds 3
			helper.assertValueEqual("1 6 3", counts(zombie), "the rows after the animation");
			helper.assertValueEqual("1 2 0", counts(stopped), "the rows after the stop");
			helper.assertValueEqual("1 6 3", counts(player), "a player's rows");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	// 2 seconds with events at 1, 1.5 and 1.8, the skips row runs 0.2 to 1.5 like the hitbox end
	@GameTest(template = "empty")
	public static void skipsOnTheGround(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie grounded = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 0, 1), flying = helper.spawnWithNoFreeWill(EntityType.HUSK, 6, 4, 6);
		flying.setNoGravity(true);
		Pig near = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 0, 1);
		List<Long> jumped = watch(helper, grounded, "event_middle"), late = watch(helper, grounded, "event_end");
		helper.runAfterDelay(1, () -> {
			call(scripts, "play", grounded, "ucmgametest:skips.once", 1.0);
			call(scripts, "play", flying, "ucmgametest:skips.once", 1.0);
		});
		helper.runAfterDelay(13, () -> helper.assertValueEqual("[skips.once]", ids(grounded), "playing before the end"));
		helper.runAfterDelay(18, () -> helper.assertValueEqual("[]", ids(grounded), "playing 26 ticks before its length"));
		helper.runAfterDelay(44, () -> {
			helper.assertValueEqual("0 1 1", counts(grounded), "events on the ground");
			assertTicks(helper, List.of(5), jumped, "the event the row goes to");
			assertTicks(helper, List.of(11), late, "the event after it");
			helper.assertValueEqual(0, count(near, "row_hits"), "hits of a skipped hitbox row");
			helper.assertValueEqual("1 1 1", counts(flying), "events in the air");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void playersAskForASkip(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		Vec3 ground = helper.absoluteVec(new Vec3(3.5, 0, 3.5));
		player.moveTo(ground);
		ResourceLocation skip = id("skips.once");
		play(helper, player, "skips.once", "");
		Playing playing = Animator.active(player).getFirst();
		Animator.skipRow(player, skip, playing.number(), 0);
		helper.runAfterDelay(8, () -> {
			Animator.skipRow(player, skip, playing.number(), 1);
			Animator.skipRow(player, skip, playing.number() + 1, 0);
			player.moveTo(ground.add(0, 4, 0));
			Animator.skipRow(player, skip, playing.number(), 0);
			player.moveTo(ground);
			helper.assertValueEqual(playing.start(), Animator.active(player).getFirst().start(),
				"start after a request before the row, a wrong row, a wrong play and one in the air");
			Animator.skipRow(player, skip, playing.number(), 0);
			helper.assertTrue(Animator.active(player).getFirst().start() < playing.start(), "the right request did nothing");
		});
		helper.runAfterDelay(10, () -> {
			helper.assertValueEqual("0 1 0", counts(player), "events after the skip");
			Animator.skipRow(player, skip, playing.number(), 0);
		});
		helper.runAfterDelay(25, () -> {
			helper.assertValueEqual("0 1 1", counts(player), "events at the end");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	// the skips go from 0.1 to 1.5 seconds, event_start is at 1 and event_middle at 1.5
	@GameTest(template = "empty")
	public static void mobsSkipOnATrigger(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie hits = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 0, 1), misses = helper.spawnWithNoFreeWill(EntityType.HUSK, 7, 0, 1);
		Zombie walled = helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 0, 3), released = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 0, 7);
		Zombie sprints = helper.spawnWithNoFreeWill(EntityType.HUSK, 7, 0, 7);
		helper.spawnWithNoFreeWill(EntityType.PIG, 2, 0, 1);
		for (int y = 0; y < 3; y++) helper.setBlock(4, y, 5, Blocks.STONE);
		helper.runAfterDelay(1, () -> {
			call(scripts, "play", hits, "ucmgametest:skips.hit", 1.0);
			call(scripts, "play", misses, "ucmgametest:skips.hit", 1.0);
			call(scripts, "play", walled, "ucmgametest:skips.wall", 1.0);
			call(scripts, "play", released, "ucmgametest:skips.release", 1.0);
			call(scripts, "play", sprints, "ucmgametest:skips.condition", 1.0);
		});
		helper.runAfterDelay(5, () -> helper.assertValueEqual("0 0 0", counts(hits), "events before the hitbox"));
		helper.runAfterDelay(8, () -> {
			helper.assertValueEqual("0 0 0", counts(sprints), "events before the condition");
			sprints.setSprinting(true);
		});
		helper.runAfterDelay(11, () -> {
			helper.assertValueEqual("0 1 0", counts(hits), "events after the hit");
			helper.assertValueEqual("0 1 0", counts(sprints), "events after the condition");
		});
		helper.runAfterDelay(19, () -> helper.assertValueEqual("0 1 0", counts(walled), "events after the wall"));
		helper.runAfterDelay(44, () -> {
			helper.assertValueEqual("1 1 0", counts(misses), "events without a target");
			helper.assertValueEqual("1 1 0", counts(released), "events of a mob that can't let go");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void playersSkipOnATrigger(GameTestHelper helper) {
		ServerPlayer hits = helper.makeMockServerPlayerInLevel(), walled = helper.makeMockServerPlayerInLevel(),
			released = helper.makeMockServerPlayerInLevel(), sprints = helper.makeMockServerPlayerInLevel();
		Vec3 open = helper.absoluteVec(new Vec3(6.5, 0, 6.5));
		hits.moveTo(helper.absoluteVec(new Vec3(1.5, 0, 1.5)));
		walled.moveTo(open);
		released.moveTo(open.add(0, 4, 0));
		sprints.moveTo(open);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 0, 1);
		for (int y = 0; y < 3; y++) helper.setBlock(1, y, 6, Blocks.STONE);
		helper.setBlock(4, 0, 6, Blocks.STONE_SLAB);
		play(helper, hits, "skips.hit", "");
		play(helper, walled, "skips.wall", "");
		play(helper, released, "skips.release", "");
		play(helper, sprints, "skips.condition", "");
		helper.runAfterDelay(8, () -> {
			helper.assertFalse(asks(hits, "skips.hit"), "skipped without a hit");
			helper.assertTrue(Animator.active(hits).getFirst().late(), "the refused client has to go back first");
			Animator.hit(hits, id("skips.hit"), Animator.active(hits).getFirst().number(), 0, List.of(pig.getId()), Strike.NONE);
			helper.assertTrue(asks(hits, "skips.hit"), "the hit didn't count");
			helper.assertFalse(asks(walled, "skips.wall"), "skipped without a wall");
			walled.moveTo(helper.absoluteVec(new Vec3(2.4, 0, 6.5)));
			helper.assertTrue(asks(walled, "skips.wall"), "the wall didn't count");
			walled.moveTo(helper.absoluteVec(new Vec3(5.4, 0, 6.5)));
			walled.setOnGround(true);
			helper.assertFalse(PlayerAttacks.walled(walled), "a slab stopped someone who walks");
			walled.moveTo(helper.absoluteVec(new Vec3(5.4, 0.3, 6.5)));
			walled.setOnGround(false);
			helper.assertTrue(PlayerAttacks.walled(walled), "a slab didn't stop someone in the air");
			helper.assertTrue(asks(released, "skips.release"), "couldn't let go");
			helper.assertFalse(asks(sprints, "skips.condition"), "asked for a condition");
			sprints.setSprinting(true);
		});
		helper.runAfterDelay(11, () -> {
			for (ServerPlayer player : List.of(hits, walled, released, sprints)) {
				helper.assertValueEqual("0 1 0", counts(player), "events after the skip");
				helper.getLevel().getServer().getPlayerList().remove(player);
			}
			helper.succeed();
		});
	}

	// a laggy client can send both in one tick
	@GameTest(template = "empty")
	public static void twoSkipsInOneTick(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(helper.absoluteVec(new Vec3(1.5, 0, 1.5)));
		play(helper, player, "skips.two", "");
		helper.runAfterDelay(8, () -> {
			helper.assertTrue(asks(player, "skips.two", 0), "the first was refused");
			helper.assertTrue(asks(player, "skips.two", 1), "the second was refused");
			helper.assertFalse(asks(player, "skips.two", 1), "the second went twice");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	private static boolean asks(ServerPlayer player, String animation) {
		return asks(player, animation, 0);
	}

	private static boolean asks(ServerPlayer player, String animation, int row) {
		Playing before = Animator.active(player).getFirst();
		Animator.skipRow(player, id(animation), before.number(), row);
		return Animator.active(player).getFirst().start() < before.start();
	}

	// events at 0.25, 0.6, 1 and a skips row from 0.3 to 1, at this speed ticks land on 0.24 and 0.3
	@GameTest(template = "empty")
	public static void aSkipKeepsWhatIsBeforeIt(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 0, 1);
		helper.runAfterDelay(1, () -> call(scripts, "play", zombie, "ucmgametest:skips.before", 1.2));
		helper.runAfterDelay(12, () -> {
			helper.assertValueEqual("1 0 1", counts(zombie), "events before, in and at the end of the row");
			helper.succeed();
		});
	}

	// 1.2 seconds, one ticks row all the way, one 0.26 to 0.29, skips row 0.3 to 1
	@GameTest(template = "empty")
	public static void aSkipRunsATicksRowOnce(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 0, 1);
		helper.runAfterDelay(1, () -> call(scripts, "play", zombie, "ucmgametest:skips.ticks", 1.0));
		int[] runs = new int[1];
		List<Integer> perTick = new ArrayList<>();
		helper.onEachTick(() -> {
			int now = count(zombie, "event_middle");
			if (now > runs[0]) perTick.add(now - runs[0]);
			runs[0] = now;
		});
		helper.runAfterDelay(15, () -> {
			helper.assertValueEqual("[]", ids(zombie), "playing after the skip");
			helper.assertTrue(perTick.size() > 8 && perTick.stream().allMatch(n -> n == 1), "runs per tick: " + perTick);
			helper.assertValueEqual(1, count(zombie, "event_end"), "runs of the row right before the skip");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void anEarlySkipKeepsWhatIsBeforeIt(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(helper.absoluteVec(new Vec3(3.5, 0, 3.5)));
		play(helper, player, "skips.before", "");
		Playing playing = Animator.active(player).getFirst();
		helper.runAfterDelay(4, () -> {
			helper.assertValueEqual("0 0 0", counts(player), "events before the request");
			Animator.skipRow(player, id("skips.before"), playing.number(), 0);
			helper.assertTrue(Animator.active(player).getFirst().start() < playing.start(), "the request did nothing");
			helper.assertValueEqual("1 0 0", counts(player), "events right after the request");
		});
		helper.runAfterDelay(12, () -> {
			helper.assertValueEqual("1 0 1", counts(player), "events at the end");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	// skips 0.05 to 1.95 of 2 seconds, after a jump the next loop is already in range
	@GameTest(template = "empty")
	public static void oneSkipPerTick(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(helper.absoluteVec(new Vec3(3.5, 0, 3.5)));
		ResourceLocation loop = id("skips.loop");
		play(helper, player, "skips.loop", "");
		Playing playing = Animator.active(player).getFirst();
		long[] start = new long[1];
		helper.runAfterDelay(4, () -> {
			Animator.skipRow(player, loop, playing.number(), 0);
			start[0] = Animator.active(player).getFirst().start();
			helper.assertTrue(start[0] < playing.start(), "the first request did nothing");
			Animator.skipRow(player, loop, playing.number(), 0);
			helper.assertValueEqual(start[0], Animator.active(player).getFirst().start(), "start after a second request in the same tick");
		});
		helper.runAfterDelay(6, () -> {
			Animator.skipRow(player, loop, playing.number(), 0);
			helper.assertTrue(Animator.active(player).getFirst().start() < start[0], "the next pass can't skip");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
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
			helper.assertTrue(e.getMessage().contains("reach") && e.getMessage().contains("ucmgametest:values.hurt"),
				"error names the value and the animation: " + e.getMessage());
		}
		helper.runAfterDelay(10, () -> {
			helper.assertValueEqual(2F, near.getMaxHealth() - near.getHealth(), "damage with the default");
			helper.assertValueEqual(5F, nearOther.getMaxHealth() - nearOther.getHealth(), "damage with the block's value");
			helper.assertValueEqual("2 5", count(near, "row_hits") + " " + count(nearOther, "row_hits"), "the value in the hitboxes");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void aBlockSetsTheRange(GameTestHelper helper) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1);
		Pig near = helper.spawnWithNoFreeWill(EntityType.PIG, 4, 1, 1), far = helper.spawnWithNoFreeWill(EntityType.PIG, 7, 1, 1);
		// the default reach is only 2 blocks
		play(helper, zombie, "values.reach", """
			, "values": {"reach": 3}""");
		AnimationPlayPayload sent = AnimationPlayPayload.of(zombie, Animator.active(zombie).getFirst());
		helper.assertValueEqual("[4.0] {reach=3.0}", sent.results() + " " + sent.values(), "what clients get");
		try {
			play(helper, far, "values.reach", """
				, "values": {"reach": 100}""");
			helper.fail("played with a range of 101");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("hitboxes.range") && Animator.active(far).isEmpty(),
				"error names the field and nothing plays: " + e.getMessage());
		}
		helper.runAfterDelay(10, () -> {
			helper.assertValueEqual("1 0", count(near, "row_hits") + " " + count(far, "row_hits"), "hits within 4 blocks and beyond");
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
		ServerPlayer offHanded = helper.makeMockServerPlayerInLevel();
		offHanded.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(4);
		offHanded.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STONE_AXE));
		play(helper, offHanded, "values.second", """
			, "swing_time": true, "hand": "off\"""");
		// 4 less the axe's 3.2
		float offSpeed = Animator.active(offHanded).getFirst().speed();
		helper.assertTrue(Math.abs(offSpeed - 0.8F) < 0.001F, "playing speed with the off hand: " + offSpeed);
		helper.getLevel().getServer().getPlayerList().remove(offHanded);
		helper.runAfterDelay(4, () -> helper.assertValueEqual(0, count(player, "event_middle"), "the event after 4 ticks"));
		helper.runAfterDelay(6, () -> {
			helper.assertValueEqual(1, count(player, "event_middle"), "the event after 6 ticks");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void clientsGetTheCameraList(GameTestHelper helper) {
		String camera = "[{\"time\": 0.5, \"roll\": 10, \"easing\": \"easeInQuad\"}]";
		JsonElement sent = AnimationRows.forClients(JsonParser.parseString("""
			{"animations": {"animation.slam": {"animation_length": 1}},
				"ucm": {"animation.slam": {"camera": %s, "events": {"0.5": []}, "ticks": {"from": 0.1, "to": 0.4, "actions": []}}}}""".formatted(camera)));
		JsonElement entry = sent.getAsJsonObject().getAsJsonObject("ucm").get("animation.slam");
		helper.assertTrue(entry.equals(JsonParser.parseString("{\"camera\": " + camera + "}")), "a client got " + entry);
		helper.succeed();
	}

	private static Walk walk(float length, List<AnimationMovement> rows) {
		return Walk.of(length, rows, List.of(), Map.of(), Vec3.ZERO, Walk.STANDING, 0.05F);
	}
}
