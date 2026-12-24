package com.alexander.ucm.gametest;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Carry;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.neoforge.AttackLandedPayload;
import com.alexander.ucm.neoforge.AttackPlayPayload;
import com.alexander.ucm.neoforge.StunPayload;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.store.Behavior;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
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
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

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

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	// started by the server, its play number is -1
	private static Player attacking(GameTestHelper helper, String attack) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		helper.assertTrue(PlayerAttacks.play(player, Scripts.current().attacks().attack(id(attack)), false), attack + " didn't start");
		return player;
	}

	private static void report(Player player, String animation, LivingEntity... targets) {
		Animator.hit(player, id(animation), -1, 0, Stream.of(targets).map(LivingEntity::getId).toList());
	}

	private static Move.Hit row(String animation) {
		Map<Where, Animation> spots = new HashMap<>();
		Animations.load(Scripts.current().animationFiles(), new ArrayList<>(), new HashMap<>(), spots);
		return HitboxRow.load(Scripts.current().animationFiles(), spots).get(id(animation)).getFirst().hit();
	}

	private static Zombie zombie(GameTestHelper helper, double x, double z) {
		Zombie zombie = helper.spawn(EntityType.ZOMBIE, new Vec3(x, 0, z));
		zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);
		// zombies burn in the sun and fire damage breaks the health checks
		zombie.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, MobEffectInstance.INFINITE_DURATION));
		return zombie;
	}

	private static void done(GameTestHelper helper, Player player) {
		PlayerAttacks.forget(player);
		Animator.forget(player);
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 60)
	public static void hitDamagesAndStuns(GameTestHelper helper) {
		Player player = attacking(helper, "hits_slash");
		Zombie target = zombie(helper, 2.5, 3.5);
		Zombie walker = zombie(helper, 6.5, 6.5);
		Zombie far = zombie(helper, 2.5, 7.5);
		Pig pig = helper.spawn(EntityType.PIG, new Vec3(2.5, 0, 4.5));
		Vec3[] start = new Vec3[1];
		helper.runAfterDelay(1, () -> {
			float expected = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.2F;
			report(player, "hits.slash", target, far);
			helper.assertTrue(Math.abs(target.getMaxHealth() - target.getHealth() - expected) < 0.01F, "damage " + (target.getMaxHealth() - target.getHealth()) + ", expected " + expected);
			helper.assertTrue(Hits.stunned(target), "target isn't stunned");
			helper.assertValueEqual(far.getMaxHealth(), far.getHealth(), "zombie past range and slack");
			float health = target.getHealth();
			target.invulnerableTime = 0;
			report(player, "hits.slash", target);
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
			// move control drops the wanted position on its first tick, only an unticked ai still has it
			helper.assertTrue(target.getMoveControl().hasWanted() && !walker.getMoveControl().hasWanted(), "stunned zombie's ai ticked");
			helper.assertValueEqual(pig.getMaxHealth(), pig.getHealth(), "stunned zombie attacked");
		});
		helper.runAfterDelay(24, () -> {
			helper.assertFalse(Hits.stunned(target), "stun never ended");
			done(helper, player);
		});
	}

	// only a real server player gets the attack cut and stun sent, spawn protection ends at 60 ticks
	@GameTest(template = "empty", timeoutTicks = 100)
	public static void interruptCutsAPlayersWindup(GameTestHelper helper) {
		Player attacker = helper.makeMockPlayer(GameType.SURVIVAL);
		ServerPlayer winding = AttackFileTests.player(helper);
		winding.setGameMode(GameType.SURVIVAL);
		winding.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		winding.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREEZE_ROD));
		Player swinging = helper.makeMockPlayer(GameType.SURVIVAL);
		swinging.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		swinging.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREEZE_ROD));
		// heavy winds up from tick 4 to 8
		helper.runAfterDelay(60, () -> helper.assertTrue(PlayerAttacks.play(swinging, Scripts.current().attacks().attack(id("heavy")), false), "heavy didn't start"));
		helper.runAfterDelay(65, () -> AttackFileTests.request(winding, "heavy", 1));
		helper.runAfterDelay(70, () -> {
			helper.assertTrue(Hits.open(winding) && !Hits.open(swinging), "windup check");
			float base = (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
			// the test server has pvp off
			boolean pvp = helper.getLevel().getServer().isPvpAllowed();
			helper.getLevel().getServer().setPvpAllowed(true);
			boolean hurt = Hits.attack(attacker, winding, GoalTests.STAGGER, true, null);
			helper.getLevel().getServer().setPvpAllowed(pvp);
			helper.assertTrue(hurt, "interrupt hit didn't hurt");
			helper.assertTrue(Hits.attack(attacker, swinging, GoalTests.STAGGER, true, null), "plain hit didn't hurt");
			helper.assertTrue(Math.abs(swinging.getMaxHealth() - swinging.getHealth() - base) < 0.01F, "plain damage " + (swinging.getMaxHealth() - swinging.getHealth()));
			helper.assertTrue(Math.abs(winding.getMaxHealth() - winding.getHealth() - base * 3) < 0.01F, "interrupt damage " + (winding.getMaxHealth() - winding.getHealth()));
			helper.assertFalse(PlayerAttacks.playing(winding, null), "interrupted attack kept running");
		});
		helper.runAfterDelay(81, () -> {
			helper.assertTrue(Hits.stunned(winding), "interrupt stun ended with the hit's own");
			helper.assertFalse(Hits.stunned(swinging), "plain stun lasted past the hit's own");
			for (Player player : List.of(winding, swinging)) {
				PlayerAttacks.forget(player);
				Animator.forget(player);
			}
			helper.getLevel().getServer().getPlayerList().remove(winding);
			helper.succeed();
		});
	}

	// hits.slash is active for ticks 0 to 9, late hits count for 2 more ticks
	@GameTest(template = "empty", timeoutTicks = 20)
	public static void hitsLandAcrossThePhase(GameTestHelper helper) {
		Player player = attacking(helper, "hits_slash");
		Zombie walkIn = zombie(helper, 2.5, 7.5);
		Zombie slack = zombie(helper, 1.5, 3.0);
		Zombie after = zombie(helper, 3.5, 3.0);
		// no AI, or they wander off between the hits
		for (Zombie zombie : List.of(walkIn, slack, after)) zombie.setNoAi(true);
		helper.runAfterDelay(1, () -> {
			report(player, "hits.slash", walkIn);
			helper.assertValueEqual(walkIn.getMaxHealth(), walkIn.getHealth(), "hit out of range");
		});
		helper.runAfterDelay(6, () -> {
			walkIn.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 3.5)));
			report(player, "hits.slash", walkIn);
			helper.assertTrue(walkIn.getHealth() < walkIn.getMaxHealth(), "later tick of the row didn't hit");
			float health = walkIn.getHealth();
			walkIn.invulnerableTime = 0;
			report(player, "hits.slash", walkIn);
			helper.assertValueEqual(health, walkIn.getHealth(), "second hit in one run");
		});
		helper.runAfterDelay(11, () -> {
			report(player, "hits.slash", slack);
			helper.assertTrue(slack.getHealth() < slack.getMaxHealth(), "hit inside the slack didn't land");
		});
		helper.runAfterDelay(12, () -> {
			report(player, "hits.slash", after);
			helper.assertValueEqual(after.getMaxHealth(), after.getHealth(), "hit after the row");
			done(helper, player);
		});
	}

	// hits.crit is one 3 tick crit row, it ends while hit reports may still be on the way
	@GameTest(template = "empty", timeoutTicks = 20)
	public static void critHitsAndLateHits(GameTestHelper helper) {
		Player player = attacking(helper, "hits_crit");
		Zombie target = zombie(helper, 2.5, 3.5);
		Zombie late = zombie(helper, 1.5, 3.0);
		Zombie tooLate = zombie(helper, 3.5, 3.0);
		helper.runAfterDelay(1, () -> {
			float expected = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.5F;
			int sounds = critSounds;
			report(player, "hits.crit", target);
			helper.assertTrue(Math.abs(target.getMaxHealth() - target.getHealth() - expected) < 0.01F, "damage " + (target.getMaxHealth() - target.getHealth()) + ", expected " + expected);
			helper.assertValueEqual(sounds + 1, critSounds, "crit sounds");
		});
		helper.runAfterDelay(3, () -> {
			PlayerAttacks.tick(player);
			helper.assertFalse(PlayerAttacks.playing(player, null), "attack didn't end");
		});
		helper.runAfterDelay(4, () -> {
			report(player, "hits.crit", late);
			helper.assertTrue(late.getHealth() < late.getMaxHealth(), "late hit didn't land");
		});
		helper.runAfterDelay(6, () -> {
			report(player, "hits.crit", tooLate);
			helper.assertValueEqual(tooLate.getMaxHealth(), tooLate.getHealth(), "hit long after the attack");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void fallingCritCanBeTurnedOff(GameTestHelper helper) {
		Player never = attacking(helper, "hits_crit_never");
		Player vanilla = attacking(helper, "hits_crit_vanilla");
		Zombie spared = zombie(helper, 2.5, 3.5);
		Zombie target = zombie(helper, 3.0, 3.0);
		helper.runAfterDelay(1, () -> {
			for (Player player : List.of(never, vanilla)) {
				player.setOnGround(false);
				player.fallDistance = 1;
			}
			float damage = (float) never.getAttributeValue(Attributes.ATTACK_DAMAGE);
			report(never, "hits.crit_never", spared);
			report(vanilla, "hits.crit_vanilla", target);
			helper.assertTrue(Math.abs(spared.getMaxHealth() - spared.getHealth() - damage) < 0.01F, "crit false did " + (spared.getMaxHealth() - spared.getHealth()));
			helper.assertTrue(Math.abs(target.getMaxHealth() - target.getHealth() - damage * 1.5F) < 0.01F, "no crit did " + (target.getMaxHealth() - target.getHealth()));
			PlayerAttacks.forget(never);
			Animator.forget(never);
			done(helper, vanilla);
		});
	}

	// the client reports what the blade touched, the server only knows the reach
	@GameTest(template = "empty", timeoutTicks = 20)
	public static void bladeHitsTheFirstTargetHarder(GameTestHelper helper) {
		Player player = attacking(helper, "hits_cut");
		player.moveTo(helper.absoluteVec(new Vec3(4.5, 0, 1.5)), 0, 0);
		for (int y = 0; y < 2; y++) helper.setBlock(3, y, 2, Blocks.STONE);
		Zombie walled = zombie(helper, 2.5, 3.5), far = zombie(helper, 4.5, 6.5), first = zombie(helper, 4.5, 3.5), second = zombie(helper, 5.5, 3.5);
		helper.runAfterDelay(1, () -> {
			float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			report(player, "hits.cut", walled, far, first, second);
			helper.assertValueEqual(walled.getMaxHealth(), walled.getHealth(), "health behind the wall");
			helper.assertValueEqual(far.getMaxHealth(), far.getHealth(), "health past the reach");
			helper.assertTrue(Math.abs(first.getMaxHealth() - first.getHealth() - damage) < 0.01F, "first took " + (first.getMaxHealth() - first.getHealth()) + ", not " + damage);
			helper.assertTrue(Math.abs(second.getMaxHealth() - second.getHealth() - damage / 2) < 0.01F, "second took " + (second.getMaxHealth() - second.getHealth()) + ", not " + damage / 2);
			done(helper, player);
		});
	}

	private static float lost(LivingEntity entity) {
		return entity.getMaxHealth() - entity.getHealth();
	}

	// survival reach is 3, z 2.5 is near the eyes and 4.2 near the tip. row 0 is the tip, row 1 the hilt
	@GameTest(template = "empty", timeoutTicks = 20)
	public static void bladeHitboxesSplitTheReach(GameTestHelper helper) {
		Player player = attacking(helper, "hits_edge");
		Zombie near = zombie(helper, 2.5, 2.5), tip = zombie(helper, 2.5, 4.2);
		helper.runAfterDelay(1, () -> {
			float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			// the tip row can't hit the near one
			report(player, "hits.edge", near);
			helper.assertTrue(lost(near) == 0, "the tip row took " + lost(near) + " from the near one");
			Animator.hit(player, id("hits.edge"), -1, 1, List.of(near.getId()));
			report(player, "hits.edge", tip);
			helper.assertTrue(Math.abs(lost(near) - damage / 2) < 0.01F, "near took " + lost(near) + ", not " + damage / 2);
			helper.assertTrue(Math.abs(lost(tip) - damage * 2) < 0.01F, "tip took " + lost(tip) + ", not " + damage * 2);
			done(helper, player);
		});
	}

	// z 3.95 is about 0.72 of the reach, short of the 0.75 tip part by less than the slack
	@GameTest(template = "empty", timeoutTicks = 20)
	public static void bladeTipLandsThroughTheSlack(GameTestHelper helper) {
		Player player = attacking(helper, "hits_tip");
		Zombie first = zombie(helper, 2.5, 3.95);
		helper.runAfterDelay(1, () -> {
			float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			report(player, "hits.tip", first);
			helper.assertTrue(Math.abs(lost(first) - damage * 2) < 0.01F, "alone the tip took " + lost(first) + ", not " + damage * 2);
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 30)
	public static void launchTakesThemAlong(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		Vec3 ground = helper.absoluteVec(new Vec3(4.5, 0, 2.5));
		player.moveTo(ground.x, ground.y, ground.z, 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		Zombie target = zombie(helper, 4.5, 4.5);
		// a pig because zombies in this pack jump when hurt
		Pig heavy = helper.spawn(EntityType.PIG, new Vec3(2.5, 0, 2.5));
		heavy.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
		float[] health = new float[1];
		helper.runAfterDelay(1, () -> {
			helper.assertTrue(PlayerAttacks.play(player, Scripts.current().attacks().attack(id("hits_launch")), false), "launch didn't start");
			report(player, "hits.launch", target, heavy);
			health[0] = target.getHealth();
			helper.assertTrue(health[0] < target.getMaxHealth() && heavy.getHealth() < heavy.getMaxHealth(), "launch didn't hurt");
		});
		// move the player up one block per tick, then back down
		for (int tick = 2; tick <= 9; tick++) {
			double height = Math.min(tick - 1, 9 - tick);
			// the carry runs at tick end, check the 4 block top a tick later
			boolean top = tick == 6;
			helper.runAfterDelay(tick, () -> {
				if (top) {
					helper.assertTrue(Math.abs(target.getY() - player.getY()) < 0.3, "target at " + (target.getY() - ground.y) + ", player at " + (player.getY() - ground.y));
					helper.assertTrue(Hits.stunned(target), "held target isn't stunned");
					helper.assertTrue(heavy.getY() - ground.y < 0.5, "heavy one went along");
					report(player, "hits.launch", target);
					helper.assertValueEqual(health[0], target.getHealth(), "health after a second hit on the way up");
				}
				player.setPos(ground.add(0, height, 0));
			});
		}
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(target.getY() - ground.y < 0.3 && target.getHealth() == health[0], "target came down at " + (target.getY() - ground.y) + " with " + target.getHealth());
			Animator.skipRow(player, id("hits.launch"), -1, 0);
			Animator.hit(player, id("hits.launch"), -1, 1, List.of(target.getId()));
			helper.assertTrue(target.getHealth() < health[0], "impact didn't hurt");
		});
		helper.runAfterDelay(11, () -> player.setPos(ground.add(0, 5, 0)));
		helper.runAfterDelay(12, () -> {
			helper.assertTrue(target.getY() - ground.y < 2, "still held after the impact");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void letGoWhenCutOff(GameTestHelper helper) {
		ServerPlayer player = AttackFileTests.player(helper);
		Vec3 ground = helper.absoluteVec(new Vec3(4.5, 0, 2.5));
		player.moveTo(ground.x, ground.y, ground.z, 0, 0);
		Zombie target = zombie(helper, 4.5, 4.5);
		helper.runAfterDelay(1, () -> {
			AttackFileTests.request(player, "hits_grab_rod", 1);
			Animator.hit(player, id("hits.launch"), 1, 0, List.of(target.getId()));
		});
		helper.runAfterDelay(2, () -> player.setPos(ground.add(0, 2, 0)));
		helper.runAfterDelay(3, () -> {
			helper.assertTrue(target.getY() > ground.y + 0.5, "not held");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
			PlayerAttacks.tick(player);
			player.setPos(ground.add(0, 8, 0));
		});
		helper.runAfterDelay(4, () -> {
			helper.assertTrue(target.getY() < ground.y + 3, "still held after a weapon swap");
			helper.getLevel().getServer().getPlayerList().remove(player);
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void teleportLetsGo(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		Vec3 ground = helper.absoluteVec(new Vec3(4.5, 0, 2.5));
		player.moveTo(ground.x, ground.y, ground.z, 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		Zombie target = zombie(helper, 4.5, 4.5);
		helper.runAfterDelay(1, () -> {
			helper.assertTrue(PlayerAttacks.play(player, Scripts.current().attacks().attack(id("hits_launch")), false), "launch didn't start");
			report(player, "hits.launch", target);
		});
		helper.runAfterDelay(2, () -> player.setPos(ground.add(0, 200, 0)));
		helper.runAfterDelay(3, () -> player.setPos(ground.add(0, 1, 0)));
		helper.runAfterDelay(4, () -> {
			helper.assertTrue(target.position().distanceTo(helper.absoluteVec(new Vec3(4.5, 0, 4.5))) < 1.5, "went along to " + target.position().subtract(ground));
			done(helper, player);
		});
	}

	// hits_launch can skip to its landing from tick 4 on
	@GameTest(template = "empty", timeoutTicks = 20)
	public static void slamAttacksLandSoftly(GameTestHelper helper) {
		Player player = attacking(helper, "hits_slash");
		helper.assertTrue(fallHurts(player), "hits_slash stopped fall damage");
		PlayerAttacks.forget(player);
		helper.assertTrue(PlayerAttacks.play(player, Scripts.current().attacks().attack(id("hits_launch")), false), "hits_launch didn't start");
		helper.assertTrue(fallHurts(player), "fall before the slam was soft");
		helper.runAfterDelay(4, () -> {
			helper.assertFalse(fallHurts(player), "fall in the slam hurt");
			Animator.skipRow(player, id("hits.launch"), -1, 0);
			helper.assertFalse(fallHurts(player), "fall right after the skip hurt");
		});
		helper.runAfterDelay(8, () -> {
			helper.assertTrue(PlayerAttacks.playing(player, id("hits_launch")), "hits_launch is over");
			helper.assertTrue(fallHurts(player), "fall well after the landing was soft");
			done(helper, player);
		});
	}

	private static boolean fallHurts(Player player) {
		player.setHealth(player.getMaxHealth());
		player.invulnerableTime = 0;
		player.causeFallDamage(8, 1, player.damageSources().fall());
		return player.getHealth() < player.getMaxHealth();
	}

	// hits_crit ends after 3 ticks, its hit reports can arrive 2 ticks later
	@GameTest(template = "empty", timeoutTicks = 20)
	public static void aStopDropsLateHits(GameTestHelper helper) {
		Player player = attacking(helper, "hits_crit");
		Zombie target = zombie(helper, 2.5, 3.5);
		helper.runAfterDelay(4, () -> {
			PlayerAttacks.tick(player);
			helper.assertFalse(PlayerAttacks.playing(player, null), "hits_crit still runs");
			PlayerAttacks.stop(player);
			report(player, "hits.crit", target);
			helper.assertValueEqual(target.getMaxHealth(), target.getHealth(), "health after a late hit and a stop");
			done(helper, player);
		});
	}

	// dash waits for the sprint
	@GameTest(template = "empty")
	public static void aStopRefusesAWaitingRequest(GameTestHelper helper) {
		ServerPlayer player = AttackFileTests.player(helper);
		AttackFileTests.request(player, "dash", 1);
		helper.assertValueEqual(List.of(), AttackFileTests.refused(player), "refused before the stop");
		PlayerAttacks.stop(player);
		player.setSprinting(true);
		AttackFileTests.steps(helper, player, Map.of(3, () -> {
			helper.assertValueEqual("[]", AttackFileTests.playing(player), "playing after the stop");
			helper.assertValueEqual(List.of(1), AttackFileTests.refused(player), "refused by the stop");
		}));
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void aRefusedClickKeepsLateHits(GameTestHelper helper) {
		Player player = attacking(helper, "hits_crit");
		Zombie target = zombie(helper, 2.5, 3.5);
		helper.runAfterDelay(4, () -> {
			PlayerAttacks.tick(player);
			helper.assertFalse(PlayerAttacks.playing(player, null), "hits_crit still runs");
			// slash_1 needs a blaze rod
			PlayerAttacks.request(player, id("slash_1"), 1, 0, 1);
			helper.assertFalse(PlayerAttacks.playing(player, null), "slash_1 started with a sword");
			report(player, "hits.crit", target);
			helper.assertTrue(target.getHealth() < target.getMaxHealth(), "the late hit got dropped");
			done(helper, player);
		});
	}

	// grab does 0 damage with 20 ticks hitstun and carries, spawn protection ends at 60 ticks
	@GameTest(template = "empty", timeoutTicks = 100)
	public static void harmlessGrabsLand(GameTestHelper helper) {
		ServerPlayer grabbed = helper.makeMockServerPlayerInLevel();
		grabbed.setGameMode(GameType.SURVIVAL);
		grabbed.moveTo(helper.absoluteVec(new Vec3(3.5, 0, 3.5)), 0, 0);
		ChannelAttributes.getOrCreateCommonChannels(grabbed.connection.getConnection(), ConnectionProtocol.PLAY).add(StunPayload.TYPE.id());
		helper.runAfterDelay(65, () -> {
			Player player = attacking(helper, "hits_grab");
			Vec3 ground = player.position();
			Zombie zombie = zombie(helper, 2.5, 3.5);
			boolean pvp = helper.getLevel().getServer().isPvpAllowed();
			helper.getLevel().getServer().setPvpAllowed(true);
			report(player, "hits.grab", zombie, grabbed);
			helper.getLevel().getServer().setPvpAllowed(pvp);
			for (LivingEntity target : List.of(zombie, grabbed)) {
				helper.assertValueEqual(target.getMaxHealth(), target.getHealth(), "health after a 0 damage grab");
				helper.assertTrue(Hits.stunned(target), "0 damage hit didn't stun " + target.getName().getString());
			}
			player.setPos(ground.add(0, 2, 0));
			helper.runAfterDelay(1, () -> {
				helper.assertTrue(zombie.getY() > ground.y + 0.5, "0 damage grab didn't carry");
				PlayerAttacks.forget(grabbed);
				Animator.forget(grabbed);
				helper.getLevel().getServer().getPlayerList().remove(grabbed);
				done(helper, player);
			});
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void carryLeavesWhatCantBePushed(GameTestHelper helper) {
		Player player = attacking(helper, "hits_grab");
		Vec3 ground = player.position();
		Bat bat = helper.spawnWithNoFreeWill(EntityType.BAT, new Vec3(2.5, 0, 3.5));
		// bats fly off otherwise
		bat.setNoAi(true);
		double height = bat.getY();
		report(player, "hits.grab", bat);
		helper.assertTrue(Hits.stunned(bat), "grab didn't hit");
		player.setPos(ground.add(0, 2, 0));
		helper.runAfterDelay(1, () -> {
			helper.assertValueEqual(height, bat.getY(), "height after the grab");
			Zombie zombie = zombie(helper, 3.5, 3.5);
			helper.assertTrue(Carry.canCarry(zombie), "zombie can't be carried");
			Behavior.PUSHABLE.set(zombie, false);
			helper.assertFalse(Carry.canCarry(zombie), "a script's pushable false didn't stop the carry");
			done(helper, player);
		});
	}

	// own batch, the dragon is wider than the plot and a passing neighbor discards everything touching its plot
	@GameTest(template = "empty", batch = "ucm_dragon", timeoutTicks = 20)
	public static void movesHitTheDragon(GameTestHelper helper) {
		Player player = attacking(helper, "hits_crit");
		// clicks with a blaze rod start slash_1
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BLAZE_ROD));
		EnderDragon dragon = helper.spawnWithNoFreeWill(EntityType.ENDER_DRAGON, new Vec3(2.5, 0, 12));
		helper.assertTrue(NeoForge.EVENT_BUS.post(new AttackEntityEvent(player, dragon.getSubEntities()[0])).isCanceled(), "clicking a dragon part didn't go to the move");
		helper.runAfterDelay(1, () -> {
			report(player, "hits.crit", dragon);
			helper.assertTrue(dragon.getHealth() < dragon.getMaxHealth(), "move didn't hit the dragon");
			dragon.discard();
			done(helper, player);
		});
	}

	@GameTest(template = "empty")
	public static void bladeReach(GameTestHelper helper) {
		Moves moves = Scripts.current().moves();
		Move.Hit hit = row("hits.cut");
		Player player = helper.makeMockPlayer(GameType.CREATIVE);
		player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE).addTransientModifier(new AttributeModifier(ResourceLocation.withDefaultNamespace("creative_mode_entity_range"), 2, AttributeModifier.Operation.ADD_VALUE));
		helper.assertValueEqual(3F, Hits.reach(player, null, hit), "reach in creative");
		helper.assertValueEqual(3F, Hits.reach(player, moves.weapon(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY), hit), "reach of a weapon that doesn't say");
		helper.assertValueEqual(4.5F, Hits.reach(player, moves.weapon(new ItemStack(Items.TRIDENT), ItemStack.EMPTY), hit), "trident reach");
		helper.assertValueEqual(3F, Hits.reach(player, moves.weapon(new ItemStack(Items.TRIDENT), ItemStack.EMPTY), row("hits.slash")), "hit with its own range");
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void wallBlocksHits(GameTestHelper helper) {
		for (int x = 1; x <= 3; x++) {
			helper.setBlock(x, 0, 2, Blocks.STONE);
			helper.setBlock(x, 1, 2, Blocks.STONE);
		}
		Player player = attacking(helper, "hits_slash");
		Zombie behind = zombie(helper, 2.5, 3.5);
		helper.runAfterDelay(1, () -> {
			report(player, "hits.slash", behind);
			helper.assertValueEqual(behind.getMaxHealth(), behind.getHealth(), "hit through a wall");
			done(helper, player);
		});
	}

	@GameTest(template = "empty")
	public static void weaponSkipsVanillaAttacks(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		Zombie zombie = zombie(helper, 2.5, 2.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BLAZE_ROD));
		player.attack(zombie);
		helper.assertValueEqual(zombie.getMaxHealth(), zombie.getHealth(), "vanilla attack with a weapon");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		player.attack(zombie);
		helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "stick attack didn't hurt");
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void throwingHitCleansUp(GameTestHelper helper) {
		Player player = attacking(helper, "hits_slash");
		Zombie first = zombie(helper, 2.5, 3.5);
		Zombie second = zombie(helper, 1.5, 3.0);
		helper.runAfterDelay(1, () -> {
			throwOn = first;
			boolean thrown = false;
			try {
				report(player, "hits.slash", first);
			} catch (IllegalStateException e) {
				thrown = true;
			} finally {
				throwOn = null;
			}
			helper.assertTrue(thrown, "listener didn't throw");
			helper.assertFalse(Hits.attacking(), "hit state leaked");
			helper.assertFalse(player.getAttribute(Attributes.ATTACK_DAMAGE).hasModifier(Constants.id("move_damage")), "damage modifier leaked");
			helper.assertTrue(player.getAttackStrengthScale(0) < 1, "full strength leaked");
			report(player, "hits.slash", second);
			helper.assertTrue(second.getHealth() < second.getMaxHealth(), "later hit didn't land");
			helper.assertTrue(Hits.stunned(second), "later hit didn't stun");
			done(helper, player);
		});
	}

	@GameTest(template = "empty")
	public static void weaponPunchesDecorations(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BLAZE_ROD));
		ItemFrame frame = new ItemFrame(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), Direction.NORTH);
		Vec3 at = helper.absoluteVec(new Vec3(2.5, 0, 2.5));
		ArmorStand stand = new ArmorStand(helper.getLevel(), at.x, at.y, at.z);
		helper.assertFalse(NeoForge.EVENT_BUS.post(new AttackEntityEvent(player, frame)).isCanceled(), "item frame attack canceled");
		helper.assertFalse(NeoForge.EVENT_BUS.post(new AttackEntityEvent(player, stand)).isCanceled(), "armor stand attack canceled");
		helper.succeed();
	}

	// hits.turret turns a thin box from left to right over 40 ticks
	@GameTest(template = "empty", timeoutTicks = 60)
	public static void keyedHitsFollowTheTime(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(4.5, 0, 2.5)), 0, 0);
		Zombie left = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(7.5, 0, 2.5)), right = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(1.5, 0, 2.5));
		float full = left.getHealth();
		helper.assertTrue(PlayerAttacks.play(player, Scripts.current().attacks().attack(id("hits_turret")), false), "attack didn't start");
		report(player, "hits.turret", left, right);
		helper.assertTrue(left.getHealth() < full, "left one missed at the start");
		helper.assertValueEqual(full, right.getHealth(), "health on the right at the start");
		helper.runAfterDelay(39, () -> {
			float hurt = left.getHealth();
			report(player, "hits.turret", left, right);
			helper.assertTrue(right.getHealth() < full, "right one missed at the end");
			helper.assertValueEqual(hurt, left.getHealth(), "health on the left at the end");
			done(helper, player);
		});
	}

	// hits.crit is a 3 block sphere. they move 3 to 7 blocks away, the 6 tick lookback reaches 4 at best
	@GameTest(template = "empty", timeoutTicks = 20)
	public static void pingLooksBack(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(helper.absoluteVec(new Vec3(0.5, 0, 1.5)), 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		ChannelAttributes.getOrCreateCommonChannels(player.connection.getConnection(), ConnectionProtocol.PLAY).addAll(List.of(AttackPlayPayload.TYPE.id(), AttackLandedPayload.TYPE.id()));
		Zombie zombie = zombie(helper, 3.5, 1.5);
		zombie.setNoAi(true);
		for (int i = 1; i <= 8; i++) {
			Vec3 spot = helper.absoluteVec(new Vec3(3.5 + i * 0.5, 0, 1.5));
			helper.runAfterDelay(i + 2, () -> zombie.setPos(spot));
		}
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(PlayerAttacks.play(player, Scripts.current().attacks().attack(id("hits_crit")), false), "attack didn't start");
			report(player, "hits.crit", zombie);
			helper.assertTrue(lost(zombie) == 0, "hit without any ping");
			ObfuscationReflectionHelper.setPrivateValue(ServerCommonPacketListenerImpl.class, player.connection, 200, "latency");
			report(player, "hits.crit", zombie);
			helper.assertTrue(lost(zombie) > 0, "200 ms didn't look back far enough");
			helper.getLevel().getServer().getPlayerList().remove(player);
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
		List<LivingEntity> targets = Hits.targets(player, row("hits.slash").path(0, 1));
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
