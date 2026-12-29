package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.function.Consumer;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class BlockTests {
	private static final BlockPos AT = new BlockPos(1, 1, 1);

	private static Object call(GameTestHelper helper, Scripts scripts, String function, Object... args) {
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		return scripts.function(ResourceLocation.fromNamespaceAndPath("ucmgametest", function)).invoke(new Ctx(0, 100_000), args);
	}

	private static Vec3 center(GameTestHelper helper, BlockPos pos) {
		return Vec3.atCenterOf(helper.absolutePos(pos));
	}

	private static void assertError(GameTestHelper helper, String message, Runnable run) {
		try {
			run.run();
			helper.fail("no script error");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains(message), e.getMessage());
		}
	}

	@GameTest(template = "empty")
	public static void turnAStair(GameTestHelper helper) {
		String turn = """
			{"params": {"level": "level", "at": "vec3", "name": "string", "value": "string"}, "body": [{"type": "set_block", "level": "$level", "at": "$at",
				"state": {"type": "with_state", "name": "$name", "value": "$value", "state": {"type": "block_at", "level": "$level", "at": "$at"}}}]}""";
		Scripts scripts = MoveTests.load(helper, "functions/turn", turn, "functions/facing", """
			{"params": {"level": "level", "at": "vec3"}, "returns": "string",
				"value": {"type": "state_value", "name": "facing", "state": {"type": "block_at", "level": "$level", "at": "$at"}}}""",
			"functions/fresh", """
			{"returns": "string", "value": {"type": "state_value", "name": "facing", "state": {"type": "state_of", "block": "minecraft:stone"}}}""");
		helper.setBlock(AT, Blocks.OAK_STAIRS);
		Vec3 at = center(helper, AT);
		call(helper, scripts, "turn", helper.getLevel(), at, "facing", "east");
		helper.assertValueEqual(Direction.EAST, helper.getBlockState(AT).getValue(StairBlock.FACING), "stair facing");
		helper.assertValueEqual("east", call(helper, scripts, "facing", helper.getLevel(), at), "facing as text");
		helper.assertTrue(call(helper, scripts, "fresh") == null, "stone has no facing");
		assertError(helper, "it takes north, south, west, east", () -> call(helper, scripts, "turn", helper.getLevel(), at, "facing", "up"));
		assertError(helper, "it has facing, half, shape, waterlogged", () -> call(helper, scripts, "turn", helper.getLevel(), at, "lit", "true"));
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void blockStateProperties(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/describe", """
			{"params": {"state": "block_state"}, "returns": "list<any>", "value": [
				{"type": "get", "property": "block", "of": "$state"},
				{"type": "get", "property": "is_solid", "of": "$state"},
				{"type": "get", "property": "hardness", "of": "$state"}]}""");
		helper.assertValueEqual(List.of("minecraft:stone", true, 1.5), call(helper, scripts, "describe", Blocks.STONE.defaultBlockState()), "stone");
		helper.assertValueEqual(List.of("minecraft:bedrock", true, -1.0), call(helper, scripts, "describe", Blocks.BEDROCK.defaultBlockState()), "bedrock");
		helper.assertValueEqual(List.of("minecraft:air", false, 0.0), call(helper, scripts, "describe", Blocks.AIR.defaultBlockState()), "air");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void breakBlocks(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/smash", """
			{"params": {"level": "level", "at": "vec3", "drops": "boolean"}, "body": [{"type": "break_block", "level": "$level", "at": "$at", "drops": "$drops"}]}""",
			"functions/mine", """
			{"params": {"level": "level", "at": "vec3", "by": "player"}, "body": [{"type": "break_block", "level": "$level", "at": "$at", "breaker": "$by"}]}""");
		Vec3 at = center(helper, AT);
		helper.setBlock(AT, Blocks.DIRT);
		call(helper, scripts, "smash", helper.getLevel(), at, false);
		helper.assertBlockPresent(Blocks.AIR, AT);
		helper.assertTrue(helper.getEntities(EntityType.ITEM, AT, 1.5).isEmpty(), "dropped with drops off");

		helper.setBlock(AT, Blocks.DIRT);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		BlockPos absolute = helper.absolutePos(AT);
		Consumer<BlockEvent.BreakEvent> claim = event -> {
			if (event.getPos().equals(absolute)) event.setCanceled(true);
		};
		NeoForge.EVENT_BUS.addListener(BlockEvent.BreakEvent.class, claim);
		call(helper, scripts, "mine", helper.getLevel(), at, player);
		NeoForge.EVENT_BUS.unregister(claim);
		helper.assertBlockPresent(Blocks.DIRT, AT);

		call(helper, scripts, "mine", helper.getLevel(), at, player);
		helper.assertBlockPresent(Blocks.AIR, AT);
		helper.assertValueEqual(1, helper.getEntities(EntityType.ITEM, AT, 1.5).size(), "dropped items");

		helper.setBlock(AT, Blocks.STONE);
		assertError(helper, "expected a level, but the value is empty", () -> call(helper, scripts, "smash", null, at, true));
		assertError(helper, "there's no breaker", () -> call(helper, scripts, "mine", helper.getLevel(), at, null));
		helper.assertBlockPresent(Blocks.STONE, AT);
		ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
		pickaxe.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
		player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
		call(helper, scripts, "mine", helper.getLevel(), at, player);
		helper.assertItemEntityPresent(Items.STONE, AT, 1.5);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void breakingNeedsTheTool(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/mine", """
			{"params": {"level": "level", "at": "vec3", "by": "player"}, "body": [{"type": "break_block", "level": "$level", "at": "$at", "breaker": "$by"}]}""");
		Vec3 at = center(helper, AT);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.setBlock(AT, Blocks.DIAMOND_ORE);
		call(helper, scripts, "mine", helper.getLevel(), at, player);
		helper.assertBlockPresent(Blocks.AIR, AT);
		helper.assertTrue(helper.getEntities(EntityType.ITEM, AT, 1.5).isEmpty(), "bare hand got drops");

		Player creative = helper.makeMockPlayer(GameType.CREATIVE);
		creative.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		helper.setBlock(AT, Blocks.DIAMOND_ORE);
		call(helper, scripts, "mine", helper.getLevel(), at, creative);
		helper.assertTrue(helper.getEntities(EntityType.ITEM, AT, 1.5).isEmpty(), "creative got drops");

		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		helper.setBlock(AT, Blocks.DIAMOND_ORE);
		call(helper, scripts, "mine", helper.getLevel(), at, player);
		helper.assertItemEntityPresent(Items.DIAMOND, AT, 1.5);
		helper.succeed();
	}

	private static List<ClientboundBlockDestructionPacket> cracks(ServerPlayer player) {
		EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
		channel.flushOutbound();
		return channel.outboundMessages().stream().filter(ClientboundBlockDestructionPacket.class::isInstance)
			.map(ClientboundBlockDestructionPacket.class::cast).toList();
	}

	@GameTest(template = "empty")
	public static void cracksClearThemselves(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/crack", """
			{"params": {"level": "level", "at": "vec3"}, "body": [{"type": "crack_block", "level": "$level", "at": "$at", "stage": 4}]}""");
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(center(helper, AT));
		call(helper, scripts, "crack", helper.getLevel(), center(helper, AT));
		call(helper, scripts, "crack", helper.getLevel(), center(helper, AT.east()));
		List<ClientboundBlockDestructionPacket> shown = cracks(player);
		helper.assertValueEqual(2, shown.size(), "crack packets");
		helper.assertTrue(shown.get(0).getId() < 0 && shown.get(1).getId() < 0 && shown.get(0).getId() != shown.get(1).getId(), "breaker ids");
		helper.assertValueEqual(4, shown.get(0).getProgress(), "stage");
		helper.runAfterDelay(25, () -> {
			List<ClientboundBlockDestructionPacket> all = cracks(player);
			helper.assertValueEqual(4, all.size(), "crack packets after the duration");
			helper.assertValueEqual(-1, all.get(3).getProgress(), "cleared");
			player.server.getPlayerList().remove(player);
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void breakTime(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/time", """
			{"params": {"level": "level", "at": "vec3", "by": "player"}, "returns": "number",
				"value": {"type": "break_time", "level": "$level", "at": "$at", "by": "$by"}}""");
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
		player.setOnGround(true);
		helper.setBlock(AT, Blocks.STONE);
		// 8 speed / 1.5 hardness / 30 is done on the 6th tick
		helper.assertValueEqual(0.3, call(helper, scripts, "time", helper.getLevel(), center(helper, AT), player), "stone");
		helper.setBlock(AT, Blocks.BEDROCK);
		helper.assertValueEqual(-1.0, call(helper, scripts, "time", helper.getLevel(), center(helper, AT), player), "bedrock");
		assertError(helper, "no player", () -> call(helper, scripts, "time", helper.getLevel(), center(helper, AT), null));
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void blocksOutOfReach(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/poke", """
			{"params": {"level": "level", "at": "vec3", "by": "player"}, "returns": "number", "body": [
				{"type": "set_block", "level": "$level", "at": "$at", "state": {"type": "state_of", "block": "minecraft:stone"}},
				{"type": "break_block", "level": "$level", "at": "$at"},
				{"type": "crack_block", "level": "$level", "at": "$at", "stage": 2}],
				"result": {"type": "break_time", "level": "$level", "at": "$at", "by": "$by"}}""",
			"functions/copy", """
			{"params": {"level": "level", "at": "vec3"}, "body": [{"type": "set_block", "level": "$level", "at": "$at",
				"state": {"type": "block_at", "level": "$level", "at": "$at"}}]}""");
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		Vec3 far = new Vec3(20_000_000, 64, 20_000_000);
		for (Vec3 at : List.of(far, center(helper, AT).add(0, 1000, 0), center(helper, AT).add(0, -1000, 0))) {
			helper.assertValueEqual(-1.0, call(helper, scripts, "poke", helper.getLevel(), at, player), "break time at " + at);
			assertError(helper, "expected a block state, but the value is empty", () -> call(helper, scripts, "copy", helper.getLevel(), at));
		}
		helper.assertFalse(helper.getLevel().hasChunkAt(BlockPos.containing(far)), "loaded a chunk");
		helper.succeed();
	}
}
