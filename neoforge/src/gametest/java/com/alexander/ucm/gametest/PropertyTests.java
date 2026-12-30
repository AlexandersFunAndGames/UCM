package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerLookAtPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class PropertyTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Object call(GameTestHelper helper, Scripts scripts, String function, Object... args) {
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		ScriptFunction fn = scripts.function(id(function));
		helper.assertTrue(fn != null, function + " didn't load");
		return fn.invoke(new Ctx(0, 100_000), args);
	}

	@GameTest(template = "empty")
	public static void noAiOnMob(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(id("functions/freeze"), JsonParser.parseString("""
			{"params": {"e": "entity"}, "body": [{"type": "set", "property": "no_ai", "of": {"type": "as_mob", "entity": "$e"},
				"value": true}]}""")), Side.SERVER, helper.getLevel().registryAccess());
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		helper.assertFalse(zombie.isNoAi(), "zombie starts without AI");
		call(helper, scripts, "freeze", zombie);
		helper.assertTrue(zombie.isNoAi(), "no_ai didn't stick");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void reachOfTheMainHand(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(id("functions/reach"), JsonParser.parseString("""
			{"params": {"e": "living"}, "returns": "number", "value": {"type": "get", "property": "reach", "of": "$e"}}""")),
			Side.SERVER, helper.getLevel().registryAccess());
		Player player = helper.makeMockPlayer(GameType.CREATIVE);
		player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE).addTransientModifier(
			new AttributeModifier(ResourceLocation.withDefaultNamespace("creative_mode_entity_range"),
				2, AttributeModifier.Operation.ADD_VALUE));
		player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
		helper.assertValueEqual(4.5, call(helper, scripts, "reach", player), "weapon file reach");
		player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STICK));
		helper.assertValueEqual(3.0, call(helper, scripts, "reach", player), "interaction range");
		helper.assertValueEqual(3.0, call(helper, scripts, "reach", helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 2, 1)), "a mob");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void movementFollowsTheLook(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(id("functions/forward"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "returns": "number", "value": {"type": "get", "property": "forward_speed", "of": "$e"}}"""),
			id("functions/sideways"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "returns": "number", "value": {"type": "get", "property": "sideways_speed", "of": "$e"}}""")),
			Side.SERVER, helper.getLevel().registryAccess());
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		zombie.setYHeadRot(0);
		zombie.setDeltaMovement(0, 0, 0.2);
		helper.assertTrue((double) call(helper, scripts, "forward", zombie) > 0.19, "forward");
		helper.assertTrue(Math.abs((double) call(helper, scripts, "sideways", zombie)) < 0.001, "not sideways");
		// facing south, west is on the right
		zombie.setDeltaMovement(-0.2, 0, 0);
		helper.assertTrue((double) call(helper, scripts, "sideways", zombie) > 0.19, "right");
		helper.succeed();
	}

	// a position packet would hold the player until the client confirms it
	@GameTest(template = "empty")
	public static void turningAPlayerKeepsMotion(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(id("functions/turn"), JsonParser.parseString("""
			{"params": {"e": "entity"}, "body": [{"type": "set", "property": "yaw", "of": "$e", "value": 90},
				{"type": "set", "property": "pitch", "of": "$e", "value": 30}]}""")), Side.SERVER, helper.getLevel().registryAccess());
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
		channel.flushOutbound();
		channel.outboundMessages().clear();
		call(helper, scripts, "turn", player);
		channel.flushOutbound();
		long looks = channel.outboundMessages().stream().filter(ClientboundPlayerLookAtPacket.class::isInstance).count();
		long moves = channel.outboundMessages().stream().filter(ClientboundPlayerPositionPacket.class::isInstance).count();
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.assertValueEqual(2L, looks, "look packets");
		helper.assertValueEqual(0L, moves, "position packets");
		helper.assertTrue(Math.abs(player.getYRot() - 90) < 0.1f, "yaw " + player.getYRot());
		helper.assertTrue(Math.abs(player.getXRot() - 30) < 0.1f, "pitch " + player.getXRot());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void propertyRoundTrip(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("functions/name"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "body": [{"type": "set", "property": "custom_name", "of": "$e", "value": "Bob"}]}"""),
			id("functions/read_name"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "returns": "text", "result": {"type": "get", "property": "custom_name", "of": "$e"}}"""),
			id("functions/air"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "body": [{"type": "set", "property": "air", "of": "$e", "value": 123}]}"""),
			id("functions/read_air"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "returns": "number", "result": {"type": "get", "property": "air", "of": "$e"}}"""),
			id("functions/target"), JsonParser.parseString("""
				{"params": {"m": "mob", "t": "living"}, "body": [{"type": "set", "property": "target", "of": "$m", "value": "$t"}]}"""),
			id("functions/persist"), JsonParser.parseString("""
				{"params": {"m": "mob", "v": "boolean"}, "body": [{"type": "set", "property": "persistent", "of": "$m", "value": "$v"}]}"""),
			id("functions/food"), JsonParser.parseString("""
				{"params": {"p": "player"}, "body": [{"type": "set", "property": "food", "of": "$p", "value": 7}]}"""),
			id("functions/read_food"), JsonParser.parseString("""
				{"params": {"p": "player"}, "returns": "number", "result": {"type": "get", "property": "food", "of": "$p"}}""")
		), Side.SERVER, helper.getLevel().registryAccess());
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 1, 1);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();

		helper.assertTrue(call(helper, scripts, "read_name", pig) == null, "pig has a custom name before it's set");
		call(helper, scripts, "name", pig);
		helper.assertValueEqual(Component.literal("Bob"), pig.getCustomName(), "custom name on the pig");
		helper.assertValueEqual(Component.literal("Bob"), call(helper, scripts, "read_name", pig), "custom name read back");

		call(helper, scripts, "air", pig);
		helper.assertValueEqual(123, pig.getAirSupply(), "air on the pig");
		helper.assertValueEqual(123.0, call(helper, scripts, "read_air", pig), "air read back");

		call(helper, scripts, "target", zombie, pig);
		helper.assertTrue(zombie.getTarget() == pig, "zombie target");

		call(helper, scripts, "persist", zombie, true);
		helper.assertTrue(zombie.isPersistenceRequired(), "persistent true");
		call(helper, scripts, "persist", zombie, false);
		helper.assertFalse(zombie.isPersistenceRequired(), "persistent false");

		call(helper, scripts, "food", player);
		helper.assertValueEqual(7, player.getFoodData().getFoodLevel(), "player food");
		helper.assertValueEqual(7.0, call(helper, scripts, "read_food", player), "player food read back");
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}
}
