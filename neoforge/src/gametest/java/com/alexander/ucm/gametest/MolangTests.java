package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.script.Where;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class MolangTests {
	private static float query(Zombie zombie, String expression) {
		MolangContext context = new MolangContext();
		context.entity = zombie;
		return compile(expression).eval(context);
	}

	private static Molang compile(String expression) {
		return Molang.compile(expression, new Where(ResourceLocation.fromNamespaceAndPath("ucmgametest", "molang"), expression));
	}

	private static void check(GameTestHelper helper, Zombie zombie, String expression, float expected) {
		float value = query(zombie, expression);
		helper.assertTrue(Math.abs(value - expected) < 1e-3, expression + " was " + value + ", expected " + expected);
	}

	@GameTest(template = "empty")
	public static void queriesReadTheMob(GameTestHelper helper) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Zombie baby = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 1, 3);
		baby.setBaby(true);
		zombie.setHealth(5);
		check(helper, zombie, "q.health", 5);
		check(helper, zombie, "q.max_health", 20);
		check(helper, zombie, "q.is_alive", 1);
		check(helper, zombie, "q.is_baby", 0);
		check(helper, baby, "q.is_baby", 1);
		check(helper, zombie, "q.is_in_water", 0);
		check(helper, zombie, "q.has_target", 0);
		zombie.setAggressive(true);
		check(helper, zombie, "q.has_target", 0);
		zombie.setTarget(baby);
		check(helper, zombie, "q.has_target", 1);
		zombie.setTarget(null);
		zombie.setAggressive(false);
		float born = query(zombie, "q.life_time");
		zombie.xo = zombie.getX() - 0.5;
		zombie.zo = zombie.getZ();
		check(helper, zombie, "q.ground_speed", 10);
		check(helper, zombie, "q.is_moving", 1);
		helper.succeedWhen(() -> {
			check(helper, zombie, "q.is_on_ground", 1);
			float now = query(zombie, "q.life_time");
			helper.assertTrue(now >= born + 1, "life_time went from " + born + " to " + now);
		});
	}

	@GameTest(template = "empty")
	public static void variablesStayOnTheMob(GameTestHelper helper) {
		Zombie first = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Zombie second = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 1, 3);
		check(helper, first, "v.a = 5", 5);
		check(helper, first, "v.a", 5);
		check(helper, second, "v.a", 0);
		check(helper, second, "v.a ?? 7", 7);
		check(helper, first, "v.a ?? 7", 5);
		MolangContext context = new MolangContext();
		Molang read = compile("v.a");
		context.entity = second;
		read.eval(context);
		context.entity = first;
		helper.assertTrue(read.eval(context) == 5, "v.a didn't follow the shared context back to the first zombie");
		Molang count = compile("t.a = (t.a ?? 0) + 1");
		count.eval(context);
		helper.assertTrue(count.eval(context) == 1, "t.a kept its value between evaluations");
		check(helper, first, "t.a = 3", 3);
		check(helper, first, "t.a ?? 9", 9);
		helper.succeed();
	}
}
