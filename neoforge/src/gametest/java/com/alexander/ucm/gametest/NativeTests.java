package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.NativeMoves;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.neoforge.NativeStatePayload;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.commands.CommandSource;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.warden.Warden;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class NativeTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Scripts load(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("functions/play"), JsonParser.parseString("""
				{"params": {"e": "living", "move": "string"}, "body": [{"type": "play_native", "of": "$e", "move": "$move"}]}"""),
			id("functions/playing"), JsonParser.parseString("""
				{"params": {"e": "living"}, "returns": "boolean", "result": {"type": "native_playing", "of": "$e"}}""")),
			Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		return scripts;
	}

	private static Object call(Scripts scripts, String function, Object... args) {
		return scripts.function(id(function)).invoke(new Ctx(0, 100_000), args);
	}

	@GameTest(template = "empty")
	public static void wardenStates(GameTestHelper helper) {
		Scripts scripts = load(helper);
		Warden warden = helper.spawnWithNoFreeWill(EntityType.WARDEN, 1, 1, 1);
		String names = NativeMoves.list(warden).stream().map(NativeMoves.Move::name).toList().toString();
		helper.assertValueEqual("[attack, digging, emerge, roar, sniff, sonic_boom]", names, "warden moves");

		call(scripts, "play", warden, "roar");
		helper.assertValueEqual(false, call(scripts, "playing", warden), "server can't see state moves");
		// what the client does with the payload
		NativeStatePayload payload = new NativeStatePayload(warden.getId(), "roar", 0);
		NativeMoves.start(warden, payload.state(), payload.age());
		helper.assertTrue(warden.roarAnimationState.isStarted(), "roar started");
		helper.assertTrue(!warden.sniffAnimationState.isStarted(), "only roar started");

		try {
			call(scripts, "play", warden, "dance");
			helper.fail("played a move the warden doesn't have");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("dance") && e.getMessage().contains("minecraft:warden"), "error names move and mob: " + e.getMessage());
		}
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void nativeCommand(GameTestHelper helper) {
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
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSource(capture), "ucm native minecraft:warden");
		String all = String.join("\n", output);
		helper.assertTrue(output.get(0).endsWith("has 6 native moves"), "header: " + all);
		helper.assertTrue(output.contains("roar (state)") && output.contains("sonic_boom (state)"), "moves: " + all);
		helper.succeed();
	}

	// mcreator's geckolib entity shape, its file is assets/minecraft/animations/zombie.animation.json
	public static class McreatorMob extends Zombie {
		public String animationprocedure = "empty";

		public McreatorMob(EntityType<? extends Zombie> type, Level level) {
			super(type, level);
		}

		public void setAnimation(String animation) {
		}

		public String getSyncedAnimation() {
			return "undefined";
		}
	}

	public static class McreatorMobWithoutFile extends McreatorMob {
		public McreatorMobWithoutFile(EntityType<? extends Zombie> type, Level level) {
			super(type, level);
		}
	}

	@GameTest(template = "empty")
	public static void mcreatorMoves(GameTestHelper helper) {
		McreatorMob mob = new McreatorMob(EntityType.ZOMBIE, helper.getLevel());
		String moves = NativeMoves.list(mob).stream().map(move -> move.name() + ":" + move.kind() + ":" + move.duration()).toList().toString();
		helper.assertValueEqual("[attack:MCREATOR:15, idle:MCREATOR:40]", moves, "moves from the animation file");
		helper.assertTrue(NativeMoves.find(mob, "dance") == null, "names not in the file are unknown");
		NativeMoves.start(mob, "attack", 0);
		helper.assertValueEqual("attack", mob.animationprocedure, "what the client handler sets");
		helper.assertValueEqual(false, NativeMoves.playing(mob, NativeMoves.find(mob, "attack")), "server doesn't know");

		McreatorMob open = new McreatorMobWithoutFile(EntityType.HUSK, helper.getLevel());
		helper.assertValueEqual("[<animation>]", NativeMoves.list(open).stream().map(NativeMoves.Move::name).toList().toString(), "no file lists a template");
		helper.assertTrue(NativeMoves.find(open, "dance") != null && NativeMoves.find(open, "<animation>") == null, "no file takes any name");
		helper.succeed();
	}
}
