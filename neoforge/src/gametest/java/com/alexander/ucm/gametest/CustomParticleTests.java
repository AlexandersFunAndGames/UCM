package com.alexander.ucm.gametest;

import com.alexander.ucm.Constants;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.neoforge.CustomParticlePayload;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.CustomParticle;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class CustomParticleTests {
	private static final ResourceLocation PAYLOAD = Constants.id("custom_particle");

	private static ServerPlayer player(GameTestHelper helper, Vec3 at) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		ChannelAttributes.getOrCreateCommonChannels(player.connection.getConnection(), ConnectionProtocol.PLAY).add(PAYLOAD);
		player.moveTo(at);
		return player;
	}

	private static List<CustomParticle> sent(ServerPlayer player) {
		EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
		// the server holds packets back while it ticks
		channel.flushOutbound();
		return channel.outboundMessages().stream()
			.map(message -> message instanceof ClientboundCustomPayloadPacket packet && packet.payload() instanceof CustomParticlePayload sent ? sent.particle() : null)
			.filter(Objects::nonNull).toList();
	}

	private static final String SPARK = """
		{"texture": "minecraft:flame", "size": "0.2 * v.power", "values": {"power": 1, "bright": true}}""";

	private static Scripts load(GameTestHelper helper, String inputs) {
		Scripts scripts = MoveTests.load(helper, "particles/spark", SPARK, "functions/spawn", """
			{"params": {"level": "level", "at": "vec3"}, "body": [{"type": "custom_particle", "level": "$level", "at": "$at", %s}]}""".formatted(inputs));
		helper.assertTrue(scripts.errors().isEmpty(), "custom_particle didn't compile: " + scripts.errors());
		return scripts;
	}

	private static void spawn(GameTestHelper helper, Scripts scripts, Vec3 at) {
		scripts.function(id("spawn")).invoke(new Ctx(0, 100_000), helper.getLevel(), at);
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	@GameTest(template = "empty")
	public static void customParticleChecksItsInputs(GameTestHelper helper) {
		Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
		List<List<String>> wrong = List.of(
			List.of("unknown custom particle 'ucmgametest:nope'", "\"particle\": {\"type\": \"concat\", \"parts\": [\"no\", \"pe\"]}"),
			List.of("motion has to be from -100 to 100",
				"\"particle\": \"spark\", \"motion\": {\"type\": \"vec3\", \"x\": 0, \"y\": -101, \"z\": 0}"),
			List.of("count can't be NaN", "\"particle\": \"spark\", \"count\": {\"type\": \"divide\", \"a\": 0, \"b\": 0}"),
			List.of("has no value 'nope'", "\"particle\": \"spark\", \"values\": {\"nope\": 1}"),
			List.of("needs a number", "\"particle\": \"spark\", \"values\": {\"power\": true}"),
			List.of("can't be Infinity", "\"particle\": \"spark\", \"values\": {\"power\": 1e200}"));
		for (List<String> pair : wrong) {
			Scripts scripts = load(helper, pair.get(1));
			try {
				spawn(helper, scripts, at);
				helper.fail("no error for " + pair.get(1));
			} catch (ScriptException e) {
				helper.assertTrue(e.getMessage().contains(pair.get(0)), pair.get(1) + " gave: " + e.getMessage());
			}
		}
		Scripts elsewhere = MoveTests.load(helper, "particles/spark", SPARK, "functions/elsewhere", """
			{"params": {"level": "level", "at": "vec3", "e": "entity"},
				"body": [{"type": "custom_particle", "particle": "spark", "level": "$level", "at": "$at", "follow": "$e"}]}""");
		helper.assertTrue(elsewhere.errors().isEmpty(), "follow with a position didn't compile: " + elsewhere.errors());
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		try {
			elsewhere.function(id("elsewhere")).invoke(new Ctx(0, 100_000), helper.getLevel().getServer().getLevel(Level.NETHER), at, pig);
			helper.fail("no error for following into another level");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains(": follow "), "following into another level gave: " + e.getMessage());
		}
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void customParticlePayloadRoundTrip(GameTestHelper helper) {
		CustomParticle good = new CustomParticle(id("spark"), new Vec3(1.5, 2, 3), 7, new Vec3(1, 0, 2), new Vec3(0, 3, 0), 12, true, Map.of("power", 2F));
		FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
		CustomParticlePayload.CODEC.encode(buf, new CustomParticlePayload(good));
		helper.assertValueEqual(good, CustomParticlePayload.CODEC.decode(buf).particle(), "payload read back");
		for (CustomParticle bad : List.of(
			new CustomParticle(id("spark"), Vec3.ZERO, 201, Vec3.ZERO, Vec3.ZERO, 1, false, Map.of()),
			new CustomParticle(id("spark"), Vec3.ZERO, 1, Vec3.ZERO, new Vec3(0, Double.NaN, 0), 1, false, Map.of()),
			new CustomParticle(id("spark"), Vec3.ZERO, 1, Vec3.ZERO, Vec3.ZERO, 1, false, Map.of("power", Float.NaN)))) {
			CustomParticlePayload.CODEC.encode(buf.clear(), new CustomParticlePayload(bad));
			try {
				CustomParticlePayload.CODEC.decode(buf);
				helper.fail("read back " + bad);
			} catch (DecoderException e) {
			}
		}
		buf.release();
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void customParticleReachesNearbyPlayers(GameTestHelper helper) {
		Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5)), up = new Vec3(0, 2, 0);
		ServerPlayer near = player(helper, at.add(20, 0, 0)), far = player(helper, at.add(100, 0, 0)), gone = player(helper, at.add(600, 0, 0));
		spawn(helper, load(helper, """
			"particle": "ucmgametest:spark", "count": 500, "spread": {"type": "vec3", "x": 1, "y": 0, "z": 1},
				"motion": {"type": "vec3", "x": 0, "y": 2, "z": 0}, "values": {"power": 3, "bright": false}"""), at);
		CustomParticle most = new CustomParticle(id("spark"), at, 200, new Vec3(1, 0, 1), up, CustomParticle.NO_FOLLOW, false, Map.of("power", 3F, "bright", 0F));
		helper.assertValueEqual(List.of(most), sent(near), "what the near player got");
		helper.assertValueEqual(List.of(), sent(far), "what the far player got");
		spawn(helper, load(helper, "\"particle\": \"spark\", \"count\": 0, \"force\": true"), at);
		spawn(helper, load(helper, "\"particle\": \"spark\", \"force\": true"), at);
		CustomParticle forced = new CustomParticle(id("spark"), at, 1, Vec3.ZERO, Vec3.ZERO, CustomParticle.NO_FOLLOW, true, Map.of());
		helper.assertValueEqual(List.of(most, forced), sent(near), "what the near player got with force");
		helper.assertValueEqual(List.of(forced), sent(far), "what the far player got with force");
		helper.assertValueEqual(List.of(), sent(gone), "what arrived past 512 blocks");
		for (ServerPlayer player : List.of(near, far, gone)) helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	private static String particle(String more) {
		return "{\"texture\": \"flame\", " + more + "}";
	}

	@GameTest(template = "empty")
	public static void particleFilesLoadOrSayWhy(GameTestHelper helper) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		Stream.of(
			Map.entry("one:particles/good", particle("\"path\": [\"math.cos(v.age * 360)\", 0, 1], \"trail\": {\"particle\": \"smoke\", \"every\": 0.2}")),
			Map.entry("one:particles/smoke", particle("\"collide\": \"vanish\", \"face\": \"ground\"")),
			Map.entry("one:particles/query", particle("\"size\": \"q.health\"")),
			Map.entry("one:particles/range", particle("\"opacity\": 1.5")),
			Map.entry("one:particles/typo", particle("\"size\": \"v.sise * 2\", \"values\": {\"size\": 1}")),
			Map.entry("one:particles/broken", particle("\"spin\": \"1 +\"")),
			Map.entry("one:particles/a", particle("\"trail\": {\"particle\": \"b\"}")),
			Map.entry("one:particles/b", particle("\"on_end\": {\"particle\": \"one:a\"}")),
			Map.entry("one:particles/parent", particle("\"on_end\": {\"particle\": \"range\"}")),
			Map.entry("one:functions/spawn", """
				{"params": {"e": "entity"}, "body": [{"type": "custom_particle", "particle": "good", "at": "$e"}]}"""),
			Map.entry("one:functions/unknown", """
				{"params": {"e": "entity"}, "body": [{"type": "custom_particle", "particle": "nope", "at": "$e"},
					{"type": "custom_particle", "particle": "range", "at": "$e"}]}""")
		).forEach(entry -> files.put(ResourceLocation.parse(entry.getKey()), JsonParser.parseString(entry.getValue())));
		Scripts scripts = Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.merge(error.file().getPath(), error.path() + ": " + error.message(), (a, b) -> a + " and " + b));
		Map.of(
			"particles/query", "size: can't read q.health",
			"particles/range", "opacity: has to be from 0 to 1, not 1.5",
			"particles/broken", "spin: ",
			"particles/typo", "size: there is no v.sise",
			"particles/a", "one:particles/a -> one:particles/b -> one:particles/a",
			"particles/b", "one:particles/b -> one:particles/a -> one:particles/b",
			"particles/parent", "on_end.particle: spawns one:range, which failed to load",
			"functions/unknown", "unknown custom particle 'one:nope'"
		).forEach((file, wanted) -> helper.assertTrue(errors.getOrDefault(file, "no error").contains(wanted), file + " gave: " + errors.get(file)));
		helper.assertTrue(errors.get("functions/unknown").contains("particle: spawns one:range, which failed to load"), errors.get("functions/unknown"));
		helper.assertValueEqual(8, errors.size(), "files with errors, they are " + errors);
		helper.assertValueEqual(Set.of(ResourceLocation.parse("one:good"), ResourceLocation.parse("one:smoke")), scripts.particles().keySet(), "loaded particles");
		helper.succeed();
	}
}
