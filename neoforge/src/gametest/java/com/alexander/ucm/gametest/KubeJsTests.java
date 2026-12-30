package com.alexander.ucm.gametest;

import com.alexander.ucm.neoforge.api.EffectEvent;
import com.alexander.ucm.neoforge.api.UcmApi;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

// only runs with -Pkubejs, which copies in resources/kubejs/server_scripts/ucm_check.js
@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class KubeJsTests {
	@GameTest(templateNamespace = "ucmkubejs", template = "empty")
	public static void scriptsUseTheApiAndEvents(GameTestHelper helper) {
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		pig.addTag("ucm_check");
		List<EffectEvent.Play> played = new ArrayList<>();
		Consumer<EffectEvent.Play> listener = played::add;
		NeoForge.EVENT_BUS.addListener(EffectEvent.Play.class, listener);
		helper.getLevel().getServer().getCommands().performPrefixedCommand(pig.createCommandSourceStack(), "ucm_check");
		NeoForge.EVENT_BUS.unregister(listener);

		helper.assertValueEqual(true, UcmApi.hasState(pig, ResourceLocation.parse("ucmgametest:rage")), "the script's state");
		helper.assertValueEqual(false, UcmApi.hasState(pig, ResourceLocation.parse("ucmgametest:script_off")), "the canceled state");
		helper.assertTrue(pig.getTags().contains("ucm_done"), "the script stopped on an error");
		// one on the pig, one at its place
		helper.assertValueEqual(2, played.size(), "effects from the script");
		helper.assertValueEqual(2F, played.getFirst().getValues().get("speed"), "the script's value");
		helper.succeed();
	}
}
