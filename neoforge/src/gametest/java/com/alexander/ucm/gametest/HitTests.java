package com.alexander.ucm.gametest;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.PlayerMoves;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import javax.annotation.Nullable;
import java.util.List;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class HitTests {
	@Nullable
	private static LivingEntity throwOn;
	private static int critSounds;

	static {
		NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class, event -> {
			if (event.getSound() != null && event.getSound().value() == SoundEvents.PLAYER_ATTACK_CRIT) critSounds++;
		});
		NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, event -> {
			if (event.getEntity() != throwOn) return;
			throwOn = null;
			throw new IllegalStateException("thrown mid hit");
		});
	}

	private static Move.Hit slash() {
		return Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "slash")).phases().get(1).hit();
	}

	private static Player swinging(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(0.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		helper.assertTrue(PlayerMoves.start(player, Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "slash")), 0, 1, 0), "move didn't start");
		return player;
	}

	private static Zombie zombie(GameTestHelper helper, double x, double z) {
		Zombie zombie = helper.spawn(EntityType.ZOMBIE, new Vec3(x, 0, z));
		zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);
		zombie.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, MobEffectInstance.INFINITE_DURATION));
		return zombie;
	}

	private static void toSwing(Player player) {
		for (int i = 0; i < 10; i++) PlayerMoves.tick(player);
	}

	private static void done(GameTestHelper helper, Player player) {
		PlayerMoves.forget(player);
		Animator.forget(player);
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 60)
	public static void hitDamagesAndStuns(GameTestHelper helper) {
		Player player = swinging(helper);
		Zombie target = zombie(helper, 2.5, 3.5);
		Zombie walker = zombie(helper, 6.5, 6.5);
		Zombie far = zombie(helper, 2.5, 7.5);
		Pig pig = helper.spawn(EntityType.PIG, new Vec3(2.5, 0, 4.5));
		Vec3[] start = new Vec3[1];
		helper.runAfterDelay(1, () -> {
			toSwing(player);
			Move.Phase swing = PlayerMoves.timeline(player).phase();
			helper.assertTrue(swing.hit() != null, "not in the hit phase");
			float expected = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * swing.hit().damage();
			PlayerMoves.hit(player, 1, 1, List.of(target.getId(), far.getId()));
			helper.assertTrue(Math.abs(target.getMaxHealth() - target.getHealth() - expected) < 0.01F, "damage " + (target.getMaxHealth() - target.getHealth()) + ", expected " + expected);
			helper.assertTrue(Hits.stunned(target), "target isn't stunned");
			helper.assertValueEqual(far.getMaxHealth(), far.getHealth(), "zombie past range and slack");
			float health = target.getHealth();
			target.invulnerableTime = 0;
			PlayerMoves.hit(player, 1, 1, List.of(target.getId()));
			helper.assertValueEqual(health, target.getHealth(), "second hit in one run");
			target.setTarget(pig);
			Vec3 away = helper.absoluteVec(new Vec3(6.5, 0, 0.5));
			target.getMoveControl().setWantedPosition(away.x, away.y, away.z, 1);
			walker.getMoveControl().setWantedPosition(away.x, away.y, away.z, 1);
			start[0] = target.position();
		});
		helper.runAfterDelay(16, () -> {
			helper.assertTrue(Hits.stunned(target), "stun ended early");
			helper.assertTrue(target.position().subtract(start[0]).horizontalDistance() < 0.01, "stunned zombie moved");
			helper.assertTrue(target.getMoveControl().hasWanted() && !walker.getMoveControl().hasWanted(), "stunned zombie's ai ticked");
			helper.assertValueEqual(pig.getMaxHealth(), pig.getHealth(), "stunned zombie attacked");
		});
		helper.runAfterDelay(24, () -> {
			helper.assertFalse(Hits.stunned(target), "stun never ended");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void hitsLandAcrossThePhase(GameTestHelper helper) {
		Player player = swinging(helper);
		Zombie walkIn = zombie(helper, 2.5, 7.5);
		Zombie slack = zombie(helper, 1.5, 3.0);
		Zombie after = zombie(helper, 3.5, 3.0);
		helper.runAfterDelay(1, () -> {
			toSwing(player);
			PlayerMoves.hit(player, 1, 1, List.of(walkIn.getId()));
			helper.assertValueEqual(walkIn.getMaxHealth(), walkIn.getHealth(), "hit out of range");
			for (int i = 0; i < 5; i++) PlayerMoves.tick(player);
			walkIn.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 3.5)));
			PlayerMoves.hit(player, 1, 1, List.of(walkIn.getId()));
			helper.assertTrue(walkIn.getHealth() < walkIn.getMaxHealth(), "later tick of the phase didn't hit");
			float health = walkIn.getHealth();
			walkIn.invulnerableTime = 0;
			PlayerMoves.hit(player, 1, 1, List.of(walkIn.getId()));
			helper.assertValueEqual(health, walkIn.getHealth(), "second hit in one run");
			for (int i = 0; i < 6; i++) PlayerMoves.tick(player);
			PlayerMoves.hit(player, 1, 1, List.of(slack.getId()));
			helper.assertTrue(slack.getHealth() < slack.getMaxHealth(), "hit inside the slack didn't land");
			PlayerMoves.tick(player);
			PlayerMoves.hit(player, 1, 1, List.of(after.getId()));
			helper.assertValueEqual(after.getMaxHealth(), after.getHealth(), "hit after the phase");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void critHitsAndLateHits(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		Zombie target = zombie(helper, 2.5, 3.5);
		Zombie late = zombie(helper, 1.5, 3.0);
		Zombie tooLate = zombie(helper, 3.5, 3.0);
		Move jab = Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "jab"));
		helper.runAfterDelay(1, () -> {
			helper.assertTrue(PlayerMoves.play(player, jab), "jab didn't start");
			float expected = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.5F;
			int sounds = critSounds;
			PlayerMoves.hit(player, -1, 0, List.of(target.getId()));
			helper.assertTrue(Math.abs(target.getMaxHealth() - target.getHealth() - expected) < 0.01F, "damage " + (target.getMaxHealth() - target.getHealth()) + ", expected " + expected);
			helper.assertValueEqual(sounds + 1, critSounds, "crit sounds");
		});
		helper.runAfterDelay(2, () -> {
			for (int i = 0; i < 3; i++) PlayerMoves.tick(player);
			helper.assertTrue(PlayerMoves.timeline(player) == null, "jab didn't end");
			PlayerMoves.hit(player, -1, 0, List.of(late.getId()));
			helper.assertTrue(late.getHealth() < late.getMaxHealth(), "late hit didn't land");
		});
		helper.runAfterDelay(5, () -> {
			PlayerMoves.hit(player, -1, 0, List.of(tooLate.getId()));
			helper.assertValueEqual(tooLate.getMaxHealth(), tooLate.getHealth(), "hit long after the move");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void wallBlocksHits(GameTestHelper helper) {
		for (int x = 1; x <= 3; x++) {
			helper.setBlock(x, 0, 2, Blocks.STONE);
			helper.setBlock(x, 1, 2, Blocks.STONE);
		}
		Player player = swinging(helper);
		Zombie behind = zombie(helper, 2.5, 3.5);
		helper.runAfterDelay(1, () -> {
			toSwing(player);
			PlayerMoves.hit(player, 1, 1, List.of(behind.getId()));
			helper.assertValueEqual(behind.getMaxHealth(), behind.getHealth(), "hit through a wall");
			done(helper, player);
		});
	}

	@GameTest(template = "empty")
	public static void weaponSkipsVanillaAttacks(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		Zombie zombie = zombie(helper, 2.5, 2.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		player.attack(zombie);
		helper.assertValueEqual(zombie.getMaxHealth(), zombie.getHealth(), "vanilla attack with a weapon");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		player.attack(zombie);
		helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "stick attack didn't hurt");
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void throwingHitCleansUp(GameTestHelper helper) {
		Player player = swinging(helper);
		Zombie first = zombie(helper, 2.5, 3.5);
		Zombie second = zombie(helper, 1.5, 3.0);
		helper.runAfterDelay(1, () -> {
			toSwing(player);
			throwOn = first;
			boolean thrown = false;
			try {
				PlayerMoves.hit(player, 1, 1, List.of(first.getId()));
			} catch (IllegalStateException e) {
				thrown = true;
			} finally {
				throwOn = null;
			}
			helper.assertTrue(thrown, "listener didn't throw");
			helper.assertFalse(Hits.attacking(), "hit state leaked");
			helper.assertFalse(player.getAttribute(Attributes.ATTACK_DAMAGE).hasModifier(Constants.id("move_damage")), "damage modifier leaked");
			helper.assertTrue(player.getAttackStrengthScale(0) < 1, "full strength leaked");
			PlayerMoves.hit(player, 1, 1, List.of(second.getId()));
			helper.assertTrue(second.getHealth() < second.getMaxHealth(), "later hit didn't land");
			helper.assertTrue(Hits.stunned(second), "later hit didn't stun");
			done(helper, player);
		});
	}

	@GameTest(template = "empty")
	public static void weaponPunchesDecorations(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		ItemFrame frame = new ItemFrame(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), Direction.NORTH);
		Vec3 at = helper.absoluteVec(new Vec3(2.5, 0, 2.5));
		ArmorStand stand = new ArmorStand(helper.getLevel(), at.x, at.y, at.z);
		helper.assertFalse(NeoForge.EVENT_BUS.post(new AttackEntityEvent(player, frame)).isCanceled(), "item frame attack canceled");
		helper.assertFalse(NeoForge.EVENT_BUS.post(new AttackEntityEvent(player, stand)).isCanceled(), "armor stand attack canceled");
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 60)
	public static void keyedHitsFollowTheTime(GameTestHelper helper) {
		Move turret = Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "turret"));
		helper.assertTrue(turret != null, "turret didn't load: " + Scripts.current().errors());
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(4.5, 0, 2.5)), 0, 0);
		Zombie left = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(7.5, 0, 2.5)), right = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(1.5, 0, 2.5));
		float full = left.getHealth();
		helper.assertTrue(PlayerMoves.play(player, turret), "move didn't start");
		List<Integer> both = List.of(left.getId(), right.getId());
		PlayerMoves.hit(player, -1, 0, both);
		helper.assertTrue(left.getHealth() < full, "left one missed at the start");
		helper.assertValueEqual(full, right.getHealth(), "health on the right at the start");
		helper.runAfterDelay(1, () -> {
			for (int i = 0; i < 39; i++) PlayerMoves.tick(player);
			float hurt = left.getHealth();
			PlayerMoves.hit(player, -1, 0, both);
			helper.assertTrue(right.getHealth() < full, "right one missed at the end");
			helper.assertValueEqual(hurt, left.getHealth(), "health on the left at the end");
			done(helper, player);
		});
	}

	@GameTest(template = "empty")
	public static void ownPetIsSafe(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		Wolf pet = helper.spawn(EntityType.WOLF, new Vec3(2.5, 0, 3.5));
		pet.tame(player);
		Wolf stray = helper.spawn(EntityType.WOLF, new Vec3(1.5, 0, 3.0));
		List<LivingEntity> targets = Hits.targets(player, slash().path(0, 1));
		helper.assertFalse(targets.contains(pet), "own wolf targeted");
		helper.assertTrue(targets.contains(stray), "stray wolf not targeted");
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void stunnedCreeperStopsFusing(GameTestHelper helper) {
		Creeper creeper = helper.spawn(EntityType.CREEPER, new Vec3(2.5, 0, 2.5));
		creeper.setSwellDir(1);
		Hits.stun(creeper, 20);
		helper.assertValueEqual(-1, creeper.getSwellDir(), "swell dir");
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(-1, creeper.getSwellDir(), "swell dir after ticks");
			helper.succeed();
		});
	}
}
