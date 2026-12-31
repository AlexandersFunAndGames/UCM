package com.alexander.ucm.gametest;

import com.alexander.ucm.ai.AiNames;
import com.alexander.ucm.ai.ScriptGoal;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.goal.BreakDoorGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class AiEditTests {
	private static final String ZOMBIE_EDIT = """
		{"entities": "minecraft:zombie", "remove": ["MoveThroughVillageGoal"], "set_priority": {"ZombieAttackGoal": 3},
		"path_malus": {"water": 2, "danger_fire": -1}, "can_open_doors": true}""";

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Scripts load(GameTestHelper helper, String... pathsAndJson) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (int i = 0; i < pathsAndJson.length; i += 2) {
			files.put(id(pathsAndJson[i]), JsonParser.parseString(pathsAndJson[i + 1]));
		}
		return Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
	}

	private static List<String> goals(Mob mob) {
		List<String> goals = new ArrayList<>();
		for (GoalSelector selector : List.of(mob.goalSelector, mob.targetSelector)) {
			for (WrappedGoal goal : selector.getAvailableGoals()) {
				goals.add((selector == mob.targetSelector ? "target " : "goal ") + goal.getPriority() + " " + goal.getGoal().getClass().getName());
			}
		}
		return goals.stream().sorted().toList();
	}

	private static long count(Mob mob, Class<?> type) {
		return mob.goalSelector.getAvailableGoals().stream().filter(goal -> type.isInstance(goal.getGoal())).count();
	}

	private static void reload(Mob mob, Scripts scripts) {
		ScriptReloadListener.detach(mob);
		ScriptReloadListener.attach(mob, scripts);
	}

	@GameTest(template = "empty")
	public static void editGoals(GameTestHelper helper) {
		Scripts scripts = load(helper, "ai/zombie", ZOMBIE_EDIT);
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Zombie plain = helper.spawn(EntityType.ZOMBIE, 1, 1, 1);
		Zombie edited = helper.spawn(EntityType.ZOMBIE, 3, 1, 1);
		reload(edited, scripts);
		List<String> expected = new ArrayList<>(goals(plain));
		String attack = "net.minecraft.world.entity.ai.goal.ZombieAttackGoal";
		helper.assertTrue(expected.remove("goal 6 net.minecraft.world.entity.ai.goal.MoveThroughVillageGoal"),
			"plain zombie has no MoveThroughVillageGoal at 6");
		helper.assertTrue(expected.remove("goal 2 " + attack), "plain zombie has no ZombieAttackGoal at 2");
		expected.add("goal 3 " + attack);
		expected.add("goal 1 net.minecraft.world.entity.ai.goal.OpenDoorGoal");
		helper.assertValueEqual(expected.stream().sorted().toList(), goals(edited), "edited goals");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void restoreOriginals(GameTestHelper helper) {
		Scripts scripts = load(helper, "ai/zombie", ZOMBIE_EDIT);
		Zombie plain = helper.spawn(EntityType.ZOMBIE, 1, 1, 1);
		Zombie zombie = helper.spawn(EntityType.ZOMBIE, 3, 1, 1);
		reload(zombie, scripts);
		helper.assertTrue(zombie.getNavigation().getNodeEvaluator().canOpenDoors(), "doors before restore");
		reload(zombie, load(helper));
		helper.assertValueEqual(goals(plain), goals(zombie), "goals after restore");
		helper.assertTrue(goals(zombie).contains("goal 2 net.minecraft.world.entity.ai.goal.ZombieAttackGoal"), "ZombieAttackGoal back at 2");
		for (PathType type : List.of(PathType.WATER, PathType.DANGER_FIRE)) {
			helper.assertValueEqual(plain.getPathfindingMalus(type), zombie.getPathfindingMalus(type), "malus " + type);
		}
		helper.assertFalse(zombie.getNavigation().getNodeEvaluator().canOpenDoors(), "doors after restore");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void skeletonWeaponSwap(GameTestHelper helper) {
		Scripts scripts = load(helper, "ai/skeleton", """
			{"entities": "minecraft:skeleton", "remove": ["RangedBowAttackGoal"]}""");
		Skeleton skeleton = helper.spawn(EntityType.SKELETON, 1, 1, 1);
		skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
		helper.assertValueEqual(1L, count(skeleton, RangedBowAttackGoal.class), "bow goal before the edit");
		reload(skeleton, scripts);
		helper.assertValueEqual(0L, count(skeleton, RangedBowAttackGoal.class), "bow goal after the edit");
		skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		helper.assertValueEqual(1L, count(skeleton, MeleeAttackGoal.class), "melee goal with a sword");
		skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
		helper.assertValueEqual(0L, count(skeleton, RangedBowAttackGoal.class), "bow goal after getting the bow back");
		helper.assertValueEqual(0L, count(skeleton, MeleeAttackGoal.class), "melee goal with a bow");
		reload(skeleton, load(helper));
		helper.assertValueEqual(1L, count(skeleton, RangedBowAttackGoal.class), "bow goal after restore");
		helper.assertValueEqual(0L, count(skeleton, MeleeAttackGoal.class), "melee goal after restore");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void pathfinding(GameTestHelper helper) {
		Scripts scripts = load(helper, "ai/zombie", ZOMBIE_EDIT, "ai/cod", """
			{"entities": "minecraft:cod", "can_open_doors": true}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 1);
		helper.assertFalse(zombie.getNavigation().getNodeEvaluator().canOpenDoors(), "zombie opens doors before the edit");
		reload(zombie, scripts);
		helper.assertValueEqual(2.0F, zombie.getPathfindingMalus(PathType.WATER), "water malus");
		helper.assertValueEqual(-1.0F, zombie.getPathfindingMalus(PathType.DANGER_FIRE), "fire malus");
		helper.assertTrue(zombie.getNavigation().getNodeEvaluator().canOpenDoors(), "zombie opens doors after the edit");
		Cod cod = helper.spawn(EntityType.COD, 3, 1, 1);
		reload(cod, scripts);
		helper.assertFalse(cod.getNavigation().getNodeEvaluator().canOpenDoors(), "cod opens doors");

		Scripts bad = load(helper, "ai/bad", """
			{"entities": "minecraft:zombie", "path_malus": {"lava_pool": 2}}""");
		List<String> errors = bad.errors().stream().map(e -> e.file().getPath() + " " + e.path()).toList();
		helper.assertValueEqual(List.of("ai/bad path_malus.lava_pool"), errors, "errors " + bad.errors());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void missingGoalWarnsOnce(GameTestHelper helper) {
		Scripts scripts = load(helper, "ai/zombie", """
			{"entities": "minecraft:zombie", "remove": ["NoSuchGoal"]}""");
		reload(helper.spawn(EntityType.ZOMBIE, 1, 1, 1), scripts);
		helper.assertValueEqual(1, scripts.warnings().size(), "warnings " + scripts.warnings());
		LoadError warning = scripts.warnings().get(0);
		helper.assertValueEqual(id("ai/zombie"), warning.file(), "warning file");
		helper.assertTrue(warning.message().contains("NoSuchGoal"), "warning " + warning);
		reload(helper.spawn(EntityType.ZOMBIE, 3, 1, 1), scripts);
		helper.assertValueEqual(1, scripts.warnings().size(), "warnings " + scripts.warnings());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void goalsCommand(GameTestHelper helper) {
		Scripts scripts = load(helper, "ai/zombie", ZOMBIE_EDIT, "goals/zombie_wait", """
			{"entities": "minecraft:zombie", "priority": 5, "can_start": true}""");
		Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 1);
		reload(zombie, scripts);
		List<TranslatableContents> out = new ArrayList<>();
		CommandSourceStack source = capture(helper, out);
		helper.succeedWhen(() -> {
			out.clear();
			helper.getLevel().getServer().getCommands().performPrefixedCommand(source, "ucm goals " + zombie.getStringUUID());
			helper.assertTrue(!out.isEmpty() && out.get(0).getKey().equals("commands.ucm.goals"), "header " + out);
			TranslatableContents attack = line(out, "commands.ucm.goals.entry", "ZombieAttackGoal");
			helper.assertValueEqual(3, attack.getArgs()[1], "ZombieAttackGoal priority");
			helper.assertValueEqual("gui.no", running(attack), "ZombieAttackGoal running");
			TranslatableContents wait = line(out, "commands.ucm.goals.entry", id("goals/zombie_wait").toString());
			helper.assertValueEqual(5, wait.getArgs()[1], "UCM goal priority");
			helper.assertValueEqual("gui.yes", running(wait), "UCM goal running");
			helper.assertValueEqual(6, line(out, "commands.ucm.goals.removed", "MoveThroughVillageGoal").getArgs()[1], "removed goal priority");
			helper.assertTrue(out.stream().noneMatch(line -> line.getKey().equals("commands.ucm.goals.brain")), "brain lines on a zombie " + out);
		});
	}

	@GameTest(template = "empty")
	public static void brainGoalsCommand(GameTestHelper helper) {
		Scripts scripts = load(helper, "ai/hoglin", """
			{"entities": "minecraft:hoglin", "brain": {"remove": ["fight/MeleeAttack"]}}""");
		Hoglin hoglin = helper.spawn(EntityType.HOGLIN, 1, 1, 1);
		reload(hoglin, scripts);
		hoglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 4));
		List<TranslatableContents> out = new ArrayList<>();
		helper.getLevel().getServer().getCommands().performPrefixedCommand(capture(helper, out), "ucm goals " + hoglin.getStringUUID());
		TranslatableContents brain = out.stream().filter(line -> line.getKey().equals("commands.ucm.goals.brain")).findFirst()
			.orElseThrow(() -> new GameTestAssertException("no brain header in " + out));
		helper.assertTrue(String.valueOf(brain.getArgs()[1]).contains("idle"), "active activities " + brain.getArgs()[1]);
		TranslatableContents sink = line(out, "commands.ucm.goals.behavior", "LookAtTargetSink");
		helper.assertValueEqual("core", sink.getArgs()[0], "LookAtTargetSink activity");
		helper.assertValueEqual(0, sink.getArgs()[1], "LookAtTargetSink priority");
		helper.assertValueEqual("fight", line(out, "commands.ucm.goals.behavior_removed", "MeleeAttack").getArgs()[0], "removed MeleeAttack activity");
		line(out, "commands.ucm.goals.behavior", "RunOne > RandomStroll");
		helper.assertTrue(out.stream().anyMatch(line -> line.getKey().equals("commands.ucm.goals.memory")
			&& line.getArgs()[0].equals("minecraft:attack_target") && line.getArgs()[1].equals("Pig")), "attack_target memory line in " + out);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void namesForTheEditor(GameTestHelper helper) {
		AiNames zombie = AiNames.of(helper.getLevel(), List.of("minecraft:zombie"));
		helper.assertTrue(zombie.goals().containsAll(List.of("ZombieAttackGoal", "NearestAttackableTargetGoal")), "zombie goals " + zombie.goals());
		helper.assertValueEqual(List.of(2), zombie.priorities().get("ZombieAttackGoal"), "normal priority");
		helper.assertValueEqual(3, AiNames.of(helper.getLevel(), List.of("minecraft:zombie", "minecraft:spider")).priorities()
			.get("NearestAttackableTargetGoal").size(), "every priority of a goal once");
		List<String> villager = AiNames.of(helper.getLevel(), List.of("minecraft:villager")).behaviors();
		helper.assertTrue(villager.containsAll(List.of("VillageBoundRandomStroll", "idle/VillageBoundRandomStroll")), "villager behaviors " + villager);
		// lambda class names change every start
		helper.assertTrue(villager.stream().noneMatch(name -> name.contains("$$")), "villager behaviors " + villager);
		helper.assertTrue(AiNames.of(helper.getLevel(), List.of("#minecraft:raiders")).goals().contains("RangedCrossbowAttackGoal"), "a tag's members");
		AiNames husk = AiNames.of(helper.getLevel(), List.of("minecraft:husk"));
		String lunge = id("goals/husk_lunge").toString();
		helper.assertTrue(husk.goals().contains(lunge), "UCM goals " + husk.goals());
		helper.assertValueEqual(List.of(1), husk.priorities().get(lunge), "a UCM goal's priority");
		helper.assertValueEqual(new AiNames(List.of(), List.of(), Map.of()),
			AiNames.of(helper.getLevel(), List.of("minecraft:arrow", "minecraft:player", "nope:nope")), "names without a mob");
		helper.succeed();
	}

	private static CommandSourceStack capture(GameTestHelper helper, List<TranslatableContents> out) {
		CommandSource capture = new CommandSource() {
			@Override
			public void sendSystemMessage(Component component) {
				if (component.getContents() instanceof TranslatableContents contents) out.add(contents);
			}

			@Override
			public boolean acceptsSuccess() {
				return true;
			}

			@Override
			public boolean acceptsFailure() {
				return true;
			}

			@Override
			public boolean shouldInformAdmins() {
				return false;
			}
		};
		return helper.getLevel().getServer().createCommandSourceStack().withSource(capture);
	}

	private static String running(TranslatableContents line) {
		return line.getArgs()[4] instanceof Component running && running.getContents() instanceof TranslatableContents key ? key.getKey()
			: String.valueOf(line.getArgs()[4]);
	}

	// drowned swap to their own navigation on the first tick
	@GameTest(template = "empty")
	public static void drownedNavigation(GameTestHelper helper) {
		Scripts scripts = load(helper, "ai/drowned", """
			{"entities": "minecraft:drowned", "can_open_doors": true, "can_pass_doors": false}""");
		Drowned drowned = helper.spawn(EntityType.DROWNED, 1, 1, 1);
		reload(drowned, scripts);
		helper.runAfterDelay(5, () -> {
			NodeEvaluator nodes = drowned.getNavigation().getNodeEvaluator();
			helper.assertTrue(nodes.canOpenDoors(), "drowned opens doors");
			helper.assertFalse(nodes.canPassDoors(), "drowned passes doors");
			reload(drowned, load(helper));
			helper.assertFalse(nodes.canOpenDoors(), "drowned opens doors after restore");
			helper.assertTrue(nodes.canPassDoors(), "drowned passes doors after restore");
			helper.succeed();
		});
	}

	// the zombie_doors test ai removes BreakDoorGoal and disables doors for all zombies
	@GameTest(template = "empty", timeoutTicks = 40)
	public static void convertedZombieKeepsEdits(GameTestHelper helper) {
		Husk husk = helper.spawn(EntityType.HUSK, 1, 1, 1);
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("CanBreakDoors", true);
		tag.putInt("DrownedConversionTime", 0);
		// readAdditionalSaveData clears persistence, the far mock player would despawn it
		tag.putBoolean("PersistenceRequired", true);
		husk.readAdditionalSaveData(tag);
		helper.assertValueEqual(1L, count(husk, BreakDoorGoal.class), "husk break door goal");
		helper.succeedWhen(() -> {
			List<Zombie> zombies = helper.getEntities(EntityType.ZOMBIE);
			helper.assertValueEqual(1, zombies.size(), "converted zombies");
			Zombie zombie = zombies.get(0);
			helper.assertTrue(zombie.canBreakDoors(), "zombie kept CanBreakDoors");
			helper.assertValueEqual(0L, count(zombie, BreakDoorGoal.class), "zombie break door goal");
			helper.assertFalse(zombie.getNavigation().getNodeEvaluator().canOpenDoors(), "zombie opens doors");
		});
	}

	@GameTest(template = "empty")
	public static void openDoorGoal(GameTestHelper helper) {
		Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 1);
		reload(zombie, load(helper, "ai/zombie", ZOMBIE_EDIT));
		helper.assertValueEqual(1L, count(zombie, OpenDoorGoal.class), "open door goal");
		reload(zombie, load(helper));
		helper.assertValueEqual(0L, count(zombie, OpenDoorGoal.class), "open door goal after restore");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void editScriptedGoals(GameTestHelper helper) {
		String goal = "{\"entities\": [\"minecraft:pig\", \"minecraft:cow\"], \"priority\": %d, \"can_start\": false}";
		String[] files = {"goals/a", goal.formatted(11), "goals/b", goal.formatted(12), "ai/pig", """
			{"entities": "minecraft:pig", "remove": ["ucmgametest:goals/a"], "set_priority": {"ucmgametest:goals/b": 13}}"""};
		Scripts scripts = load(helper, files);
		Mob pig = helper.spawn(EntityType.PIG, 1, 1, 1);
		Mob cow = helper.spawn(EntityType.COW, 3, 1, 1);
		reload(pig, scripts);
		reload(cow, scripts);
		helper.assertValueEqual(List.of("a 11", "b 12"), scripted(cow), "cow goals");
		helper.assertValueEqual(List.of("b 13"), scripted(pig), "edited pig goals");
		helper.assertTrue(scripts.warnings().isEmpty(), "unexpected warnings: " + scripts.warnings());
		reload(pig, load(helper, Arrays.copyOf(files, 4)));
		helper.assertValueEqual(List.of("a 11", "b 12"), scripted(pig), "pig goals without the ai file");
		helper.succeed();
	}

	private static List<String> scripted(Mob mob) {
		return mob.goalSelector.getAvailableGoals().stream().filter(goal -> goal.getGoal() instanceof ScriptGoal)
			.map(goal -> ((ScriptGoal) goal.getGoal()).script().file().getPath().substring(6) + " " + goal.getPriority()).sorted().toList();
	}

	private static TranslatableContents line(List<TranslatableContents> out, String key, String name) {
		return out.stream().filter(line -> line.getKey().equals(key) && line.getArgs()[2].equals(name)).findFirst()
			.orElseThrow(() -> new GameTestAssertException("no " + key + " line for " + name + " in " + out));
	}
}
