package com.alexander.ucm.gametest;

import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.compile.LoadError;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

// each reloads the scripts first, so own batches
@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class FailureTests {
	private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath("ucmgametest", "events/target_of_nonmob");

	@GameTest(template = "empty", batch = "ucm_failures")
	public static void failureRecordedOnce(GameTestHelper helper) {
		ScriptReloadListener.reload(helper.getLevel().getServer());
		helper.spawn(EntityType.INTERACTION, 1, 1, 1);
		helper.spawn(EntityType.INTERACTION, 3, 1, 3);
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(List.of(new LoadError(FILE, "actions[0].condition.of", "there's nothing to read the property of")), Failures.of(FILE), "failures");
			helper.succeed();
		});
	}

	@GameTest(template = "empty", batch = "ucm_failures_reload")
	public static void reloadForgetsFailures(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ScriptReloadListener.reload(server);
		helper.spawn(EntityType.INTERACTION, 1, 1, 1);
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(1, Failures.of(FILE).size(), "failures before the reload");
			ScriptReloadListener.reload(server);
			helper.assertValueEqual(List.of(), Failures.of(FILE), "failures after the reload");
			helper.succeed();
		});
	}

	@GameTest(template = "empty", batch = "ucm_failures_receivers")
	public static void onlyEditorsGetFailures(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer op = helper.makeMockServerPlayerInLevel();
		ServerPlayer other = helper.makeMockServerPlayerInLevel();
		// the game test server's op level is 0, so not PlayerList.op
		server.getPlayerList().getOps().add(new ServerOpListEntry(op.getGameProfile(), 2, false));
		List<ServerPlayer> receivers = Failures.receivers(server);
		server.getPlayerList().getOps().remove(op.getGameProfile());
		helper.assertTrue(receivers.contains(op), "an op doesn't get failures");
		helper.assertFalse(receivers.contains(other), "a player who can't use the editor gets failures");
		server.getPlayerList().remove(op);
		server.getPlayerList().remove(other);
		helper.succeed();
	}
}
