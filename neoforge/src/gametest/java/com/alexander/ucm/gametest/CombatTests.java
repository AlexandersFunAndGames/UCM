package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Combo;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.LockOn;
import com.alexander.ucm.move.Move;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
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
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class CombatTests {
	private static final List<Vec3> LANDED = new ArrayList<>();

	static {
		NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class, event -> {
			if (event.getSound() != null && event.getSound().value().getLocation().equals(id("landed"))) LANDED.add(event.getPosition());
		});
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Object call(GameTestHelper helper, Scripts scripts, String function, Object... args) {
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		ScriptFunction fn = scripts.function(id(function));
		helper.assertTrue(fn != null, function + " didn't load");
		return fn.invoke(new Ctx(0, 100_000), args);
	}

	private static Scripts load(GameTestHelper helper, String... pathsAndJson) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (int i = 0; i < pathsAndJson.length; i += 2) {
			files.put(id(pathsAndJson[i]), JsonParser.parseString(pathsAndJson[i + 1]));
		}
		return Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
	}

	@GameTest(template = "empty", timeoutTicks = 200)
	public static void comboCountsAndEnds(GameTestHelper helper) {
		Scripts scripts = load(helper,
			"functions/hurt", """
				{"params": {"e": "living", "by": "entity"}, "body": [{"type": "hurt", "of": "$e", "amount": 1, "attacker": "$by"}]}""",
			"functions/read", """
				{"params": {"e": "living"}, "body": [{"type": "store", "key": "combo_read", "of": "$e", "value": {"type": "combo", "of": "$e"}}]}""",
			"functions/reset", "{\"params\": {\"e\": \"living\"}, \"body\": [{\"type\": \"reset_combo\", \"of\": \"$e\"}]}",
			"data/combo_read", "{\"type\": \"number\"}");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 1, 3);
		for (int i = 0; i < 3; i++) {
			pig.invulnerableTime = 0;
			call(helper, scripts, "hurt", pig, zombie);
		}
		call(helper, scripts, "read", zombie);
		helper.assertValueEqual(3.0, stored(zombie, "combo_read"), "combo after 3 hits");
		helper.assertValueEqual(0, Combo.of(pig).hits(), "combo of the one hit");
		Zombie blocker = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 4);
		blocker.setYHeadRot(180);
		blocker.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
		blocker.startUsingItem(InteractionHand.OFF_HAND);
		helper.runAfterDelay(10, () -> {
			float health = blocker.getHealth();
			// the sun may have just burnt it
			blocker.invulnerableTime = 0;
			blocker.hurt(helper.getLevel().damageSources().mobAttack(zombie), 1);
			helper.assertValueEqual(health, blocker.getHealth(), "health after a blocked hit");
			helper.assertValueEqual(3, Combo.of(zombie).hits(), "combo after a blocked hit");
			pig.invulnerableTime = 0;
			pig.hurt(helper.getLevel().damageSources().thorns(zombie), 1);
			helper.assertValueEqual(3, Combo.of(zombie).hits(), "combo after thorns");
		});
		helper.runAfterDelay(70, () -> {
			call(helper, scripts, "read", zombie);
			helper.assertValueEqual(0.0, stored(zombie, "combo_read"), "combo after a pause");
			helper.assertValueEqual(3.0, stored(zombie, "combo_hits"), "hits the combo ended with");
			helper.assertValueEqual(1.0, stored(zombie, "combo_ends"), "combo_end runs");
			pig.invulnerableTime = 0;
			call(helper, scripts, "hurt", pig, zombie);
			call(helper, scripts, "reset", zombie);
			helper.assertValueEqual(0, Combo.of(zombie).hits(), "combo after a reset");
			helper.assertValueEqual(2.0, stored(zombie, "combo_ends"), "combo_end runs after a reset");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void lockOnChecksItsTarget(GameTestHelper helper) {
		Scripts scripts = load(helper,
			"functions/locked", "{\"params\": {\"p\": \"player\"}, \"returns\": \"living\", \"result\": {\"type\": \"locked_target\", \"of\": \"$p\"}}",
			"functions/lock", "{\"params\": {\"p\": \"player\", \"e\": \"living\"}, \"body\": [{\"type\": \"lock_on\", \"of\": \"$p\", \"target\": \"$e\"}]}",
			"functions/let_go", "{\"params\": {\"p\": \"player\"}, \"body\": [{\"type\": \"let_go\", \"of\": \"$p\"}]}");
		ServerPlayer player = AttackFileTests.player(helper);
		Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
		player.moveTo(at.x, at.y, at.z, 0, 0);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 1, 3);
		Zombie far = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 3);
		far.setPos(at.x, at.y + 34, at.z);
		LockOn.request(player, far.getId());
		helper.assertTrue(call(helper, scripts, "locked", player) == null, "locked on to one out of range");
		LockOn.request(player, player.getId());
		helper.assertTrue(call(helper, scripts, "locked", player) == null, "locked on to themselves");
		LockOn.request(player, zombie.getId());
		LockOn.tick(player);
		helper.assertTrue(call(helper, scripts, "locked", player) == zombie, "not locked on to the zombie");
		helper.assertTrue(Hits.aimTarget(player, new Move.Aim(5, 10, 0, 1)) == zombie, "aim doesn't take the locked one");
		call(helper, scripts, "let_go", player);
		helper.assertTrue(call(helper, scripts, "locked", player) == null, "locked after let_go");
		call(helper, scripts, "lock", player, zombie);
		zombie.kill();
		LockOn.tick(player);
		helper.assertTrue(call(helper, scripts, "locked", player) == null && LockOn.of(player).lost(), "still locked on to a dead one");
		call(helper, scripts, "lock", player, far);
		LockOn.tick(player);
		helper.assertTrue(LockOn.of(player) == LockOn.NONE, "didn't let go of one too far away");
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	private static Object stored(Entity entity, String key) {
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(entity).get(DataKey.active(id(key)));
		return entry == null ? null : entry.value();
	}

	@GameTest(template = "empty")
	public static void hurtCreditsAttacker(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/hurt", """
			{"params": {"e": "living", "by": "entity"}, "body": [{"type": "hurt", "of": "$e", "amount": 3, "attacker": "$by"}]}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 1, 3);
		float before = pig.getHealth();
		call(helper, scripts, "hurt", pig, zombie);
		helper.assertValueEqual(before - 3, pig.getHealth(), "pig health after 3 damage");
		helper.assertTrue(pig.getLastHurtByMob() == zombie, "pig was hurt by " + pig.getLastHurtByMob());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void unknownDamageType(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/bad", """
			{"params": {"e": "living"}, "body": [{"type": "hurt", "of": "$e", "amount": 1, "damage_type": "minecraft:not_a_type"}]}""", "functions/good", """
			{"params": {"e": "living"}, "body": [{"type": "hurt", "of": "$e", "amount": 1, "damage_type": "minecraft:magic"}]}""");
		helper.assertValueEqual(1, scripts.errors().size(), "error count " + scripts.errors());
		helper.assertValueEqual("body[0].damage_type", scripts.errors().get(0).path(), "error path");
		helper.assertTrue(scripts.function(id("good")) != null, "magic damage type should load");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void meleeAttack(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/hit", """
			{"params": {"m": "mob", "t": "entity"}, "body": [{"type": "melee_attack", "attacker": "$m", "target": "$t"}]}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 1);
		zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
		float before = pig.getHealth();
		call(helper, scripts, "hit", zombie, pig);
		helper.assertValueEqual(before - 4, pig.getHealth(), "pig health after the zombie's hit");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void mobAttackBlock(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/hit", """
			{"params": {"a": "living", "t": "living"}, "body": [{"type": "attack", "attacker": "$a", "target": "$t", "damage": 2, "knockback": 0,
				"hitstun": 20}]}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 1);
		zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
		float before = pig.getHealth();
		call(helper, scripts, "hit", zombie, pig);
		helper.assertValueEqual(before - 8, pig.getHealth(), "pig health after a hit with twice the damage");
		helper.assertTrue(Hits.stunned(pig), "pig isn't stunned");
		helper.assertTrue(pig.getDeltaMovement().horizontalDistance() < 0.001, "pig was pushed, motion " + pig.getDeltaMovement());
		helper.assertValueEqual(4.0, zombie.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage afterwards");
		try {
			call(helper, scripts, "hit", pig, zombie);
			helper.fail("a pig attacked");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("hurt"), "error should name hurt: " + e.getMessage());
			helper.succeed();
		}
	}

	@GameTest(template = "empty")
	public static void offHandAttackBlock(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/hit", """
			{"params": {"a": "living", "t": "living"}, "body": [{"type": "attack", "attacker": "$a", "target": "$t", "hand": "off", "damage": 1}]}""");
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_SWORD));
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 1, 1);
		zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);
		float before = zombie.getHealth();
		call(helper, scripts, "hit", player, zombie);
		helper.assertValueEqual(before - 6, zombie.getHealth(), "zombie health after the off hand sword");
		helper.assertTrue(player.getOffhandItem().is(Items.IRON_SWORD) && player.getMainHandItem().isEmpty(), "sword didn't go back to the off hand");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void attackBlockCleaves(GameTestHelper helper) {
		String attack = "{\"type\": \"attack\", \"attacker\": \"$a\", \"target\": \"$%s\", \"damage\": 1, \"knockback\": 0, \"cleave\": 0.5}";
		Scripts scripts = load(helper, "functions/around", """
			{"params": {"a": "living"}, "body": [{"type": "hitbox", "of": "$a", "shape": "sphere", "range": 3,
				"actions": [%s]}]}""".formatted(attack.formatted("target")),
			"functions/single", """
			{"params": {"a": "living", "t": "living"}, "body": [%s]}""".formatted(attack.formatted("t")));
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 1, 3);
		zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(zombie.position());
		player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
		zombie.setInvulnerable(true);
		Pig near = helper.spawnWithNoFreeWill(EntityType.PIG, 4, 1, 3), far = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 1, 5);
		for (LivingEntity attacker : List.of(zombie, player)) {
			String who = attacker == player ? "player" : "mob";
			if (attacker == player) zombie.discard();
			for (Pig pig : List.of(near, far)) {
				pig.setHealth(10);
				pig.invulnerableTime = 0;
			}
			call(helper, scripts, "around", attacker);
			helper.assertValueEqual(6F, near.getHealth(), "nearer pig after the " + who + "'s hitbox");
			helper.assertValueEqual(8F, far.getHealth(), "other pig after the " + who + "'s hitbox");
			far.invulnerableTime = 0;
			call(helper, scripts, "single", attacker, far);
			helper.assertValueEqual(4F, far.getHealth(), "other pig after the " + who + "'s attack without a hitbox");
		}
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void attackBlockLanded(GameTestHelper helper) {
		Scripts scripts = load(helper, "data/event_start", """
			{"type": "number"}""", "functions/hit", """
			{"params": {"a": "living", "t": "living"}, "body": [{"type": "attack", "attacker": "$a", "target": "$t", "sound": "ucmgametest:landed",
				"particle": "minecraft:crit", "landed": [
				{"type": "store", "key": "event_start", "of": "$t", "value": {"type": "add", "a": {"type": "data", "key": "event_start", "of": "$t"},
					"b": 1}}]}]}""", "functions/count", """
			{"params": {"e": "living"}, "returns": "number", "value": {"type": "data", "key": "event_start", "of": "$e"}}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		Pig bitten = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 1), punched = helper.spawnWithNoFreeWill(EntityType.PIG, 4, 1, 1);
		// saved because the hits push them
		List<Vec3> spots = List.of(bitten.position(), punched.position());
		LANDED.clear();
		call(helper, scripts, "hit", zombie, bitten);
		call(helper, scripts, "hit", player, punched);
		helper.runAfterDelay(1, () -> {
			call(helper, scripts, "hit", zombie, bitten);
			call(helper, scripts, "hit", player, punched);
			helper.assertValueEqual(1.0, call(helper, scripts, "count", bitten), "landed runs for the mob");
			helper.assertValueEqual(1.0, call(helper, scripts, "count", punched), "landed runs for the player");
			helper.assertValueEqual(spots, LANDED, "where the sounds were");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void attackBlockLimits(GameTestHelper helper) {
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 1);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1);
		for (String input : List.of("\"cleave\": -1", "\"cleave\": 101", "\"freeze\": 2.5", "\"freeze\": 11", "\"shake\": 5.5")) {
			Scripts scripts = load(helper, "functions/hit", """
				{"params": {"a": "living", "t": "living"}, "body": [{"type": "attack", "attacker": "$a", "target": "$t", %s}]}""".formatted(input));
			try {
				call(helper, scripts, "hit", zombie, pig);
			} catch (ScriptException e) {
				helper.assertTrue(e.getMessage().contains(input.substring(1, input.indexOf('"', 1))), input + " says " + e.getMessage());
				continue;
			}
			helper.fail(input + " went through");
		}
		Scripts dust = load(helper, "functions/hit", """
			{"params": {"a": "living", "t": "living"}, "body": [{"type": "attack", "attacker": "$a", "target": "$t", "particle": "minecraft:dust"}]}""");
		helper.assertValueEqual("body[0].particle", dust.errors().get(0).path(), "path of the particle error");
		helper.assertValueEqual(pig.getMaxHealth(), pig.getHealth(), "pig health");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void knockbackPushesAway(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/push", """
			{"params": {"e": "living", "from": "vec3"}, "body": [{"type": "knockback", "of": "$e", "strength": 0.5, "from": "$from"}]}""");
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 1, 3);
		Vec3 from = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
		call(helper, scripts, "push", pig, from);
		Vec3 motion = pig.getDeltaMovement();
		helper.assertTrue(motion.x > 0.3 && motion.z > 0.3, "pig should move away from " + from + ", motion " + motion);
		helper.assertTrue(Math.abs(motion.x - motion.z) < 0.001, "diagonal push should be even, motion " + motion);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void touchingBoxes(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/touch", """
			{"params": {"a": "entity", "b": "entity"}, "returns": "boolean", "value": {"type": "touching", "a": "$a", "b": "$b"}}""",
				"functions/touch_margin", """
			{"params": {"a": "entity", "b": "entity"}, "returns": "boolean", "value": {"type": "touching", "a": "$a", "b": "$b", "margin": 3}}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig near = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		Pig far = helper.spawnWithNoFreeWill(EntityType.PIG, 4, 1, 1);
		helper.assertValueEqual(true, call(helper, scripts, "touch", zombie, near), "overlapping boxes");
		helper.assertValueEqual(false, call(helper, scripts, "touch", zombie, far), "3 blocks apart");
		helper.assertValueEqual(true, call(helper, scripts, "touch_margin", zombie, far), "3 blocks apart with margin 3");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void canSeeThroughWall(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/see", """
			{"params": {"a": "living", "b": "entity"}, "returns": "boolean", "value": {"type": "can_see", "of": "$a", "target": "$b"}}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 7, 1, 1);
		helper.assertValueEqual(true, call(helper, scripts, "see", zombie, pig), "open air");
		for (int y = 1; y <= 4; y++) {
			for (int z = 0; z <= 3; z++) helper.setBlock(4, y, z, Blocks.STONE);
		}
		helper.assertValueEqual(false, call(helper, scripts, "see", zombie, pig), "stone wall between");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void moveToAndStop(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/go", """
			{"params": {"m": "mob", "to": "vec3"}, "body": [{"type": "move_to", "of": "$m", "to": "$to"}]}""", "functions/halt", """
			{"params": {"m": "mob"}, "body": [{"type": "stop_moving", "of": "$m"}]}""", "functions/walking", """
			{"params": {"m": "mob"}, "returns": "boolean", "value": {"type": "has_path", "of": "$m"}}""");
		for (int x = 0; x <= 8; x++) {
			for (int z = 0; z <= 8; z++) helper.setBlock(x, 0, z, Blocks.STONE);
		}
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		helper.assertValueEqual(false, call(helper, scripts, "walking", pig), "no path before move_to");
		// navigation needs the pig to have landed
		helper.runAfterDelay(3, () -> {
			call(helper, scripts, "go", pig, helper.absoluteVec(new Vec3(6.5, 1, 6.5)));
			helper.assertValueEqual(true, call(helper, scripts, "walking", pig), "path after move_to");
			call(helper, scripts, "halt", pig);
			helper.assertValueEqual(false, call(helper, scripts, "walking", pig), "path after stop_moving");
			helper.succeed();
		});
	}
}
