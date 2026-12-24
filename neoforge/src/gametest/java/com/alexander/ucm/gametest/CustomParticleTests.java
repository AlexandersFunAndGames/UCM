package com.alexander.ucm.gametest;

import com.alexander.ucm.Constants;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.neoforge.CustomParticlePayload;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.CustomParticle;
import com.alexander.ucm.script.ScriptException;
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

import java.util.List;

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

	private static long sent(ServerPlayer player) {
		EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
		// the server holds packets back while it ticks
		channel.flushOutbound();
		return channel.outboundMessages().stream().filter(message -> message instanceof ClientboundCustomPayloadPacket packet && packet.payload().type().id().equals(PAYLOAD)).count();
	}

	private static Scripts load(GameTestHelper helper, String inputs) {
		Scripts scripts = MoveTests.load(helper, "functions/spawn", """
			{"params": {"level": "level", "at": "vec3"}, "body": [{"type": "custom_particle", "level": "$level", "at": "$at", %s}]}""".formatted(inputs));
		helper.assertTrue(scripts.errors().isEmpty(), "custom_particle didn't compile: " + scripts.errors());
		return scripts;
	}

	private static void spawn(GameTestHelper helper, Scripts scripts, Vec3 at) {
		scripts.function(ResourceLocation.fromNamespaceAndPath("ucmgametest", "spawn")).invoke(new Ctx(0, 100_000), helper.getLevel(), at);
	}

	private static CustomParticle particle(int count, float size, Vec3 motion) {
		return new CustomParticle(ResourceLocation.withDefaultNamespace("flame"), Vec3.ZERO, count, Vec3.ZERO, motion, 0, 0, 0, false,
			1, 0, size, size, Vec3.ZERO, Vec3.ZERO, 1, 1, 0, 0.1F, false, CustomParticle.NO_FOLLOW, false);
	}

	@GameTest(template = "empty")
	public static void customParticleChecksItsInputs(GameTestHelper helper) {
		Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
		List<List<String>> wrong = List.of(
			List.of("texture", "\"texture\": \"Not A Name\""),
			List.of("texture", "\"texture\": \"\""),
			List.of("count", "\"texture\": \"flame\", \"count\": 0"),
			List.of("count", "\"texture\": \"flame\", \"count\": 201"),
			List.of("lifetime", "\"texture\": \"flame\", \"lifetime\": -1"),
			List.of("lifetime", "\"texture\": \"flame\", \"lifetime\": 61"),
			List.of("drag", "\"texture\": \"flame\", \"drag\": 1.5"),
			List.of("size_end", "\"texture\": \"flame\", \"size_end\": 11"),
			List.of("opacity", "\"texture\": \"flame\", \"opacity\": -0.5"),
			List.of("opacity_end", "\"texture\": \"flame\", \"opacity_end\": 2"),
			List.of("frame_time", "\"texture\": \"flame\", \"frame_time\": 0"),
			List.of("motion", "\"texture\": \"flame\", \"motion\": {\"type\": \"vec3\", \"x\": 0, \"y\": -101, \"z\": 0}"),
			List.of("speed_spread", "\"texture\": \"flame\", \"speed_spread\": 101"),
			List.of("gravity", "\"texture\": \"flame\", \"gravity\": 101"),
			List.of("gravity", "\"texture\": \"flame\", \"gravity\": -101"));
		for (List<String> pair : wrong) {
			Scripts scripts = load(helper, pair.get(1));
			try {
				spawn(helper, scripts, at);
				helper.fail("no error for " + pair.get(1));
			} catch (ScriptException e) {
				helper.assertTrue(e.getMessage().contains(": " + pair.get(0) + " "), pair.get(1) + " gave: " + e.getMessage());
			}
		}
		spawn(helper, load(helper, """
			"texture": "minecraft:flame", "count": 200, "spread": {"type": "vec3", "x": 1, "y": 0, "z": 1}, "motion": {"type": "vec3", "x": 0, "y": 2, "z": 0},
			"speed_spread": 1, "gravity": -3, "drag": 1, "collide": true, "lifetime": 60, "lifetime_spread": 2, "size": 0, "size_end": 10,
			"color": {"type": "vec3", "x": 1, "y": 0, "z": 0}, "color_end": {"type": "vec3", "x": 0, "y": 0, "z": 1}, "opacity": 0, "opacity_end": 1,
			"spin": -90, "frame_time": 0.05, "glow": true, "force": true"""), at);
		spawn(helper, load(helper, """
			"texture": "flame", "motion": {"type": "vec3", "x": 100, "y": -100, "z": 100}, "speed_spread": 100, "gravity": -100"""), at);
		Scripts onEntity = MoveTests.load(helper, "functions/follow", """
			{"params": {"e": "entity"}, "body": [{"type": "custom_particle", "texture": "flame", "at": "$e", "follow": "$e"}]}""");
		helper.assertTrue(onEntity.errors().isEmpty(), "at an entity didn't compile: " + onEntity.errors());
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		onEntity.function(ResourceLocation.fromNamespaceAndPath("ucmgametest", "follow")).invoke(new Ctx(0, 100_000), pig);
		Scripts elsewhere = MoveTests.load(helper, "functions/elsewhere", """
			{"params": {"level": "level", "at": "vec3", "e": "entity"}, "body": [{"type": "custom_particle", "texture": "flame", "level": "$level", "at": "$at", "follow": "$e"}]}""");
		helper.assertTrue(elsewhere.errors().isEmpty(), "follow with a position didn't compile: " + elsewhere.errors());
		try {
			elsewhere.function(ResourceLocation.fromNamespaceAndPath("ucmgametest", "elsewhere")).invoke(new Ctx(0, 100_000),
				helper.getLevel().getServer().getLevel(Level.NETHER), at, pig);
			helper.fail("no error for following into another world");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains(": follow "), "following into another world gave: " + e.getMessage());
		}
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void customParticlePayloadRoundTrip(GameTestHelper helper) {
		CustomParticlePayload payload = new CustomParticlePayload(new CustomParticle(ResourceLocation.withDefaultNamespace("flame"), new Vec3(1.5, 2, 3), 7,
			new Vec3(1, 0, 2), new Vec3(0, 3, 0), 1, -2, 0.5F, true, 2, 0.5F, 0.2F, 0.4F, new Vec3(1, 0, 0), new Vec3(0, 0, 1), 1, 0, 90, 0.1F, true, 12, true));
		FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
		CustomParticlePayload.CODEC.encode(buf, payload);
		helper.assertValueEqual(payload, CustomParticlePayload.CODEC.decode(buf), "payload read back");
		for (CustomParticle bad : List.of(particle(201, 0.2F, Vec3.ZERO), particle(1, Float.NaN, Vec3.ZERO), particle(1, 0.2F, new Vec3(0, -101, 0)))) {
			CustomParticlePayload.CODEC.encode(buf.clear(), new CustomParticlePayload(bad));
			try {
				CustomParticlePayload.CODEC.decode(buf);
				helper.fail("read back " + bad);
			} catch (DecoderException e) {
				// refused, as it should
			}
		}
		buf.release();
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void customParticleReachesNearbyPlayers(GameTestHelper helper) {
		Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
		ServerPlayer near = player(helper, at.add(20, 0, 0)), far = player(helper, at.add(100, 0, 0)), gone = player(helper, at.add(600, 0, 0));
		spawn(helper, load(helper, "\"texture\": \"flame\", \"count\": 5"), at);
		helper.assertValueEqual(1L, sent(near), "payloads to the near player");
		helper.assertValueEqual(0L, sent(far), "payloads to the far player");
		spawn(helper, load(helper, "\"texture\": \"flame\", \"force\": true"), at);
		helper.assertValueEqual(2L, sent(near), "payloads to the near player with force");
		helper.assertValueEqual(1L, sent(far), "payloads to the far player with force");
		helper.assertValueEqual(0L, sent(gone), "payloads past 512 blocks");
		for (ServerPlayer player : List.of(near, far, gone)) helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}
}
