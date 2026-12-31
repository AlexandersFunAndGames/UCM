package com.alexander.ucm.gametest;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationContact;
import com.alexander.ucm.anim.AnimationRows;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.molang.FormulaNumber;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.HeldEffects;
import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.effect.PlayedEffect;
import com.alexander.ucm.move.Strike;
import com.alexander.ucm.neoforge.EffectPayload;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class EffectTests {
	private static final String HIT = """
		{"values": {"damage": 1}, "layers": [
			{"type": "sound", "sound": ["minecraft:entity.pig.ambient", {"sound": "mypack:clang", "weight": 3}], "volume": "0.6 + v.damage / 20"},
			{"type": "particle", "particle": "spark", "time": 0.2, "count": "4 + v.damage", "offset": [0, 1, 0], "values": {"heat": "v.damage / 10"}}]}""";

	@GameTest(template = "empty")
	public static void effectFilesLoadOrSayWhy(GameTestHelper helper) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		Stream.of(
			Map.entry("one:particles/spark", "{\"texture\": \"flame\", \"values\": {\"heat\": 1}}"),
			Map.entry("one:effects/hit", HIT),
			Map.entry("one:effects/vanilla", "{\"layers\": [{\"type\": \"particle\", \"particle\": \"minecraft:flame\"}]}"),
			Map.entry("one:effects/type", "{\"layers\": [{\"type\": \"shake\"}]}"),
			Map.entry("one:effects/key", "{\"layers\": [{\"type\": \"sound\", \"sound\": \"a\", \"volum\": 1}]}"),
			Map.entry("one:effects/value", "{\"layers\": [{\"type\": \"sound\", \"sound\": \"a\", \"volume\": \"v.damage\"}]}"),
			Map.entry("one:effects/particle", "{\"layers\": [{\"type\": \"particle\", \"particle\": \"nope\"}]}"),
			Map.entry("one:effects/missing", "{\"layers\": [{\"type\": \"particle\"}]}"),
			Map.entry("one:effects/invalid", "{\"layers\": [{\"type\": \"particle\", \"particle\": \"Bad Name\"}]}"),
			Map.entry("one:functions/unknown", """
				{"params": {"e": "entity"}, "body": [{"type": "play_effect", "effect": "nope", "at": "$e"}]}""")
		).forEach(entry -> files.put(ResourceLocation.parse(entry.getKey()), JsonParser.parseString(entry.getValue())));
		Scripts scripts = Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.merge(error.file().getPath(), error.path() + ": " + error.message(), (a, b) -> a + " and " + b));
		Map.of(
			"effects/type", "layers[0].type: use one of sound, particle, trail, hitstop, flash, camera",
			"effects/key", "layers[0].volum: unknown key 'volum'",
			"effects/value", "layers[0].volume: there is no v.damage",
			"effects/particle", "layers[0].particle: unknown custom particle 'one:nope'",
			"effects/missing", "layers[0].particle: expected a name like",
			"effects/invalid", "layers[0].particle: expected a name like",
			"functions/unknown", "unknown effect 'one:nope'"
		).forEach((file, wanted) -> helper.assertTrue(errors.getOrDefault(file, "no error").contains(wanted), file + " gave: " + errors.get(file)));
		helper.assertValueEqual(7, errors.size(), "files with errors, they are " + errors);
		helper.assertValueEqual(Set.of(ResourceLocation.parse("one:hit"), ResourceLocation.parse("one:vanilla")), scripts.effects().keySet(), "loaded effects");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void photonLayersLoadWithoutPhoton(GameTestHelper helper) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		Stream.of(
			Map.entry("one:effects/bare", "{\"layers\": [{\"type\": \"photon\", \"fx\": \"mypack:fire_burst\"}]}"),
			Map.entry("one:effects/anchors", """
				{"layers": [{"type": "photon", "fx": "mypack:a", "anchor": {"bone": "right_arm", "offset": [0, 2, 0]}},
					{"type": "photon", "fx": "mypack:a", "anchor": {"point": "blade_tip", "offset": [0, 2, 0]}, "turn": "blade"}]}"""),
			Map.entry("one:effects/no_fx", "{\"layers\": [{\"type\": \"photon\"}]}"),
			Map.entry("one:effects/bad_fx", "{\"layers\": [{\"type\": \"photon\", \"fx\": \"Bad Name\"}]}"),
			Map.entry("one:effects/key", "{\"layers\": [{\"type\": \"photon\", \"fx\": \"a:b\", \"sise\": 1}]}"),
			Map.entry("one:effects/turn", "{\"layers\": [{\"type\": \"photon\", \"fx\": \"a:b\", \"turn\": \"up\"}]}"),
			Map.entry("one:effects/rotation", "{\"layers\": [{\"type\": \"photon\", \"fx\": \"a:b\", \"rotation\": [0, 90]}]}"),
			Map.entry("one:effects/length", "{\"layers\": [{\"type\": \"photon\", \"fx\": \"a:b\", \"length\": 601}]}"),
			Map.entry("one:effects/swing", "{\"values\": {\"dir_x\": 0, \"dir_y\": 0}, \"layers\": [{\"type\": \"photon\", \"fx\": \"a:b\", \"turn\": \"swing\"}]}")
		).forEach(entry -> files.put(ResourceLocation.parse(entry.getKey()), JsonParser.parseString(entry.getValue())));
		Scripts scripts = Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.merge(error.file().getPath(), error.path() + ": " + error.message(), (a, b) -> a + " and " + b));
		Map.of(
			"effects/no_fx", "layers[0].fx: expected the id of a Photon fx",
			"effects/bad_fx", "layers[0].fx: expected the id of a Photon fx",
			"effects/key", "layers[0].sise: unknown key 'sise'",
			"effects/turn", "layers[0].turn: use \"none\"",
			"effects/rotation", "layers[0].rotation: expected a list of three numbers",
			"effects/length", "layers[0].length: expected a number from 0 to 600",
			"effects/swing", "layers[0].turn: declare dir_x, dir_y and dir_z under values"
		).forEach((file, wanted) -> helper.assertTrue(errors.getOrDefault(file, "no error").contains(wanted), file + " gave: " + errors.get(file)));
		helper.assertValueEqual(7, errors.size(), "files with errors, they are " + errors);
		EffectFile.PhotonFx bare = (EffectFile.PhotonFx) scripts.effects().get(ResourceLocation.parse("one:bare")).layers().getFirst();
		helper.assertValueEqual(ResourceLocation.parse("mypack:fire_burst"), bare.fx(), "fx");
		helper.assertValueEqual(EffectFile.Anchor.Point.ENTITY, bare.anchor(), "default anchor");
		helper.assertValueEqual(new FormulaNumber(1, null, 0.01F, 100), bare.scale(), "default scale");
		helper.assertValueEqual(new FormulaNumber(1, null, 0, 10), bare.speed(), "default speed");
		helper.assertValueEqual("true 0.0 null", bare.follow() + " " + bare.length() + " " + bare.turn(), "default follow, length and turn");
		helper.assertValueEqual(2, scripts.effects().get(ResourceLocation.parse("one:anchors")).layers().size(), "anchored layers");
		// clients get the json of every loaded effect
		helper.assertTrue(scripts.effects().get(ResourceLocation.parse("one:bare")).json().toString().contains("\"photon\""), "clients aren't sent the photon layer");
		helper.succeed();
	}

	// volume and pitch of the hit sounds
	private static final List<String> HITS = new ArrayList<>();

	static {
		NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class, event -> {
			if (event.getSound() != null && event.getSound().value().getLocation().equals(ResourceLocation.parse("ucmgametest:clang")))
				HITS.add(event.getNewVolume() + " " + event.getNewPitch());
		});
	}

	static ServerPlayer player(GameTestHelper helper, Vec3 at) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		ChannelAttributes.getOrCreateCommonChannels(player.connection.getConnection(), ConnectionProtocol.PLAY).add(Constants.id("effect"));
		player.moveTo(at);
		return player;
	}

	static List<PlayedEffect> sent(ServerPlayer player) {
		EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
		// the server holds packets back while it ticks
		channel.flushOutbound();
		return channel.outboundMessages().stream()
			.map(message -> message instanceof ClientboundCustomPayloadPacket packet && packet.payload() instanceof EffectPayload sent ? sent.effect() : null)
			.filter(Objects::nonNull).toList();
	}

	@GameTest(template = "empty")
	public static void playEffectReachesNearbyPlayers(GameTestHelper helper) {
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		ServerPlayer near = player(helper, pig.position().add(5, 0, 0)), far = player(helper, pig.position().add(100, 0, 0));
		Scripts scripts = MoveTests.load(helper, "particles/spark", "{\"texture\": \"flame\", \"values\": {\"heat\": 1}}", "effects/hit", HIT,
			"functions/play", """
				{"params": {"e": "entity"}, "body": [{"type": "play_effect", "effect": "hit", "at": "$e", "from": "$e", "values": {"damage": 8}}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "play_effect didn't compile: " + scripts.errors());
		scripts.function(ResourceLocation.parse("ucmgametest:play")).invoke(new Ctx(0, 100_000), pig);
		PlayedEffect wanted = new PlayedEffect(ResourceLocation.parse("ucmgametest:hit"), pig.getId(), pig.position(), Map.of("damage", 8F), pig.getId(), null);
		helper.assertValueEqual(List.of(wanted), sent(near), "what the near player got");
		helper.assertValueEqual(List.of(), sent(far), "what the far player got");
		for (ServerPlayer player : List.of(near, far)) helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void heldEffectsRunUntilStopped(GameTestHelper helper) {
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		// only the aura is in the pack too
		String aura = "{\"values\": {\"power\": 1}, \"layers\": [{\"type\": \"sound\", \"sound\": \"a\", \"loop\": true}]}";
		Scripts scripts = MoveTests.load(helper, "effects/aura", aura, "effects/gone", aura,
			"functions/start", """
				{"params": {"e": "entity", "id": "string", "power": "number"}, "body": [
					{"type": "start_effect", "effect": "$id", "on": "$e", "values": {"power": "$power"}}]}""",
			"functions/stop", """
				{"params": {"e": "entity"}, "body": [{"type": "stop_effect", "on": "$e", "effect": "aura"}]}""",
			"functions/stop_all", """
				{"params": {"e": "entity"}, "body": [{"type": "stop_effect", "on": "$e"}]}""",
			"functions/playing", """
				{"params": {"e": "entity", "id": "string"}, "returns": "boolean", "result": {"type": "effect_playing", "on": "$e", "effect": "$id"}}""");
		helper.assertTrue(scripts.errors().isEmpty(), "the held effect blocks didn't compile: " + scripts.errors());
		run(scripts, "start", pig, "aura", 2.0);
		run(scripts, "start", pig, "gone", 1.0);
		helper.assertValueEqual(true, run(scripts, "playing", pig, "aura"), "playing after start_effect");
		long start = helper.getLevel().getGameTime();
		helper.runAfterDelay(5, () -> {
			run(scripts, "start", pig, "aura", 3.0);
			Pig loaded = EntityType.PIG.create(helper.getLevel());
			loaded.load(pig.saveWithoutId(new CompoundTag()));
			helper.assertValueEqual(Map.of(ResourceLocation.parse("ucmgametest:aura"), new HeldEffects.Held(Map.of("power", 3F), start)),
				PlatformHelper.getInstance().heldEffects(loaded).running(), "effects after loading, without the one that lost its file");

			CompoundTag edited = pig.saveWithoutId(new CompoundTag());
			CompoundTag values = edited.getCompound("neoforge:attachments").getCompound("ucm:effects").getCompound("ucmgametest:aura").getCompound("values");
			values.putFloat("power", Float.POSITIVE_INFINITY);
			values.putFloat("undeclared", 1);
			Pig broken = EntityType.PIG.create(helper.getLevel());
			broken.load(edited);
			helper.assertValueEqual(Map.of(ResourceLocation.parse("ucmgametest:aura"), new HeldEffects.Held(Map.of(), start)),
				PlatformHelper.getInstance().heldEffects(broken).running(), "effects after loading bad values");

			run(scripts, "stop", pig);
			helper.assertValueEqual(false, run(scripts, "playing", pig, "aura"), "playing after stop_effect");
			helper.assertValueEqual(true, run(scripts, "playing", pig, "gone"), "the other one after stop_effect");
			run(scripts, "stop_all", pig);
			helper.assertValueEqual(false, run(scripts, "playing", pig, "gone"), "playing after stopping all");

			run(scripts, "start", pig, "aura", 1.0);
			pig.kill();
			helper.assertValueEqual(false, run(scripts, "playing", pig, "aura"), "playing after death");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void attackBlockPlaysItsEffect(GameTestHelper helper) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1);
		zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
		zombie.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		Player attacker = helper.makeMockPlayer(GameType.SURVIVAL);
		attacker.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 1), punched = helper.spawnWithNoFreeWill(EntityType.PIG, 4, 1, 1);
		ServerPlayer near = player(helper, pig.position().add(5, 0, 0));
		Scripts scripts = MoveTests.load(helper, "effects/blood", """
				{"values": {"damage": 0, "killed": 0, "health_share": 0}, "layers": [{"type": "sound", "sound": "a"}]}""",
			"effects/bare", "{\"values\": {\"damage\": 0}, \"layers\": [{\"type\": \"sound\", \"sound\": \"a\"}]}",
			"functions/hit", """
				{"params": {"a": "living", "t": "living", "effect": "string", "power": "number"}, "body": [
					{"type": "attack", "attacker": "$a", "target": "$t", "damage": 2, "knockback": 0, "ignore_iframes": true, "effect": "$effect",
						"sound": "ucmgametest:clang", "sound_volume": {"type": "divide", "a": "$power", "b": 10}, "sound_pitch": 1.5}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "the attack block didn't compile: " + scripts.errors());
		HITS.clear();
		run(scripts, "hit", zombie, pig, "blood", 8.0);
		run(scripts, "hit", zombie, pig, "blood", 20.0);
		run(scripts, "hit", attacker, punched, "bare", 10.0);
		ResourceLocation blood = ResourceLocation.parse("ucmgametest:blood");
		ResourceLocation metal = ResourceLocation.parse("ucm:metal");
		helper.assertValueEqual(List.of(
			new PlayedEffect(blood, pig.getId(), Vec3.ZERO, Map.of("damage", 8F, "health_share", 0.8F, "killed", 0F), zombie.getId(), metal),
			new PlayedEffect(blood, pig.getId(), Vec3.ZERO, Map.of("damage", 2F, "health_share", 0.2F, "killed", 1F), zombie.getId(), metal),
			new PlayedEffect(ResourceLocation.parse("ucmgametest:bare"), punched.getId(), Vec3.ZERO, Map.of("damage", 8F), attacker.getId(), Materials.NONE)
		), sent(near).stream().map(hit -> new PlayedEffect(hit.effect(), hit.entity(), Vec3.ZERO, hit.values(), hit.source(), hit.weapon())).toList(),
			"effects of the hits");
		helper.assertValueEqual(List.of("0.8 1.5", "2.0 1.5", "1.0 1.5"), HITS, "hit sounds");
		helper.getLevel().getServer().getPlayerList().remove(near);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void hitEffectsPlayWhereTheHitLanded(GameTestHelper helper) {
		ServerPlayer player = player(helper, helper.absoluteVec(new Vec3(3.5, 0, 0.5)));
		player.setYRot(0);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 0, 2);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 0, 5), other = helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 0, 5);
		Scripts scripts = MoveTests.load(helper, "effects/strike", Scripts.current().effects().get(ResourceLocation.parse("ucmgametest:strike")).json().toString(),
			"functions/play", """
				{"params": {"e": "living"}, "body": [{"type": "play_animation", "of": "$e", "animation": "ucmgametest:rows.strike"}]}""",
			"functions/hit", """
				{"params": {"a": "living", "t": "living"}, "body": [{"type": "attack", "attacker": "$a", "target": "$t", "effect": "strike"}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		run(scripts, "play", player);
		int number = Animator.active(player).getFirst().number();
		helper.runAfterDelay(5, () -> {
			Strike lied = new Strike(Map.of(pig.getId(), pig.position().add(40, 60, -20)), new Vec3(3, 0, 4), 900);
			Animator.hit(player, ResourceLocation.parse("ucmgametest:rows.strike"), number, 0, List.of(pig.getId()), lied);
			PlayedEffect cut = sent(player).getLast();
			helper.assertValueEqual(pig.getId(), cut.entity(), "what the blade hit");
			helper.assertTrue(pig.getBoundingBox().inflate(0.501).contains(cut.at()), "a point far off landed at " + cut.at() + ", the pig is at " + pig.position());
			Map<String, Float> values = cut.values();
			helper.assertTrue(dir(values).distanceTo(new Vec3(0.6, 0, 0.8)) < 1e-4, "direction of the blade " + dir(values));
			helper.assertValueEqual(200F, values.get("speed"), "speed of the blade");

			AABB box = other.getBoundingBox();
			Vec3 way = box.getCenter().subtract(zombie.getEyePosition()).normalize();
			run(scripts, "hit", zombie, other);
			PlayedEffect bite = sent(player).getLast();
			helper.assertValueEqual(other.getId(), bite.entity(), "what the husk hit");
			helper.assertTrue(Math.abs(bite.at().x - box.minX) < 0.1 && box.inflate(0.01).contains(bite.at()), "the husk's hit landed at " + bite.at() + " on " + box);
			helper.assertTrue(dir(bite.values()).distanceTo(way) < 1e-4, "direction of the husk's hit " + dir(bite.values()));
			helper.assertTrue(bite.values().get("normal_x") < -0.99F, "normal of the husk's hit " + bite.values());
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	private static Vec3 dir(Map<String, Float> values) {
		return new Vec3(values.get("dir_x"), values.get("dir_y"), values.get("dir_z"));
	}

	@GameTest(template = "empty")
	public static void hitFeelLayersLoadOrSayWhy(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "effects/feel", """
				{"values": {"damage": 0}, "layers": [
					{"type": "hitstop", "length": "0.06 + v.damage / 100", "jitter": 0.04, "who": "both", "material": "ucm:flesh"},
					{"type": "flash", "color": "#ff8000", "strength": 0.8, "length": 0.15, "except_material": ["ucm:metal", "ucm:stone"]},
					{"type": "camera", "shake": "v.damage / 10", "punch": 2, "fov": -0.05, "length": 0.25, "who": "source", "weapon": "ucm:wood"}]}""",
			"effects/who", "{\"layers\": [{\"type\": \"hitstop\", \"who\": \"target\"}]}",
			"effects/color", "{\"layers\": [{\"type\": \"flash\", \"color\": \"red\"}]}",
			"effects/material", "{\"layers\": [{\"type\": \"sound\", \"sound\": \"a\", \"material\": \"ucm:cheese\"}]}",
			// flesh is only an entity material
			"effects/kind", "{\"layers\": [{\"type\": \"sound\", \"sound\": \"a\", \"weapon\": \"ucm:flesh\"}]}");
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.put(error.file().getPath(), error.path()));
		helper.assertValueEqual(Map.of("effects/who", "layers[0].who", "effects/color", "layers[0].color", "effects/material", "layers[0].material",
			"effects/kind", "layers[0].weapon"),
			errors, "files with errors");
		helper.assertValueEqual(Set.of(ResourceLocation.parse("ucmgametest:feel")), scripts.effects().keySet(), "loaded effects");
		// the data pack one, checked while the tags were still loading
		helper.assertTrue(Scripts.current().effects().containsKey(ResourceLocation.parse("ucmgametest:metal_only")), "the pack effect didn't load");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void slashAndStreakLoadOrSayWhy(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "effects/cut", """
				{"layers": [
					{"type": "world", "look": "slash"},
					{"type": "world", "look": "slash", "count": 5, "size": 2, "width": 0.3, "turn": 45},
					{"type": "trail", "streak": 0.4},
					{"type": "trail", "streak": 0.4, "lies": "ground", "from": "entity"}]}""",
			"effects/many", "{\"layers\": [{\"type\": \"world\", \"look\": \"slash\", \"count\": 9}]}",
			"effects/part", "{\"layers\": [{\"type\": \"world\", \"look\": \"slash\", \"count\": 1.5}]}",
			"effects/ring", "{\"layers\": [{\"type\": \"world\", \"look\": \"ring\", \"count\": 2}]}",
			"effects/far", "{\"layers\": [{\"type\": \"world\", \"look\": \"slash\", \"to\": 2}]}",
			"effects/thin", "{\"layers\": [{\"type\": \"trail\", \"streak\": 0}]}",
			"effects/both", "{\"layers\": [{\"type\": \"trail\", \"streak\": 0.4, \"to\": \"blade_tip\"}]}",
			"effects/loose", "{\"layers\": [{\"type\": \"trail\", \"lies\": \"ground\"}]}",
			"effects/wall", "{\"layers\": [{\"type\": \"trail\", \"streak\": 0.4, \"lies\": \"wall\"}]}");
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.put(error.file().getPath(), error.path()));
		helper.assertValueEqual(Map.of("effects/many", "layers[0].count", "effects/part", "layers[0].count", "effects/ring", "layers[0].count",
			"effects/far", "layers[0].to", "effects/thin", "layers[0].streak", "effects/both", "layers[0].to", "effects/loose", "layers[0].lies",
			"effects/wall", "layers[0].lies"), errors, "files with errors");
		List<EffectFile.Layer> layers = scripts.effects().get(ResourceLocation.parse("ucmgametest:cut")).layers();
		EffectFile.World plain = (EffectFile.World) layers.get(0), burst = (EffectFile.World) layers.get(1);
		helper.assertValueEqual(1, plain.count(), "count");
		helper.assertValueEqual(0.15F, plain.width(), "width");
		helper.assertValueEqual(true, plain.glow(), "glow");
		helper.assertValueEqual(5, burst.count(), "burst count");
		EffectFile.Trail camera = (EffectFile.Trail) layers.get(2), ground = (EffectFile.Trail) layers.get(3);
		helper.assertValueEqual(EffectFile.Anchor.Point.BLADE_TIP, camera.from(), "from");
		helper.assertValueEqual(false, camera.ground(), "lies on the ground");
		helper.assertValueEqual(true, ground.ground(), "lies on the ground");
		helper.assertValueEqual(EffectFile.Anchor.Point.ENTITY, ground.from(), "from");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void anchorsAndTrailsLoadOrSayWhy(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "effects/slash", """
				{"layers": [
					{"type": "trail", "length": 0.35, "from": {"bone": "right_arm", "offset": [0, -10, 0]}, "hand": "off",
						"color": "#66ccff", "blend": "normal", "texture": "mypack:slash", "edge": "middle", "taper": 0.5, "linger": 0.6},
					{"type": "particle", "particle": "minecraft:flame", "anchor": "blade_tip"},
					{"type": "particle", "particle": "minecraft:flame", "anchor": {"point": "blade_tip", "offset": [0, 2, 0]}},
					{"type": "trail"},
					{"type": "trail", "ramp": ["#5a0a00", "#ff5a00", "#ffd040"], "rim": 0.12, "rim_color": "#66ccff", "solid": 0.9, "ragged": 0.6,
						"grain": 2, "out": 0.15}]}""",
			"effects/grounded", "{\"layers\": [{\"type\": \"trail\", \"from\": {\"point\": \"entity\"}}]}",
			"effects/joint", "{\"layers\": [{\"type\": \"trail\", \"to\": {\"point\": \"elbow\"}}]}",
			"effects/anchor", "{\"layers\": [{\"type\": \"particle\", \"particle\": \"minecraft:flame\", \"anchor\": \"elbow\"}]}",
			"effects/blend", "{\"layers\": [{\"type\": \"trail\", \"blend\": \"glow\"}]}",
			"effects/hand", "{\"layers\": [{\"type\": \"trail\", \"hand\": \"left\"}]}",
			"effects/edge", "{\"layers\": [{\"type\": \"trail\", \"edge\": \"back\"}]}",
			"effects/end", "{\"layers\": [{\"type\": \"trail\", \"end_color\": \"blue\"}]}",
			"effects/taper", "{\"layers\": [{\"type\": \"trail\", \"taper\": 1.5}]}",
			"effects/short", "{\"layers\": [{\"type\": \"trail\", \"ramp\": [\"#ff0000\"]}]}",
			"effects/long", "{\"layers\": [{\"type\": \"trail\", \"ramp\": [" + "\"#ff0000\", ".repeat(8) + "\"#ff0000\"]}]}",
			"effects/stop", "{\"layers\": [{\"type\": \"trail\", \"ramp\": [\"#ff0000\", \"blue\"]}]}",
			"effects/rim", "{\"layers\": [{\"type\": \"trail\", \"rim\": 0.6}]}",
			"effects/solid", "{\"layers\": [{\"type\": \"trail\", \"solid\": 1.5}]}",
			"effects/ragged", "{\"layers\": [{\"type\": \"trail\", \"ragged\": -1}]}",
			"effects/grain", "{\"layers\": [{\"type\": \"trail\", \"ragged\": 1, \"grain\": 0.1}]}",
			"effects/out", "{\"layers\": [{\"type\": \"trail\", \"out\": 0}]}",
			"effects/bare_rim", "{\"layers\": [{\"type\": \"trail\", \"rim_color\": \"#ff0000\"}]}",
			"effects/bare_grain", "{\"layers\": [{\"type\": \"trail\", \"grain\": 2}]}");
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.put(error.file().getPath(), error.path()));
		Map<String, String> expected = new HashMap<>(Map.of("effects/anchor", "layers[0].anchor", "effects/blend", "layers[0].blend",
			"effects/hand", "layers[0].hand", "effects/end", "layers[0].end_color", "effects/edge", "layers[0].edge",
			"effects/grounded", "layers[0].from.point", "effects/joint", "layers[0].to.point", "effects/taper", "layers[0].taper"));
		expected.putAll(Map.of("effects/short", "layers[0].ramp", "effects/long", "layers[0].ramp", "effects/stop", "layers[0].ramp[1]",
			"effects/rim", "layers[0].rim", "effects/solid", "layers[0].solid", "effects/ragged", "layers[0].ragged", "effects/grain", "layers[0].grain",
			"effects/out", "layers[0].out", "effects/bare_rim", "layers[0].rim_color", "effects/bare_grain", "layers[0].grain"));
		helper.assertValueEqual(expected, errors, "files with errors");
		List<EffectFile.Layer> layers = scripts.effects().get(ResourceLocation.parse("ucmgametest:slash")).layers();
		EffectFile.Trail trail = (EffectFile.Trail) layers.get(0);
		helper.assertValueEqual(new EffectFile.Anchor.Bone("right_arm", new Vec3(0, -10, 0)), trail.from(), "from");
		helper.assertValueEqual(EffectFile.Anchor.Point.BLADE_TIP, trail.to(), "default to");
		helper.assertValueEqual(0x66CCFF, trail.endColor(), "default end_color");
		helper.assertValueEqual(EffectFile.Anchor.Point.BLADE_TIP, ((EffectFile.Particles) layers.get(1)).anchor(), "particle anchor");
		helper.assertValueEqual(new EffectFile.Anchor.Moved(EffectFile.Anchor.Point.BLADE_TIP, new Vec3(0, 2, 0)),
			((EffectFile.Particles) layers.get(2)).anchor(), "moved anchor");
		helper.assertValueEqual(EffectFile.Edge.MIDDLE, trail.edge(), "edge");
		helper.assertValueEqual(EffectFile.Edge.TRAILING, ((EffectFile.Trail) layers.get(3)).edge(), "default edge");
		helper.assertValueEqual(0.5F, trail.taper(), "taper");
		helper.assertValueEqual(0F, ((EffectFile.Trail) layers.get(3)).taper(), "default taper");
		EffectFile.Trail surface = (EffectFile.Trail) layers.get(4);
		helper.assertValueEqual(List.of(0x5A0A00, 0xFF5A00, 0xFFD040), surface.ramp(), "ramp");
		helper.assertValueEqual(0.12F, surface.rim(), "rim");
		helper.assertValueEqual(0x66CCFF, surface.rimColor(), "rim_color");
		helper.assertValueEqual(0.9F, surface.solid(), "solid");
		helper.assertValueEqual(0.6F, surface.ragged(), "ragged");
		helper.assertValueEqual(2F, surface.grain(), "grain");
		helper.assertValueEqual(0.15F, surface.out(), "out");
		EffectFile.Trail plain = (EffectFile.Trail) layers.get(3);
		helper.assertValueEqual(EffectFile.Blend.NORMAL, plain.blend(), "default blend");
		helper.assertValueEqual(List.of(), plain.ramp(), "default ramp");
		helper.assertValueEqual(0F, plain.rim(), "default rim");
		helper.assertValueEqual(0F, plain.solid(), "default solid");
		helper.assertValueEqual(0F, plain.ragged(), "default ragged");
		helper.assertValueEqual(1F, plain.grain(), "default grain");
		helper.assertValueEqual(0.6F, trail.out(), "default out is linger");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void screenLayersLoadOrSayWhy(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "effects/looks", """
				{"layers": [
					{"type": "screen", "look": "tint"},
					{"type": "screen", "look": "flash"},
					{"type": "screen", "look": "vignette"},
					{"type": "screen", "look": "texture", "texture": "mypack:frost", "color": "#66ccff", "blend": "add", "who": "both"},
					{"type": "screen", "look": "bars"}]}""",
			"effects/look", "{\"layers\": [{\"type\": \"screen\", \"look\": \"sepia\"}]}",
			"effects/missing", "{\"layers\": [{\"type\": \"screen\", \"look\": \"texture\"}]}",
			"effects/picture", "{\"layers\": [{\"type\": \"screen\", \"look\": \"tint\", \"texture\": \"mypack:frost\"}]}",
			"effects/size", "{\"layers\": [{\"type\": \"screen\", \"look\": \"tint\", \"size\": 0.2}]}",
			"effects/bars", "{\"layers\": [{\"type\": \"screen\", \"look\": \"bars\", \"blend\": \"add\"}]}",
			"effects/never", "{\"layers\": [{\"type\": \"screen\", \"look\": \"tint\", \"fade_out\": 0}]}");
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.put(error.file().getPath(), error.path()));
		helper.assertValueEqual(Map.of("effects/look", "layers[0].look", "effects/missing", "layers[0].texture", "effects/picture", "layers[0].texture",
			"effects/size", "layers[0].size", "effects/bars", "layers[0].blend", "effects/never", "layers[0].length"), errors, "files with errors");
		List<EffectFile.Screen> layers = scripts.effects().get(ResourceLocation.parse("ucmgametest:looks")).layers().stream()
			.map(EffectFile.Screen.class::cast).toList();
		helper.assertValueEqual(List.of(0xFFFFFF, 0xFFFFFF, 0, 0x66CCFF, 0), layers.stream().map(EffectFile.Screen::color).toList(), "colors");
		helper.assertValueEqual(List.of(EffectFile.Blend.NORMAL, EffectFile.Blend.ADD, EffectFile.Blend.NORMAL, EffectFile.Blend.ADD, EffectFile.Blend.NORMAL),
			layers.stream().map(EffectFile.Screen::blend).toList(), "blends");
		helper.assertValueEqual(0.3F, layers.get(0).fadeOut(), "default fade_out");
		helper.assertValueEqual(0.12F, layers.get(4).size(), "default size");
		helper.assertValueEqual(EffectFile.Who.SELF, layers.get(0).who(), "default who");
		helper.assertValueEqual(ResourceLocation.parse("mypack:frost"), layers.get(3).texture(), "texture");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void postLooksLoadOrSayWhy(GameTestHelper helper) {
		String one = "{\"layers\": [{\"type\": \"screen\", \"length\": 1, \"look\": %s}]}";
		Scripts scripts = MoveTests.load(helper, "effects/looks", """
				{"layers": [
					{"type": "screen", "look": "desaturate", "length": 1},
					{"type": "screen", "look": "blur", "length": 1},
					{"type": "screen", "look": "radial_blur", "length": 1},
					{"type": "screen", "look": "color_split", "length": 1},
					{"type": "screen", "look": "distort", "length": 1},
					{"type": "screen", "look": "shader", "length": 1, "shader": "mypack:drunk", "inputs": {"Wobble": 0.5, "Haze": "v.random_1"}}]}""",
			"effects/color", one.formatted("\"blur\", \"color\": \"#ff0000\""),
			"effects/size", one.formatted("\"desaturate\", \"size\": 0.01"),
			"effects/center", one.formatted("\"blur\", \"center\": [0.5, 0.5]"),
			"effects/speed", one.formatted("\"blur\", \"speed\": 2"),
			"effects/shader", one.formatted("\"blur\", \"shader\": \"mypack:drunk\""),
			"effects/missing", one.formatted("\"shader\""),
			"effects/word", one.formatted("\"shader\", \"shader\": \"mypack:drunk\", \"inputs\": {\"a b\": 1}"),
			"effects/own", one.formatted("\"shader\", \"shader\": \"mypack:drunk\", \"inputs\": {\"Strength\": 1}"),
			"effects/ninth", one.formatted("\"shader\", \"shader\": \"mypack:drunk\", \"inputs\": "
				+ "{\"a\": 1, \"b\": 1, \"c\": 1, \"d\": 1, \"e\": 1, \"f\": 1, \"g\": 1, \"h\": 1, \"i\": 1}"),
			"effects/wide", one.formatted("\"blur\", \"size\": 0.2"));
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.put(error.file().getPath(), error.path()));
		Map<String, String> wanted = new HashMap<>();
		Map.of("color", "color", "size", "size", "center", "center", "speed", "speed", "shader", "shader", "missing", "shader", "word", "inputs.a b",
			"own", "inputs.Strength", "ninth", "inputs", "wide", "size").forEach((file, key) -> wanted.put("effects/" + file, "layers[0]." + key));
		helper.assertValueEqual(wanted, errors, "files with errors");
		List<EffectFile.Screen> layers = scripts.effects().get(ResourceLocation.parse("ucmgametest:looks")).layers().stream()
			.map(EffectFile.Screen.class::cast).toList();
		helper.assertValueEqual(List.of(0F, 0.01F, 0.08F, 0.004F, 0.02F, 0F), layers.stream().map(EffectFile.Screen::size).toList(), "default sizes");
		helper.assertValueEqual(0.5F, layers.get(2).center().x, "default center x");
		helper.assertValueEqual(0.5F, layers.get(2).center().y, "default center y");
		helper.assertValueEqual(1F, layers.get(4).speed(), "default speed");
		helper.assertValueEqual(1F, layers.get(0).strength().number(), "default strength");
		helper.assertValueEqual(ResourceLocation.parse("mypack:drunk"), layers.get(5).shader(), "shader");
		helper.assertValueEqual(List.of("Wobble", "Haze"), List.copyOf(layers.get(5).inputs().keySet()), "inputs");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void textLayersLoadOrSayWhy(GameTestHelper helper) {
		String one = "{\"layers\": [{\"type\": \"text\", %s}]}";
		Scripts scripts = MoveTests.load(helper, "effects/words",
			"{\"values\": {\"amount\": 0}, \"layers\": [{\"type\": \"text\", \"text\": \"%s\"}, {\"type\": \"text\", \"text\": \"-%s\", \"number\": \"v.amount\"}]}",
			"effects/bare", one.formatted("\"length\": 1"),
			"effects/blank", one.formatted("\"text\": \"\""),
			"effects/fine", one.formatted("\"text\": \"a\", \"decimals\": 3"),
			"effects/unknown", one.formatted("\"text\": \"a\", \"number\": \"v.amount\""),
			"effects/who", one.formatted("\"text\": \"a\", \"seen_by\": \"nobody\""),
			"effects/big", one.formatted("\"text\": \"a\", \"size\": 9"),
			"effects/never", one.formatted("\"text\": \"a\", \"length\": 0, \"fade_out\": 0"));
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.put(error.file().getPath(), error.path()));
		Map<String, String> wanted = new HashMap<>();
		Map.of("bare", "text", "blank", "text", "fine", "decimals", "unknown", "number", "who", "seen_by", "big", "size", "never", "length")
			.forEach((file, key) -> wanted.put("effects/" + file, "layers[0]." + key));
		helper.assertValueEqual(wanted, errors, "files with errors");
		List<EffectFile.Text> layers = scripts.effects().get(ResourceLocation.parse("ucmgametest:words")).layers().stream().map(EffectFile.Text.class::cast).toList();
		EffectFile.Text plain = layers.get(0);
		helper.assertValueEqual(List.of(0.3F, 0.6F, 0.2F, 0.8F, 0.3F), List.of(plain.size(), plain.rise(), plain.spread(), plain.length(), plain.fadeOut()), "default sizes and times");
		helper.assertValueEqual(List.of(true, true, false), List.of(plain.pop(), plain.shadow(), plain.throughWalls()), "default switches");
		helper.assertValueEqual(0xFFFFFF, plain.color(), "default color");
		helper.assertValueEqual(0, plain.decimals(), "default decimals");
		helper.assertTrue(plain.number() == null && plain.seenBy() == null, "no number and seen by everyone by default");
		helper.assertTrue(layers.get(1).number() != null, "the number formula is missing");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void worldLayersLoadOrSayWhy(GameTestHelper helper) {
		String one = "{\"layers\": [{\"type\": \"world\", %s}]}";
		Scripts scripts = MoveTests.load(helper, "effects/looks", """
				{"layers": [
					{"type": "world", "look": "ring"},
					{"type": "world", "look": "cracks"},
					{"type": "world", "look": "decal", "texture": "mypack:scorch"},
					{"type": "world", "look": "debris"},
					{"type": "world", "look": "beam", "to": "contact"},
					{"type": "world", "look": "slash"}]}""",
			"effects/bare", one.formatted("\"length\": 1"),
			"effects/look", one.formatted("\"look\": \"wave\""),
			"effects/colored", one.formatted("\"look\": \"cracks\", \"color\": \"#ff0000\""),
			"effects/picture", one.formatted("\"look\": \"debris\", \"texture\": \"mypack:scorch\""),
			"effects/missing", one.formatted("\"look\": \"decal\""),
			"effects/end", one.formatted("\"look\": \"beam\""),
			"effects/wide", one.formatted("\"look\": \"cracks\", \"radius\": 9"),
			"effects/swing", one.formatted("\"look\": \"decal\", \"texture\": \"mypack:scorch\", \"turn\": \"swing\""),
			"effects/jagged", one.formatted("\"look\": \"ring\", \"jagged\": 1"),
			"effects/never", one.formatted("\"look\": \"ring\", \"fade_out\": 0"));
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.put(error.file().getPath(), error.path()));
		Map<String, String> wanted = new HashMap<>();
		Map.of("bare", "look", "look", "look", "colored", "color", "picture", "texture", "missing", "texture", "end", "to", "wide", "radius",
			"swing", "turn", "jagged", "jagged", "never", "length").forEach((file, key) -> wanted.put("effects/" + file, "layers[0]." + key));
		helper.assertValueEqual(wanted, errors, "files with errors");
		EffectFile looks = scripts.effects().get(ResourceLocation.parse("ucmgametest:looks"));
		List<EffectFile.World> layers = looks.layers().stream().map(EffectFile.World.class::cast).toList();
		helper.assertValueEqual(List.of(EffectFile.World.Look.values()), layers.stream().map(EffectFile.World::look).toList(), "looks");
		EffectFile.World ring = layers.get(0), cracks = layers.get(1), decal = layers.get(2), debris = layers.get(3), beam = layers.get(4);
		helper.assertValueEqual(EffectFile.Anchor.Point.ENTITY, ring.anchor(), "default anchor");
		helper.assertValueEqual(1F, ring.strength().number(), "default strength");
		helper.assertValueEqual(List.of(0F, 0F, 0.3F), List.of(ring.fadeIn(), ring.length(), ring.fadeOut()), "default times");
		helper.assertValueEqual(0xFFFFFF, ring.color(), "default color");
		helper.assertValueEqual(EffectFile.Blend.NORMAL, ring.blend(), "default blend");
		helper.assertValueEqual(false, ring.glow(), "default glow");
		helper.assertValueEqual(List.of(0F, 4F, 0.5F), List.of(ring.from(), ring.to(), ring.width()), "default ring");
		helper.assertValueEqual(false, ring.facesCamera(), "default facing");
		helper.assertValueEqual(2F, cracks.radius(), "default cracks radius");
		helper.assertValueEqual(1F, decal.size(), "default size");
		helper.assertValueEqual(EffectFile.World.Spin.RANDOM, decal.spin(), "default turn");
		helper.assertValueEqual(List.of(3F, 0.5F), List.of(debris.radius(), debris.height()), "default debris");
		helper.assertValueEqual(EffectFile.Anchor.Point.CONTACT, beam.end(), "to");
		helper.assertValueEqual(EffectFile.Who.SELF, beam.endOn(), "default to_on");
		helper.assertValueEqual(List.of(0.1F, 0F, 0F, 0.05F), List.of(beam.width(), beam.scroll(), beam.jagged(), beam.every()), "default beam");
		helper.assertTrue(looks.json().toString().contains("\"world\""), "clients aren't sent the world layer");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void entityLayersLoadOrSayWhy(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "effects/looks", """
				{"layers": [
					{"type": "entity", "look": "tint"},
					{"type": "entity", "look": "outline"},
					{"type": "entity", "look": "aura"},
					{"type": "entity", "look": "afterimage"},
					{"type": "entity", "look": "item_glow"},
					{"type": "entity", "look": "size", "strength": 1.3},
					{"type": "entity", "look": "overlay", "texture": "mypack:eyes"}]}""",
			"effects/eyes", """
				{"layers": [{"type": "entity", "look": "overlay", "texture": "mypack:eyes", "color": "#ff0000", "strength": 0.5, "fade_in": 0.1,
					"length": 2, "fade_out": 0.4, "pulse": 2, "pulse_depth": 0.25, "who": "both", "blend": "normal", "glow": false, "scroll": [0.5, -1],
					"shader": "ucm:shimmer", "inputs": {"Speed": 3, "Age": "v.age"}}]}""",
			"effects/bare", "{\"layers\": [{\"type\": \"entity\", \"look\": \"overlay\"}]}",
			"effects/wide", "{\"layers\": [{\"type\": \"entity\", \"look\": \"overlay\", \"texture\": \"a\", \"size\": 2}]}",
			"effects/copies", "{\"layers\": [{\"type\": \"entity\", \"look\": \"overlay\", \"texture\": \"a\", \"every\": 0.1}]}",
			"effects/lingers", "{\"layers\": [{\"type\": \"entity\", \"look\": \"overlay\", \"texture\": \"a\", \"linger\": 1}]}",
			"effects/held", "{\"layers\": [{\"type\": \"entity\", \"look\": \"overlay\", \"texture\": \"a\", \"hand\": \"off\"}]}",
			"effects/lit", "{\"layers\": [{\"type\": \"entity\", \"look\": \"tint\", \"glow\": true}]}",
			"effects/shaded", "{\"layers\": [{\"type\": \"entity\", \"look\": \"tint\", \"shader\": \"ucm:shimmer\"}]}",
			"effects/fed", "{\"layers\": [{\"type\": \"entity\", \"look\": \"tint\", \"inputs\": {\"Speed\": 1}}]}",
			"effects/unshaded", "{\"layers\": [{\"type\": \"entity\", \"look\": \"overlay\", \"texture\": \"a\", \"inputs\": {\"Speed\": 1}}]}",
			"effects/crowded", """
				{"layers": [{"type": "entity", "look": "overlay", "texture": "a", "shader": "ucm:shimmer",
					"inputs": {"a": 1, "b": 1, "c": 1, "d": 1, "e": 1, "f": 1, "g": 1, "h": 1, "i": 1}}]}""",
			"effects/worded", """
				{"layers": [{"type": "entity", "look": "overlay", "texture": "a", "shader": "ucm:shimmer", "inputs": {"Speed": [1]}}]}""",
			"effects/look", "{\"layers\": [{\"type\": \"entity\", \"look\": \"blur\"}]}",
			"effects/grow", "{\"layers\": [{\"type\": \"entity\", \"look\": \"size\"}]}",
			"effects/colored", "{\"layers\": [{\"type\": \"entity\", \"look\": \"size\", \"strength\": 2, \"color\": \"#ff0000\"}]}",
			"effects/size", "{\"layers\": [{\"type\": \"entity\", \"look\": \"tint\", \"size\": 2}]}",
			"effects/scroll", "{\"layers\": [{\"type\": \"entity\", \"look\": \"outline\", \"scroll\": [1, 1]}]}",
			"effects/every", "{\"layers\": [{\"type\": \"entity\", \"look\": \"aura\", \"every\": 0.1}]}",
			"effects/hand", "{\"layers\": [{\"type\": \"entity\", \"look\": \"tint\", \"hand\": \"off\"}]}",
			"effects/picture", "{\"layers\": [{\"type\": \"entity\", \"look\": \"size\", \"strength\": 2, \"texture\": \"mypack:flames\"}]}",
			"effects/depth", "{\"layers\": [{\"type\": \"entity\", \"look\": \"tint\", \"pulse_depth\": 0.5}]}",
			"effects/pulse", "{\"layers\": [{\"type\": \"entity\", \"look\": \"tint\", \"pulse\": 11}]}",
			"effects/often", "{\"layers\": [{\"type\": \"entity\", \"look\": \"afterimage\", \"every\": 0.01}]}",
			"effects/never", "{\"layers\": [{\"type\": \"entity\", \"look\": \"tint\", \"fade_out\": 0}]}");
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.put(error.file().getPath(), error.path()));
		Map<String, String> wanted = new HashMap<>();
		Map.of("look", "look", "grow", "strength", "colored", "color", "size", "size", "scroll", "scroll", "every", "every", "hand", "hand",
			"picture", "texture", "depth", "pulse_depth", "pulse", "pulse").forEach((file, key) -> wanted.put("effects/" + file, "layers[0]." + key));
		wanted.put("effects/often", "layers[0].every");
		wanted.put("effects/never", "layers[0].length");
		Map.of("bare", "texture", "wide", "size", "copies", "every", "lingers", "linger", "held", "hand", "lit", "glow", "shaded", "shader",
			"fed", "inputs", "unshaded", "inputs", "crowded", "inputs").forEach((file, key) -> wanted.put("effects/" + file, "layers[0]." + key));
		wanted.put("effects/worded", "layers[0].inputs.Speed");
		helper.assertValueEqual(wanted, errors, "files with errors");
		List<EffectFile.EntityLook> layers = scripts.effects().get(ResourceLocation.parse("ucmgametest:looks")).layers().stream()
			.map(EffectFile.EntityLook.class::cast).toList();
		helper.assertValueEqual(List.of(EffectFile.EntityLook.Look.values()), layers.stream().map(EffectFile.EntityLook::look).toList(), "looks");
		EffectFile.EntityLook tint = layers.get(0), aura = layers.get(2), afterimage = layers.get(3);
		helper.assertValueEqual(1F, tint.strength().number(), "default strength");
		helper.assertValueEqual(0.3F, tint.fadeOut(), "default fade_out");
		helper.assertValueEqual(EffectFile.Who.SELF, tint.who(), "default who");
		helper.assertValueEqual(0F, tint.pulse(), "default pulse");
		helper.assertValueEqual(0.5F, tint.pulseDepth(), "default pulse_depth");
		helper.assertValueEqual(1F, aura.size(), "default size");
		helper.assertValueEqual(0.2F, aura.scroll().x, "default scroll u");
		helper.assertValueEqual(0.2F, aura.scroll().y, "default scroll v");
		helper.assertValueEqual(EffectFile.Blend.ADD, aura.blend(), "default aura blend");
		helper.assertValueEqual(0.08F, afterimage.every(), "default every");
		helper.assertValueEqual(0.3F, afterimage.linger(), "default linger");
		helper.assertValueEqual(EffectFile.Blend.NORMAL, afterimage.blend(), "default afterimage blend");
		helper.assertValueEqual(InteractionHand.MAIN_HAND, layers.get(4).hand(), "default hand");
		EffectFile.EntityLook overlay = layers.get(6);
		helper.assertValueEqual(EffectFile.Blend.ADD, overlay.blend(), "default overlay blend");
		helper.assertValueEqual(true, overlay.glow(), "default overlay glow");
		helper.assertValueEqual(Vec2.ZERO.x, overlay.scroll().x, "default overlay scroll u");
		helper.assertValueEqual(Vec2.ZERO.y, overlay.scroll().y, "default overlay scroll v");
		helper.assertValueEqual(1F, overlay.strength().number(), "default overlay strength");
		helper.assertTrue(overlay.shader() == null && overlay.inputs().isEmpty(), "an overlay has a shader by default");
		EffectFile.EntityLook eyes = (EffectFile.EntityLook) scripts.effects().get(ResourceLocation.parse("ucmgametest:eyes")).layers().getFirst();
		helper.assertValueEqual(ResourceLocation.parse("mypack:eyes"), eyes.texture(), "texture");
		helper.assertValueEqual(0xff0000, eyes.color(), "color");
		helper.assertValueEqual(List.of(0.5F, 0.1F, 2F, 0.4F, 2F, 0.25F),
			List.of(eyes.strength().number(), eyes.fadeIn(), eyes.length(), eyes.fadeOut(), eyes.pulse(), eyes.pulseDepth()), "timing");
		helper.assertValueEqual(EffectFile.Who.BOTH, eyes.who(), "who");
		helper.assertValueEqual(EffectFile.Blend.NORMAL, eyes.blend(), "blend");
		helper.assertValueEqual(false, eyes.glow(), "glow");
		helper.assertValueEqual(List.of(0.5F, -1F), List.of(eyes.scroll().x, eyes.scroll().y), "scroll");
		helper.assertValueEqual(ResourceLocation.parse("ucm:shimmer"), eyes.shader(), "shader");
		helper.assertValueEqual(List.of("Speed", "Age"), List.copyOf(eyes.inputs().keySet()), "inputs");
		helper.assertValueEqual(3F, eyes.inputs().get("Speed").number(), "input");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void materialsComeFromTags(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/material",
			"{\"params\": {\"e\": \"entity\"}, \"returns\": \"string\", \"result\": {\"type\": \"material_of\", \"of\": \"$e\"}}",
			"functions/item_material",
			"{\"params\": {\"i\": \"item_stack\"}, \"returns\": \"string\", \"result\": {\"type\": \"item_material\", \"stack\": \"$i\"}}");
		helper.assertTrue(scripts.errors().isEmpty(), "the material blocks didn't compile: " + scripts.errors());
		Map.of(EntityType.ZOMBIE, "ucm:flesh", EntityType.SKELETON, "ucm:bone", EntityType.IRON_GOLEM, "ucm:metal",
			// pig is flesh and glass, armor stands are only glass
			EntityType.PIG, "ucm:flesh", EntityType.ARMOR_STAND, "ucmgametest:glass", EntityType.BLAZE, "")
			.forEach((type, wanted) -> helper.assertValueEqual(wanted, run(scripts, "material", helper.spawn(type, 1, 1, 1)), "material of " + type));
		helper.assertValueEqual("ucm:metal", run(scripts, "item_material", new ItemStack(Items.IRON_SWORD)), "material of an iron sword");
		helper.assertValueEqual("", run(scripts, "item_material", ItemStack.EMPTY), "material of nothing");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void blocksHaveMaterials(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/block_material",
			"{\"params\": {\"l\": \"level\", \"p\": \"vec3\"}, \"returns\": \"string\", \"result\": {\"type\": \"block_material\", \"level\": \"$l\", \"at\": \"$p\"}}",
			"effects/sandy", "{\"layers\": [{\"type\": \"sound\", \"sound\": \"a\", \"material\": \"ucm:sand\"}]}",
			"effects/cheesy", "{\"layers\": [{\"type\": \"sound\", \"sound\": \"a\", \"material\": \"ucm:cheese\"}]}");
		helper.assertValueEqual(List.of("effects/cheesy"), scripts.errors().stream().map(error -> error.file().getPath()).toList(), "files with errors");
		BlockPos pos = new BlockPos(1, 1, 1);
		Map.of(Blocks.STONE, "ucm:stone", Blocks.OAK_PLANKS, "ucm:wood", Blocks.IRON_BLOCK, "ucm:metal", Blocks.SAND, "ucm:sand",
			Blocks.AMETHYST_BLOCK, "ucm_test:crystal", Blocks.AIR, "", Blocks.WATER, "").forEach((block, wanted) -> {
				helper.setBlock(pos, block);
				ResourceLocation material = Materials.of(helper.getBlockState(pos));
				helper.assertValueEqual(wanted, material == null ? "" : material.toString(), "material of " + block);
				helper.assertValueEqual(wanted, run(scripts, "block_material", helper.getLevel(), Vec3.atCenterOf(helper.absolutePos(pos))), "block_material of " + block);
			});
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void contactRowsLoadOrSayWhy(GameTestHelper helper) {
		String row = "{\"from\": 0.2, \"to\": 0.45, \"effect\": \"touch\"}";
		Scripts scripts = MoveTests.load(helper, "effects/touch", """
				{"values": {"speed": 0, "dir_x": 0, "dir_y": 0, "dir_z": 0, "normal_x": 0, "normal_y": 0, "normal_z": 0}, "layers": [
					{"type": "particle", "particle": "minecraft:block", "anchor": "contact", "count": "v.speed",
						"motion": ["v.dir_x * 4", "v.dir_y * 4 + 1", "v.dir_z + v.normal_x + v.normal_y + v.normal_z"]},
					{"type": "trail", "to": "contact"}]}""",
			"animations/touch", """
				{"animations": {"animation.ok": {"animation_length": 1}, "animation.bad": {"animation_length": 1}, "animation.many": {"animation_length": 1}},
					"ucm": {"animation.ok": {"events": {"0.5": []}, "contacts": [ROW]},
						"animation.bad": {"contacts": [
							{"from": 0.2, "to": 0.45, "effect": "touch", "colour": 1},
							{"from": 0.2, "to": 0.45, "effect": "nope"},
							{"from": 0.45, "to": 0.2, "effect": "touch"},
							{"from": 0.2, "to": 0.45, "effect": "touch", "every": 0.01}]},
						"animation.many": {"contacts": [ROW, ROW, ROW, ROW, ROW, ROW, ROW, ROW, ROW]}}}""".replace("ROW", row));
		helper.assertValueEqual(List.of("ucm.animation.bad.contacts[0].colour", "ucm.animation.bad.contacts[1].effect", "ucm.animation.bad.contacts[2].to",
			"ucm.animation.bad.contacts[3].every", "ucm.animation.many.contacts[8]"),
			scripts.errors().stream().map(LoadError::path).sorted().toList(), "errors: " + scripts.errors());

		ResourceLocation file = ResourceLocation.parse("ucmgametest:animations/touch");
		JsonElement sent = AnimationRows.forClients(scripts.animationFiles().get(file));
		helper.assertFalse(sent.getAsJsonObject().getAsJsonObject("ucm").getAsJsonObject("animation.ok").has("events"), "events were sent");
		Map<Where, Animation> spots = new HashMap<>();
		Animations.load(Map.of(file, sent), new ArrayList<>(), new HashMap<>(), spots, new HashSet<>());
		helper.assertValueEqual(List.of(new AnimationContact(0.2F, 0.45F, ResourceLocation.parse("ucmgametest:touch"), InteractionHand.MAIN_HAND, 0, Map.of())),
			AnimationContact.load(Map.of(file, sent), spots).get(ResourceLocation.parse("ucmgametest:ok")), "rows on the client");
		EffectFile.Particles particles = (EffectFile.Particles) scripts.effects().get(ResourceLocation.parse("ucmgametest:touch")).layers().get(0);
		helper.assertValueEqual(EffectFile.Anchor.Point.CONTACT, particles.anchor(), "particle anchor");
		helper.assertTrue(particles.block(), "a block particle isn't marked");
		helper.succeed();
	}

	private static Object run(Scripts scripts, String function, Object... args) {
		return scripts.function(ResourceLocation.parse("ucmgametest:" + function)).invoke(new Ctx(0, 100_000), args);
	}
}
