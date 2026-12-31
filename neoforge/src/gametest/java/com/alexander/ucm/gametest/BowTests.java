package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.Reader;
import java.util.List;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class BowTests {
	private static String example(GameTestHelper helper, String name) {
		ResourceLocation file = ResourceLocation.fromNamespaceAndPath("ucmgametest", "charge_shot/" + name + ".json");
		try (Reader reader = helper.getLevel().getServer().getResourceManager().openAsReader(file)) {
			StringBuilder json = new StringBuilder();
			for (int c = reader.read(); c >= 0; c = reader.read()) json.append((char) c);
			return json.toString();
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	private static ServerPlayer archer(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		Vec3 pos = helper.absoluteVec(new Vec3(0.5, 2, 0.5));
		player.moveTo(pos.x, pos.y, pos.z, 0, 0);
		player.getAbilities().instabuild = false;
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
		player.getInventory().setItem(9, new ItemStack(Items.ARROW, 8));
		return player;
	}

	private static void draw(ServerPlayer player, int ticks) {
		player.startUsingItem(InteractionHand.MAIN_HAND);
		for (int i = 0; i < ticks; i++) player.doTick();
		player.releaseUsingItem();
	}

	private static List<AbstractArrow> arrows(GameTestHelper helper, ServerPlayer player) {
		return helper.getLevel().getEntitiesOfClass(AbstractArrow.class, player.getBoundingBox().inflate(8), a -> a.getOwner() == player);
	}

	@GameTest(template = "empty")
	public static void chargeShot(GameTestHelper helper) {
		Scripts scripts = CombatTriggerTests.load(helper, "events/ding", example(helper, "ding"), "events/charged", example(helper, "charged"),
			"events/triple", example(helper, "triple"));
		ServerPlayer player = archer(helper);
		CombatTriggerTests.with(helper, scripts, () -> {
			draw(player, 41);
			List<AbstractArrow> shot = arrows(helper, player);
			helper.assertValueEqual(1, shot.size(), "charged arrows");
			helper.assertValueEqual(4.0, shot.get(0).getBaseDamage(), "charged damage");
			helper.assertValueEqual(2, (int) shot.get(0).getPierceLevel(), "pierce");
			helper.assertTrue(shot.get(0).getDeltaMovement().length() > 4, "charged arrow is no faster");
			helper.assertValueEqual(7, player.getInventory().countItem(Items.ARROW), "arrows left");
			shot.forEach(AbstractArrow::discard);

			player.setShiftKeyDown(true);
			draw(player, 21);
			shot = arrows(helper, player);
			helper.assertValueEqual(3, shot.size(), "triple shot arrows");
			for (AbstractArrow arrow : shot) {
				helper.assertValueEqual(2.0, arrow.getBaseDamage(), "triple damage");
				helper.assertValueEqual(AbstractArrow.Pickup.DISALLOWED, arrow.pickup, "pickup");
				// saving throws on an empty pickup stack
				arrow.saveWithoutId(new CompoundTag());
			}
			helper.assertValueEqual(7, player.getInventory().countItem(Items.ARROW), "a cancelled release used an arrow");
			shot.forEach(AbstractArrow::discard);
		});
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void shotAndHit(GameTestHelper helper) {
		Scripts scripts = CombatTriggerTests.load(helper, "events/again", """
			{"trigger": "projectile_shot", "entities": "minecraft:player", "actions": [
				{"type": "if", "condition": {"type": "is_type", "of": "$projectile", "entity_type": "minecraft:egg"}, "then": [{"type": "cancel"}]},
				{"type": "shoot", "projectile": "minecraft:snowball", "by": "$this"}]}""",
			"events/hit", """
			{"trigger": "projectile_hit", "entities": "minecraft:player", "actions": [
				{"type": "if", "condition": {"type": "exists", "value": "$target"}, "then": [
					{"type": "set", "property": "glowing", "of": "$target", "value": true},
					{"type": "cancel"}]}]}""",
			"events/strong", """
			{"trigger": "item_release", "entities": "minecraft:player", "actions": [
				{"type": "shoot", "projectile": "minecraft:arrow", "by": "$this", "damage": 7},
				{"type": "cancel"}]}""");
		ServerPlayer player = archer(helper);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(0, 1, 3));
		CombatTriggerTests.with(helper, scripts, () -> {
			draw(player, 21);
			List<AbstractArrow> shot = arrows(helper, player);
			helper.assertValueEqual(1, shot.size(), "arrows from shoot");
			helper.assertValueEqual(7.0, shot.get(0).getBaseDamage(), "damage from shoot");
			List<Snowball> snowballs = helper.getLevel().getEntitiesOfClass(Snowball.class, player.getBoundingBox().inflate(8), s -> s.getOwner() == player);
			helper.assertValueEqual(1, snowballs.size(), "shoot in projectile_shot ran it again");

			helper.assertTrue(!helper.getLevel().addFreshEntity(new ThrownEgg(helper.getLevel(), player)), "cancelled projectile joined");

			AbstractArrow arrow = shot.get(0);
			arrow.setPos(pig.position().add(0, 0.5, -1.5));
			arrow.shoot(0, 0, 1, 2, 0);
			float health = pig.getHealth();
			arrow.tick();
			helper.assertTrue(pig.isCurrentlyGlowing(), "projectile_hit got no target");
			helper.assertTrue(!arrow.isRemoved() && pig.getHealth() == health, "cancelled hit still landed");
			arrow.discard();
			snowballs.forEach(Snowball::discard);
		});
		helper.succeed();
	}
}
