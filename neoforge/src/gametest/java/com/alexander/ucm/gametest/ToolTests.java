package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.ScriptEvent;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.node.Effects;
import com.alexander.ucm.store.Behavior;
import com.alexander.ucm.store.DataKey;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.commands.CommandSource;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class ToolTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Scripts load(GameTestHelper helper, String path, String json) {
		return Scripts.load(Map.<ResourceLocation, JsonElement>of(id(path), JsonParser.parseString(json)), Side.SERVER,
			helper.getLevel().registryAccess());
	}

	private static String particle(String particle, int count) {
		return """
			{"trigger": "entity_tick", "actions": [{"type": "particle", "particle": "%s", "level": "$level",
				"at": {"type": "vec3", "x": 1, "y": 2, "z": 1}, "spread": {"type": "vec3", "x": 0.5}, "count": %d,
					"force": true}]}""".formatted(particle, count);
	}

	private static List<String> run(GameTestHelper helper, String command) {
		List<String> output = new ArrayList<>();
		MinecraftServer server = helper.getLevel().getServer();
		CommandSource capture = new CommandSource() {
			@Override
			public void sendSystemMessage(Component message) {
				output.add(message.getString());
			}

			@Override
			public boolean acceptsSuccess() {
				return true;
			}

			@Override
			public boolean acceptsFailure() {
				return true;
			}

			@Override
			public boolean shouldInformAdmins() {
				return false;
			}
		};
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSource(capture), command);
		return output;
	}

	@GameTest(template = "empty")
	public static void particles(GameTestHelper helper) {
		Scripts good = load(helper, "events/dust", particle("minecraft:dust{color:[1,0,0],scale:2}", 20000));
		helper.assertTrue(good.errors().isEmpty(), "unexpected errors: " + good.errors());
		for (String bad : List.of("minecraft:not_a_particle", "minecraft:dust{bad}", "minecraft:flame extra")) {
			Scripts scripts = load(helper, "events/bad", particle(bad, 1));
			helper.assertValueEqual(1, scripts.errors().size(), bad + " error count " + scripts.errors());
			LoadError error = scripts.errors().get(0);
			helper.assertValueEqual(id("events/bad"), error.file(), bad + " error file");
			helper.assertValueEqual("actions[0].particle", error.path(), bad + " error path");
		}

		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		good.events(Triggers.ENTITY_TICK).fire(pig, 100_000);
		helper.assertValueEqual(0, good.events(Triggers.ENTITY_TICK).all().get(0).failures(), "particle failures");
		helper.assertValueEqual(Effects.MAX_PARTICLES, Effects.particleCount(20000), "clamped count");
		helper.assertValueEqual(0, Effects.particleCount(-5), "negative count");
		helper.assertValueEqual(0, Effects.particleCount(Double.NaN), "NaN count");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void sounds(GameTestHelper helper) {
		Scripts good = load(helper, "events/oink", """
			{"trigger": "entity_tick", "actions": [{"type": "play_sound", "sound": "minecraft:entity.pig.ambient", "at": "$this", "source": "hostile"},
				{"type": "play_sound", "sound": "mypack:custom", "level": "$level", "at": {"type": "vec3"}}]}""");
		helper.assertTrue(good.errors().isEmpty(), "unexpected errors: " + good.errors());

		Scripts sideways = load(helper, "events/sideways", """
			{"trigger": "entity_tick", "actions": [{"type": "play_sound", "sound": "minecraft:entity.pig.ambient", "at": "$this", "source": "sideways"}]}""");
		helper.assertValueEqual(1, sideways.errors().size(), "error count " + sideways.errors());
		LoadError error = sideways.errors().get(0);
		helper.assertValueEqual("actions[0].source", error.path(), "error path");
		helper.assertTrue(error.message().contains("hostile") && error.message().contains("neutral"), "valid names aren't listed: " + error.message());

		Scripts quiet = load(helper, "events/quiet", """
			{"trigger": "entity_tick", "actions": [{"type": "play_sound", "sound": "minecraft:entity.pig.ambient", "at": "$this", "volume": -1}]}""");
		helper.assertTrue(quiet.errors().isEmpty(), "unexpected errors: " + quiet.errors());
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		good.events(Triggers.ENTITY_TICK).fire(pig, 100_000);
		helper.assertValueEqual(0, good.events(Triggers.ENTITY_TICK).all().get(0).failures(), "sound failures");
		quiet.events(Triggers.ENTITY_TICK).fire(pig, 100_000);
		ScriptEvent event = quiet.events(Triggers.ENTITY_TICK).all().get(0);
		helper.assertValueEqual(1, event.failures(), "negative volume failures");
		helper.assertTrue(event.firstFailure().contains("volume"), "first failure: " + event.firstFailure());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void errorsCommand(GameTestHelper helper) {
		Scripts before = Scripts.current();
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("events/typo"), JsonParser.parseString("""
				{"trigger": "entity_tick", "actions": [{"type": "set", "property": "helth", "of": "$this", "value": 1}]}"""),
			id("events/throws"), JsonParser.parseString("""
				{"trigger": "entity_tick", "entities": "minecraft:pig",
					"actions": [{"type": "play_sound", "sound": "minecraft:entity.pig.ambient", "at": "$this", "pitch": -1}]}"""),
			id("queries/strength"), JsonParser.parseString("""
				{"value": {"type": "attribute", "of": "$this", "attribute": "generic.attack_damage"}}"""),
			id("animations/reads_strength"), JsonParser.parseString("""
				{"animations": {"nod": {"bones": {"head": {"rotation": ["q.strength", 0, 0]}}}}}""")
		), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertValueEqual(1, scripts.errors().size(), "error count " + scripts.errors());
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		scripts.install();
		List<String> output;
		try {
			Triggers.ENTITY_TICK.fire(pig, 100_000);
			// a pig has no attack damage
			Animator.play(pig, scripts.animation(id("nod")), 1, 0, 0, Double.POSITIVE_INFINITY, null, false, Map.of());
			output = run(helper, "ucm errors");
		} finally {
			before.install();
		}
		String all = String.join("\n", output);
		helper.assertTrue(output.get(0).contains("1 load error, 2 failing events"), "header: " + all);
		helper.assertTrue(all.contains(scripts.errors().get(0).toString()), "load error missing: " + all);
		helper.assertTrue(all.contains("[failed 1x] ucmgametest:events/throws"), "failing event missing: " + all);
		helper.assertTrue(all.contains("[failed 1x] ucmgametest:queries/strength"), "failing query missing: " + all);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void dataCommand(GameTestHelper helper) {
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		PlatformHelper.getInstance().dataStore(pig).set(DataKey.active(id("mana")), 7.0, -1);
		Behavior.PUSHABLE.set(pig, false);
		List<String> output = run(helper, "ucm data " + pig.getStringUUID());
		String all = String.join("\n", output);
		helper.assertTrue(output.get(0).contains("1 stored data entry and 1 override"), "header: " + all);
		helper.assertTrue(all.contains("ucmgametest:mana = 7"), "stored data missing: " + all);
		helper.assertTrue(all.contains("pushable overridden to false"), "override missing: " + all);
		helper.succeed();
	}
}
