package com.alexander.ucm.gametest;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Carry;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.PlayerMoves;
import com.alexander.ucm.neoforge.MoveLandedPayload;
import com.alexander.ucm.neoforge.MovePlayPayload;
import com.alexander.ucm.neoforge.StunPayload;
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
		return Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "slash")).phases().get(1).hits().getFirst();
	}

	private static Player swinging(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(2.9);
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
			helper.assertTrue(!swing.hits().isEmpty(), "not in the hit phase");
			float expected = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * swing.hits().getFirst().damage();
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

	@GameTest(template = "empty", timeoutTicks = 100)
	public static void interruptCutsAPlayersWindup(GameTestHelper helper) {
		Player attacker = helper.makeMockPlayer(GameType.SURVIVAL);
		ServerPlayer winding = helper.makeMockServerPlayerInLevel();
		winding.setGameMode(GameType.SURVIVAL);
		winding.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		winding.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(0.5);
		winding.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		ChannelAttributes.getOrCreateCommonChannels(winding.connection.getConnection(), ConnectionProtocol.PLAY).addAll(List.of(MovePlayPayload.TYPE.id(), StunPayload.TYPE.id()));
		Player swinging = swinging(helper);
		Move.Hit hit = Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "stagger")).phases().get(1).hits().getFirst();
		helper.runAfterDelay(65, () -> {
			helper.assertTrue(PlayerMoves.start(winding, Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "slash")), 0, 1, 0), "move didn't start");
			toSwing(swinging);
			helper.assertTrue(PlayerMoves.winding(winding) && !PlayerMoves.winding(swinging), "windup check");
			float base = (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
			// the test server has pvp off
			boolean pvp = helper.getLevel().getServer().isPvpAllowed();
			helper.getLevel().getServer().setPvpAllowed(true);
			boolean hurt = Hits.attack(attacker, winding, hit, true, null);
			helper.getLevel().getServer().setPvpAllowed(pvp);
			helper.assertTrue(hurt, "interrupt hit didn't hurt");
			helper.assertTrue(Hits.attack(attacker, swinging, hit, true, null), "plain hit didn't hurt");
			helper.assertTrue(Math.abs(swinging.getMaxHealth() - swinging.getHealth() - base) < 0.01F, "plain damage " + (swinging.getMaxHealth() - swinging.getHealth()));
			helper.assertTrue(Math.abs(winding.getMaxHealth() - winding.getHealth() - base * 3) < 0.01F, "interrupt damage " + (winding.getMaxHealth() - winding.getHealth()));
			helper.assertTrue(PlayerMoves.timeline(winding) == null, "interrupted move kept running");
		});
		helper.runAfterDelay(76, () -> {
			helper.assertTrue(Hits.stunned(winding), "interrupt stun ended with the hit's own");
			helper.assertFalse(Hits.stunned(swinging), "plain stun lasted past the hit's own");
			for (Player player : List.of(winding, swinging)) PlayerMoves.forget(player);
			helper.getLevel().getServer().getPlayerList().remove(winding);
			helper.succeed();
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
	public static void fallingCritCanBeTurnedOff(GameTestHelper helper) {
		Player never = striker(helper, "crit_never");
		Player vanilla = striker(helper, "crit_vanilla");
		Zombie spared = zombie(helper, 2.5, 3.5);
		Zombie target = zombie(helper, 3.0, 3.0);
		helper.runAfterDelay(1, () -> {
			for (Player player : List.of(never, vanilla)) {
				player.setOnGround(false);
				player.fallDistance = 1;
			}
			float damage = (float) never.getAttributeValue(Attributes.ATTACK_DAMAGE);
			PlayerMoves.hit(never, -1, 0, List.of(spared.getId()));
			PlayerMoves.hit(vanilla, -1, 0, List.of(target.getId()));
			helper.assertTrue(Math.abs(spared.getMaxHealth() - spared.getHealth() - damage) < 0.01F, "crit false did " + (spared.getMaxHealth() - spared.getHealth()));
			helper.assertTrue(Math.abs(target.getMaxHealth() - target.getHealth() - damage * 1.5F) < 0.01F, "no crit did " + (target.getMaxHealth() - target.getHealth()));
			PlayerMoves.forget(never);
			done(helper, vanilla);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void bladeHitsTheFirstTargetHarder(GameTestHelper helper) {
		Move cut = Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "cut"));
		helper.assertTrue(cut != null, "cut didn't load: " + Scripts.current().errors());
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(4.5, 0, 1.5)), 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		for (int y = 0; y < 2; y++) helper.setBlock(3, y, 2, Blocks.STONE);
		Zombie walled = zombie(helper, 2.5, 3.5), far = zombie(helper, 4.5, 6.5), first = zombie(helper, 4.5, 3.5), second = zombie(helper, 5.5, 3.5);
		helper.runAfterDelay(1, () -> {
			helper.assertTrue(PlayerMoves.play(player, cut), "cut didn't start");
			float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			PlayerMoves.hit(player, -1, 0, List.of(walled.getId(), far.getId(), first.getId(), second.getId()));
			helper.assertValueEqual(walled.getMaxHealth(), walled.getHealth(), "health behind the wall");
			helper.assertValueEqual(far.getMaxHealth(), far.getHealth(), "health past the reach");
			helper.assertTrue(Math.abs(first.getMaxHealth() - first.getHealth() - damage) < 0.01F, "first took " + (first.getMaxHealth() - first.getHealth()) + ", not " + damage);
			helper.assertTrue(Math.abs(second.getMaxHealth() - second.getHealth() - damage / 2) < 0.01F, "second took " + (second.getMaxHealth() - second.getHealth()) + ", not " + damage / 2);
			done(helper, player);
		});
	}

	private static Player striker(GameTestHelper helper, String move) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		Move played = Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", move));
		helper.assertTrue(played != null, move + " didn't load: " + Scripts.current().errors());
		helper.assertTrue(PlayerMoves.play(player, played), move + " didn't start");
		return player;
	}

	private static float lost(LivingEntity entity) {
		return entity.getMaxHealth() - entity.getHealth();
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void firstHitboxThatTouchesLands(GameTestHelper helper) {
		Player player = striker(helper, "crate");
		Zombie middle = zombie(helper, 2.5, 3.0), side = zombie(helper, 3.5, 3.0);
		helper.runAfterDelay(1, () -> {
			float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			PlayerMoves.hit(player, -1, 0, List.of(middle.getId(), side.getId()));
			PlayerMoves.tick(player);
			PlayerMoves.hit(player, -1, 0, List.of(middle.getId(), side.getId()));
			helper.assertTrue(Math.abs(lost(middle) - damage * 2) < 0.01F, "middle took " + lost(middle) + ", not " + damage * 2);
			helper.assertTrue(Math.abs(lost(side) - damage / 2) < 0.01F, "side took " + lost(side) + ", not " + damage / 2);
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void hitboxesWaitForTheirStart(GameTestHelper helper) {
		Player player = striker(helper, "timed");
		Zombie zombie = zombie(helper, 2.5, 3.0);
		helper.runAfterDelay(1, () -> {
			float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			PlayerMoves.hit(player, -1, 0, List.of(zombie.getId()));
			helper.assertTrue(lost(zombie) == 0, "took " + lost(zombie) + " before the hitbox was out");
			for (int i = 0; i < 10; i++) PlayerMoves.tick(player);
			PlayerMoves.hit(player, -1, 0, List.of(zombie.getId()));
			helper.assertTrue(Math.abs(lost(zombie) - damage * 2) < 0.01F, "took " + lost(zombie) + " once out, not " + damage * 2);
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void bladeHitboxesSplitTheReach(GameTestHelper helper) {
		Player player = striker(helper, "edge");
		Zombie near = zombie(helper, 2.5, 2.5), tip = zombie(helper, 2.5, 4.2);
		helper.runAfterDelay(1, () -> {
			float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			PlayerMoves.hit(player, -1, 0, List.of(near.getId(), tip.getId()));
			helper.assertTrue(Math.abs(lost(near) - damage / 2) < 0.01F, "near took " + lost(near) + ", not " + damage / 2);
			helper.assertTrue(Math.abs(lost(tip) - damage * 2) < 0.01F, "tip took " + lost(tip) + ", not " + damage * 2);
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void bladeSlackOnlyWhenNothingTouches(GameTestHelper helper) {
		Player tip = striker(helper, "tip");
		Zombie first = zombie(helper, 2.5, 3.95);
		helper.runAfterDelay(1, () -> {
			float damage = (float) tip.getAttributeValue(Attributes.ATTACK_DAMAGE);
			PlayerMoves.hit(tip, -1, 0, List.of(first.getId()));
			helper.assertTrue(Math.abs(lost(first) - damage * 2) < 0.01F, "alone the tip took " + lost(first) + ", not " + damage * 2);
			first.discard();
			PlayerMoves.forget(tip);
			Animator.forget(tip);
			Player edge = striker(helper, "edge");
			Zombie other = zombie(helper, 2.5, 3.95);
			helper.runAfterDelay(1, () -> {
				PlayerMoves.hit(edge, -1, 0, List.of(other.getId()));
				helper.assertTrue(Math.abs(lost(other) - damage / 2) < 0.01F, "the hilt part should win, took " + lost(other) + ", not " + damage / 2);
				done(helper, edge);
			});
		});
	}

	@GameTest(template = "empty", timeoutTicks = 30)
	public static void launchTakesThemAlong(GameTestHelper helper) {
		Move launch = Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "launch"));
		helper.assertTrue(launch != null, "launch didn't load: " + Scripts.current().errors());
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		Vec3 ground = helper.absoluteVec(new Vec3(4.5, 0, 2.5));
		player.moveTo(ground.x, ground.y, ground.z, 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		Zombie target = zombie(helper, 4.5, 4.5);
		Pig heavy = helper.spawn(EntityType.PIG, new Vec3(2.5, 0, 2.5));
		heavy.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
		float[] health = new float[1];
		helper.runAfterDelay(1, () -> {
			helper.assertTrue(PlayerMoves.play(player, launch), "launch didn't start");
			player.setOnGround(true);
			PlayerMoves.hit(player, -1, 0, List.of(target.getId(), heavy.getId()));
			health[0] = target.getHealth();
			helper.assertTrue(health[0] < target.getMaxHealth() && heavy.getHealth() < heavy.getMaxHealth(), "launch didn't hurt");
		});
		for (int tick = 2; tick <= 9; tick++) {
			double height = Math.min(tick - 1, 9 - tick);
			helper.runAfterDelay(tick, () -> {
				player.setPos(ground.add(0, height, 0));
				PlayerMoves.tick(player);
				if (height < 4) return;
				helper.assertTrue(Math.abs(target.getY() - player.getY()) < 0.3, "target at " + (target.getY() - ground.y) + ", player at " + (player.getY() - ground.y));
				helper.assertTrue(Hits.stunned(target), "held target isn't stunned");
				helper.assertTrue(heavy.getY() - ground.y < 0.5, "heavy one went along");
				PlayerMoves.hit(player, -1, 0, List.of(target.getId()));
				helper.assertValueEqual(health[0], target.getHealth(), "health after a second hit on the way up");
			});
		}
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(target.getY() - ground.y < 0.3 && target.getHealth() == health[0], "target came down at " + (target.getY() - ground.y) + " with " + target.getHealth());
			helper.assertValueEqual("slam", PlayerMoves.timeline(player).phase().name(), "phase before landing");
			PlayerMoves.land(player, -1, 1);
			PlayerMoves.hit(player, -1, 2, List.of(target.getId()));
			helper.assertTrue(target.getHealth() < health[0], "impact didn't hurt");
			PlayerMoves.tick(player);
			helper.assertValueEqual("impact", PlayerMoves.timeline(player).phase().name(), "phase after landing");
			player.setPos(ground.add(0, 5, 0));
			PlayerMoves.tick(player);
		});
		helper.runAfterDelay(12, () -> {
			helper.assertTrue(target.getY() - ground.y < 2, "still held after the impact");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void letGoWhenCutOff(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		Vec3 ground = helper.absoluteVec(new Vec3(4.5, 0, 2.5));
		player.moveTo(ground.x, ground.y, ground.z, 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		Zombie target = zombie(helper, 4.5, 4.5);
		helper.runAfterDelay(1, () -> {
			PlayerMoves.play(player, Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "launch")));
			PlayerMoves.hit(player, -1, 0, List.of(target.getId()));
		});
		helper.runAfterDelay(2, () -> {
			player.setPos(ground.add(0, 2, 0));
			PlayerMoves.tick(player);
			helper.assertTrue(target.getY() > ground.y + 0.5, "not held");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
			PlayerMoves.tick(player);
			player.setPos(ground.add(0, 8, 0));
			PlayerMoves.tick(player);
			helper.assertTrue(target.getY() < ground.y + 3, "still held after a weapon swap");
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
			PlayerMoves.play(player, Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "launch")));
			PlayerMoves.hit(player, -1, 0, List.of(target.getId()));
		});
		helper.runAfterDelay(2, () -> {
			player.setPos(ground.add(0, 200, 0));
			PlayerMoves.tick(player);
			player.setPos(ground.add(0, 1, 0));
			PlayerMoves.tick(player);
			helper.assertTrue(target.position().distanceTo(helper.absoluteVec(new Vec3(4.5, 0, 4.5))) < 1.5, "went along to " + target.position().subtract(ground));
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void slamsLandSoftly(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		PlayerMoves.play(player, Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "jab")));
		player.causeFallDamage(8, 1, player.damageSources().fall());
		helper.assertTrue(player.getHealth() < player.getMaxHealth(), "jab stopped fall damage");
		PlayerMoves.forget(player);
		player.setHealth(player.getMaxHealth());
		player.invulnerableTime = 0;
		PlayerMoves.play(player, Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "launch")));
		player.causeFallDamage(8, 1, player.damageSources().fall());
		helper.assertTrue(player.getHealth() < player.getMaxHealth(), "fall before the slam was soft");
		player.setHealth(player.getMaxHealth());
		player.invulnerableTime = 0;
		helper.runAfterDelay(1, () -> {
			for (int i = 0; i < 4; i++) PlayerMoves.tick(player);
			helper.assertValueEqual("slam", PlayerMoves.timeline(player).phase().name(), "phase");
			player.causeFallDamage(8, 1, player.damageSources().fall());
			helper.assertValueEqual(player.getMaxHealth(), player.getHealth(), "health after a slam");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 100)
	public static void harmlessGrabsLand(GameTestHelper helper) {
		ServerPlayer grabbed = helper.makeMockServerPlayerInLevel();
		grabbed.setGameMode(GameType.SURVIVAL);
		grabbed.moveTo(helper.absoluteVec(new Vec3(3.5, 0, 3.5)), 0, 0);
		ChannelAttributes.getOrCreateCommonChannels(grabbed.connection.getConnection(), ConnectionProtocol.PLAY).add(StunPayload.TYPE.id());
		helper.runAfterDelay(65, () -> {
			Player player = striker(helper, "grab");
			Vec3 ground = player.position();
			Zombie zombie = zombie(helper, 2.5, 3.5);
			boolean pvp = helper.getLevel().getServer().isPvpAllowed();
			helper.getLevel().getServer().setPvpAllowed(true);
			PlayerMoves.hit(player, -1, 0, List.of(zombie.getId(), grabbed.getId()));
			helper.getLevel().getServer().setPvpAllowed(pvp);
			for (LivingEntity target : List.of(zombie, grabbed)) {
				helper.assertValueEqual(target.getMaxHealth(), target.getHealth(), "health after a 0 damage grab");
				helper.assertTrue(Hits.stunned(target), "0 damage hit didn't stun " + target.getName().getString());
			}
			player.setPos(ground.add(0, 2, 0));
			PlayerMoves.tick(player);
			helper.assertTrue(zombie.getY() > ground.y + 0.5, "0 damage grab didn't carry");
			PlayerMoves.forget(grabbed);
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void carryLeavesWhatCantBePushed(GameTestHelper helper) {
		Player player = striker(helper, "grab");
		Vec3 ground = player.position();
		Bat bat = helper.spawnWithNoFreeWill(EntityType.BAT, new Vec3(2.5, 0, 3.5));
		double height = bat.getY();
		PlayerMoves.hit(player, -1, 0, List.of(bat.getId()));
		helper.assertTrue(Hits.stunned(bat), "grab didn't hit");
		player.setPos(ground.add(0, 2, 0));
		PlayerMoves.tick(player);
		helper.assertValueEqual(height, bat.getY(), "height after the grab");
		Zombie zombie = zombie(helper, 3.5, 3.5);
		helper.assertTrue(Carry.canCarry(zombie), "zombie can't be carried");
		Behavior.PUSHABLE.set(zombie, false);
		helper.assertFalse(Carry.canCarry(zombie), "a script's pushable false didn't stop the carry");
		done(helper, player);
	}

	@GameTest(template = "empty", batch = "ucm_dragon", timeoutTicks = 20)
	public static void movesHitTheDragon(GameTestHelper helper) {
		Player player = striker(helper, "jab");
		EnderDragon dragon = helper.spawnWithNoFreeWill(EntityType.ENDER_DRAGON, new Vec3(2.5, 0, 12));
		helper.assertTrue(NeoForge.EVENT_BUS.post(new AttackEntityEvent(player, dragon.getSubEntities()[0])).isCanceled(), "clicking a dragon part didn't go to the move");
		helper.runAfterDelay(1, () -> {
			PlayerMoves.hit(player, -1, 0, List.of(dragon.getId()));
			helper.assertTrue(dragon.getHealth() < dragon.getMaxHealth(), "move didn't hit the dragon");
			dragon.discard();
			done(helper, player);
		});
	}

	@GameTest(template = "empty")
	public static void bladeReach(GameTestHelper helper) {
		Moves moves = Scripts.current().moves();
		Move.Hit hit = moves.move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "cut")).phases().getFirst().hits().getFirst();
		Player player = helper.makeMockPlayer(GameType.CREATIVE);
		player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE).addTransientModifier(new AttributeModifier(ResourceLocation.withDefaultNamespace("creative_mode_entity_range"), 2, AttributeModifier.Operation.ADD_VALUE));
		helper.assertValueEqual(3F, Hits.reach(player, null, hit), "reach in creative");
		helper.assertValueEqual(3F, Hits.reach(player, moves.weapon(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY), hit), "reach of a weapon that doesn't say");
		helper.assertValueEqual(4.5F, Hits.reach(player, moves.weapon(new ItemStack(Items.TRIDENT), ItemStack.EMPTY), hit), "trident reach");
		helper.assertValueEqual(3F, Hits.reach(player, moves.weapon(new ItemStack(Items.TRIDENT), ItemStack.EMPTY), slash()), "hit with its own range");
		helper.succeed();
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

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void pingLooksBack(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(helper.absoluteVec(new Vec3(0.5, 0, 1.5)), 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		ChannelAttributes.getOrCreateCommonChannels(player.connection.getConnection(), ConnectionProtocol.PLAY).addAll(List.of(MovePlayPayload.TYPE.id(), MoveLandedPayload.TYPE.id()));
		Zombie zombie = zombie(helper, 3.5, 1.5);
		zombie.setNoAi(true);
		for (int i = 1; i <= 8; i++) {
			Vec3 spot = helper.absoluteVec(new Vec3(3.5 + i * 0.5, 0, 1.5));
			helper.runAfterDelay(i + 2, () -> zombie.setPos(spot));
		}
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(PlayerMoves.play(player, Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", "jab"))), "jab didn't start");
			PlayerMoves.hit(player, -1, 0, List.of(zombie.getId()));
			helper.assertTrue(lost(zombie) == 0, "hit without any ping");
			ObfuscationReflectionHelper.setPrivateValue(ServerCommonPacketListenerImpl.class, player.connection, 200, "latency");
			PlayerMoves.hit(player, -1, 0, List.of(zombie.getId()));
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
