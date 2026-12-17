package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.neoforge.AnimationPlayPayload;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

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
}
