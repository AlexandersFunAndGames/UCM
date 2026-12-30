package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.Attacks;
import com.alexander.ucm.attack.Chain;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;
import net.neoforged.fml.config.ConfigTracker;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttackFileTests {
	private static final String ANIMATIONS = """
		{
			"animations": {"animation.slash": {"animation_length": 1, "bones": {}}, "animation.poke": {"animation_length": 1, "bones": {}}},
			"ucm": {"animation.slash": {"windows": {"combo": {"from": 0.4}, "parry": {"from": 0, "to": 0.2}}}}
		}""";
	private static final String SLASH = """
		"start": [{"type": "play_animation", "of": "$this", "animation": "ucmtest:slash", "swing_time": true}]""";

	// can_start needs the step budget from the config
	@BeforeAll
	static void config() {
		ConfigTracker.INSTANCE.loadDefaultServerConfigs();
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmtest", path);
	}

	private static Scripts load(String... namesAndJson) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>(Map.of(id("animations/swings"), JsonParser.parseString(ANIMATIONS)));
		for (int i = 0; i < namesAndJson.length; i += 2) files.put(id("attacks/" + namesAndJson[i]), JsonParser.parseString(namesAndJson[i + 1]));
		return Scripts.load(files, Side.SERVER, null);
	}

	// there is no level here to create a real Player in
	private static final class Holder extends Player {
		private ItemStack main;
		private ItemStack off;
		private boolean sprinting;

		private Holder(Level level) {
			super(level, BlockPos.ZERO, 0, new GameProfile(null, "holder"));
		}

		@Override
		public ItemStack getItemInHand(InteractionHand hand) {
			return hand == InteractionHand.MAIN_HAND ? main : off;
		}

		@Override
		public boolean isSprinting() {
			return sprinting;
		}

		@Override
		public boolean isSpectator() {
			return false;
		}

		@Override
		public boolean isCreative() {
			return false;
		}
	}

	private static Holder holding(ItemStack main, ItemStack off) {
		try {
			Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
			unsafe.setAccessible(true);
			Holder holder = (Holder) ((Unsafe) unsafe.get(null)).allocateInstance(Holder.class);
			holder.main = main;
			holder.off = off;
			return holder;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private record Answers(Chain.Current current, Set<String> open, Set<ResourceLocation> cooling) implements Chain {
		@Override
		public boolean open(String window) {
			return open.contains(window);
		}

		@Override
		public boolean coolingDown(ResourceLocation attack) {
			return cooling.contains(attack);
		}
	}

	private static final Chain IDLE = new Answers(null, Set.of(), Set.of());

	private static Chain running(String attack, String... open) {
		return new Answers(new Chain.Current(id(attack), true), Set.of(open), Set.of());
	}

	private static String pick(Attacks attacks, Player player, int held, Chain chain) {
		Attack attack = attacks.pick(player, Move.Trigger.CLICK, held, chain);
		return attack == null ? "nothing" : attack.id().getPath();
	}

	@Test
	void anUnknownFirstPersonIsAnError() {
		Scripts scripts = load(
			"gone", """
				{"input": "click", "start": [{"type": "play_animation", "of": "$this", "animation": "ucmtest:slash",
					"first_person": {"model": "ucmtest:gone"}}]}""",
			"hands", """
				{"input": "click", "start": {"type": "play_animation", "of": "$this", "animation": "ucmtest:slash", "first_person": "hands"}}""",
			"poked", """
				{"input": "click", "start": {"type": "play_animation", "of": "$this", "animation": "ucmtest:slash", "first_person": "ucmtest:poke"}}""");
		assertEquals(List.of(new LoadError(id("attacks/gone"), "start[0].first_person", "unknown animation 'ucmtest:gone'"),
			new LoadError(id("attacks/hands"), "start.first_person", "unknown animation 'ucm:hands'")), scripts.errors());
		assertEquals(Set.of(id("poked")), scripts.attacks().attacks().keySet());
	}

	@Test
	void anUnknownAnimationIsAnError() {
		Scripts scripts = load(
			"gone", """
				{"input": "click", "start": [{"type": "play_animation", "of": "$this", "animation": "ucmtest:slahs"}]}""",
			"same", """
				{"input": "click", "start": {"type": "play_animation", "of": "$this", "animation": "ucmtest:slash",
					"first_person": {"model": "ucmtest:slash"}}}""",
			"typed", """
				{"input": "click", "start": {"type": "play_animation", "of": "$this", "animation": "slash"}}""",
			"worked_out", """
				{"start": {"type": "play_animation", "of": "$this", "animation": {"type": "concat", "parts": ["ucmtest:", "slahs"]}}}""");
		assertEquals(List.of(new LoadError(id("attacks/gone"), "start[0].animation", "unknown animation 'ucmtest:slahs'"),
			new LoadError(id("attacks/same"), "start.first_person", "first_person is the same as animation, first person needs its own file"),
			new LoadError(id("attacks/typed"), "start.animation", "unknown animation 'ucm:slash'")), scripts.errors());
		assertEquals(Set.of(id("worked_out")), scripts.attacks().attacks().keySet());
	}

	@Test
	void mistakesAreErrors() {
		Scripts scripts = load(
			"fine", "{\"input\": \"click\", \"name\": \"Slash\", \"holding\": [\"#minecraft:swords\"], "
				+ "\"can_start\": {\"type\": \"get\", \"property\": \"is_sprinting\", \"of\": \"$this\"}, "
				+ SLASH + "}",
			"fine_next", """
				{"input": "click", "after": ["ucmtest:fine", {"attack": "ucmtest:fine_next", "window": "parry"}],
					"start": {"type": "play_animation", "of": "$this", "animation": "ucmtest:slash"}}""",
			"list", "[]",
			"key", "{\"input\": \"click\", \"items\": [], " + SLASH + "}",
			"input", "{\"input\": \"punch\", " + SLASH + "}",
			"no_input", "{" + SLASH + "}",
			"no_start", "{\"input\": \"click\"}",
			"name", "{\"input\": \"click\", \"name\": 5, " + SLASH + "}",
			"hit", "{\"input\": \"hit\", " + SLASH + "}",
			"land", "{\"input\": \"land\", " + SLASH + "}",
			"holding", "{\"input\": \"click\", \"holding\": [\"minecraft:stick\", \"Not An Item\"], " + SLASH + "}",
			"offhand", "{\"input\": \"click\", \"offhand\": [], " + SLASH + "}",
			"after_nobody", "{\"input\": \"click\", \"after\": \"ucmtest:nope\", " + SLASH + "}",
			"after_broken", "{\"input\": \"click\", \"after\": [\"ucmtest:fine\", \"ucmtest:key\"], " + SLASH + "}",
			"after_chain", "{\"input\": \"click\", \"after\": \"ucmtest:after_broken\", " + SLASH + "}",
			"after_window", "{\"input\": \"click\", \"after\": {\"attack\": \"ucmtest:fine\", \"window\": \"dodge\"}, " + SLASH + "}",
			"after_script", "{\"input\": \"click\", \"after\": \"ucmtest:plain\", " + SLASH + "}",
			"after_empty", "{\"input\": \"click\", \"after\": [], " + SLASH + "}",
			"after_keys", "{\"input\": \"click\", \"after\": {\"move\": \"ucmtest:fine\", \"window\": \"Big Hit\"}, " + SLASH + "}",
			"plain", "{\"input\": \"click\", \"start\": []}",
			"server_check",
				"{\"input\": \"click\", \"can_start\": {\"type\": \"not\", \"value\": {\"type\": \"attack_playing\", \"of\": \"$this\"}}, "
				+ SLASH + "}",
			"function_check", "{\"input\": \"click\", \"can_start\": {\"type\": \"call\", \"function\": \"ucmtest:check\"}, " + SLASH + "}",
			"number_check", "{\"input\": \"click\", \"can_start\": \"$held\", " + SLASH + "}",
			"start", "{\"input\": \"click\", \"start\": [{\"type\": \"stop_animation\", \"of\": \"$target\"}]}",
			"start_held", "{\"input\": \"release\", \"start\": [{\"type\": \"let\", \"name\": \"x\", \"value\": \"$held\"}]}",
			"charge", "{\"input\": \"release\", \"charging\": {\"animation\": \"ucmtest:poke\"}, " + SLASH + "}",
			"charge_click", "{\"input\": \"click\", \"charging\": {\"animation\": \"ucmtest:poke\"}, " + SLASH + "}",
			"charge_gone", "{\"input\": \"hold\", \"charging\": {\"animation\": \"ucmtest:gone\", \"after\": 0}, \"start\": []}",
			"charge_half", "{\"input\": \"hold\", \"charging\": {\"animation\": \"ucmtest:poke\", \"after\": 1.5}, " + SLASH + "}",
			"charge_below", "{\"input\": \"hold\", \"charging\": {\"animation\": \"ucmtest:poke\", \"after\": -1}, " + SLASH + "}",
			"charge_same", "{\"input\": \"hold\", \"charging\": {\"animation\": \"ucmtest:slash\"}, " + SLASH + "}",
			"charge_view", "{\"input\": \"hold\", \"charging\": {\"animation\": \"ucmtest:poke\", \"first_person\": \"model\"}, " + SLASH + "}",
			"charge_view_other", "{\"input\": \"hold\", \"charging\": {\"animation\": \"ucmtest:poke\", \"first_person\": {\"model\": \"ucmtest:slash\"}}, " + SLASH + "}",
			"charge_view_same", "{\"input\": \"hold\", \"charging\": {\"animation\": \"ucmtest:poke\", \"first_person\": \"ucmtest:poke\"}, " + SLASH + "}",
			"charge_view_gone", "{\"input\": \"hold\", \"charging\": {\"animation\": \"ucmtest:poke\", \"first_person\": \"ucmtest:gone\"}, " + SLASH + "}",
			"priority", "{\"input\": \"click\", \"priority\": 1.5, " + SLASH + "}",
			"cooldown", "{\"input\": \"click\", \"cooldown\": -1, " + SLASH + "}");
		assertEquals(List.of("after_broken after[1]", "after_chain after", "after_empty after", "after_keys after.attack",
			"after_keys after.move", "after_keys after.window", "after_nobody after", "after_script after", "after_window after",
			"charge_below charging.after", "charge_click charging", "charge_gone charging.animation", "charge_half charging.after",
			"charge_same charging.animation", "charge_view_gone charging.first_person", "charge_view_same charging.first_person",
			"cooldown cooldown", "function_check can_start.function", "hit after", "holding holding[1]", "input input", "key items", "land after",
			"list ", "name name", "no_start start", "number_check can_start", "offhand offhand", "priority priority",
			"server_check can_start.value", "start start[0].of"),
			scripts.errors().stream().map(error -> error.file().getPath().substring("attacks/".length()) + " " + error.path()).sorted().toList(),
			() -> "errors: " + scripts.errors());
		assertEquals(Set.of(id("charge"), id("charge_view"), id("charge_view_other"), id("fine"), id("fine_next"), id("no_input"), id("plain"), id("start_held")), scripts.attacks().attacks().keySet(), "attacks that are fine");
		assertEquals(List.of(new Attack.After(id("fine"), "combo"), new Attack.After(id("fine_next"), "parry")),
			scripts.attacks().attack(id("fine_next")).after());
		assertEquals(new Attack.Charging(id("poke"), 4, new Moves.View(null, false)), scripts.attacks().attack(id("charge")).charging());
		assertEquals(new Moves.View(null, true), scripts.attacks().attack(id("charge_view")).charging().firstPerson());
	}

	@Test
	void theOneThatAsksForMoreWins() {
		TagKey<Item> blades = TagKey.create(Registries.ITEM, id("blades"));
		BuiltInRegistries.ITEM.bindTags(Map.of(blades, List.of(Items.IRON_SWORD.builtInRegistryHolder(), Items.STICK.builtInRegistryHolder())));
		Scripts scripts = load(
			"anything", "{\"input\": \"click\", " + SLASH + "}",
			"other_input", "{\"input\": \"use\", \"priority\": 99, \"holding\": [\"minecraft:iron_sword\"], " + SLASH + "}",
			"tagged", "{\"input\": \"click\", \"holding\": [\"#ucmtest:blades\"], " + SLASH + "}",
			"by_id", "{\"input\": \"click\", \"holding\": [\"minecraft:iron_sword\"], " + SLASH + "}",
			"model", "{\"input\": \"click\", \"holding\": [{\"item\": \"#ucmtest:blades\", \"components\": {\"minecraft:custom_model_data\": 7}}], "
				+ SLASH + "}",
			"shield", "{\"input\": \"click\", \"holding\": [\"minecraft:iron_sword\"], \"offhand\": [\"minecraft:shield\"], " + SLASH + "}",
			"charged", "{\"input\": \"click\", \"holding\": [\"minecraft:iron_sword\"], "
				+ "\"can_start\": {\"type\": \"greater_equal\", \"a\": \"$held\", \"b\": 5}, "
				+ SLASH + "}",
			"sprint", "{\"input\": \"click\", \"holding\": [\"minecraft:iron_sword\"], "
				+ "\"can_start\": {\"type\": \"get\", \"property\": \"is_sprinting\", \"of\": \"$this\"}, "
				+ SLASH + "}",
			"second", "{\"input\": \"click\", \"after\": \"ucmtest:by_id\", " + SLASH + "}",
			"counter", "{\"input\": \"click\", \"after\": {\"attack\": \"ucmtest:by_id\", \"window\": \"parry\"}, " + SLASH + "}",
			"first", "{\"input\": \"click\", \"priority\": 1, \"holding\": [\"minecraft:diamond_sword\"], \"cooldown\": 20, " + SLASH + "}",
			"twin_a", "{\"input\": \"click\", \"holding\": [\"minecraft:bow\", \"minecraft:arrow\"], " + SLASH + "}",
			"twin_b", "{\"input\": \"click\", \"holding\": [\"minecraft:arrow\", \"minecraft:bow\"], " + SLASH + "}",
			"broken", "{\"input\": \"click\", \"holding\": [\"minecraft:stone\"], "
				+ "\"can_start\": {\"type\": \"list_get\", \"list\": [true], \"index\": 4}, "
				+ SLASH + "}",
			"katana", "{\"input\": \"click\", \"holding\": [\"othermod:katana\"], \"offhand\": [\"#othermod:scabbards\"], " + SLASH + "}");
		assertEquals(List.of(), scripts.errors());
		Attacks attacks = scripts.attacks();

		ItemStack modeled = new ItemStack(Items.IRON_SWORD);
		modeled.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(7));
		Holder sword = holding(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY),
			shielded = holding(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.SHIELD));
		Holder stick = holding(new ItemStack(Items.STICK), ItemStack.EMPTY), diamond = holding(new ItemStack(Items.DIAMOND_SWORD), ItemStack.EMPTY),
			empty = holding(ItemStack.EMPTY, ItemStack.EMPTY);
		assertEquals("anything", pick(attacks, empty, 0, IDLE));
		assertEquals("tagged", pick(attacks, stick, 0, IDLE), "tag over anything");
		assertEquals("by_id", pick(attacks, sword, 0, IDLE), "id over tag");
		assertEquals("model", pick(attacks, holding(modeled, new ItemStack(Items.SHIELD)), 9, IDLE), "components over id, offhand and can_start");
		assertEquals("charged", pick(attacks, sword, 5, IDLE), "can_start with $held");
		assertEquals("shield", pick(attacks, shielded, 5, IDLE), "offhand over can_start");
		sword.sprinting = true;
		assertEquals("sprint", pick(attacks, sword, 0, IDLE), "can_start with $this");
		assertEquals("charged", pick(attacks, sword, 5, IDLE), "the id decides between two checks");
		sword.sprinting = false;

		assertEquals("second", pick(attacks, holding(modeled, ItemStack.EMPTY), 0, running("by_id", "combo")), "after over holding");
		assertEquals("counter", pick(attacks, sword, 0, running("by_id", "parry")), "another window");
		assertEquals("nothing", pick(attacks, sword, 0, running("by_id")), "no window open");
		assertEquals("by_id", pick(attacks, sword, 0, running("tagged", "combo")), "nothing comes after that one");
		assertEquals("by_id", pick(attacks, sword, 0, new Answers(new Chain.Current(id("by_id"), false), Set.of(), Set.of())),
			"over, and combo doesn't linger");
		assertEquals("second", pick(attacks, sword, 0, new Answers(new Chain.Current(id("by_id"), false), Set.of("combo"), Set.of())), "combo lingers");
		assertEquals("first", pick(attacks, diamond, 0, running("by_id", "combo")), "priority over after");
		assertEquals("anything", pick(attacks, diamond, 0, new Answers(null, Set.of(), Set.of(id("first")))), "cooling down");
		assertEquals("anything", pick(attacks, diamond, 0, running("first", "combo")), "a cooldown can't start while it runs");

		assertTrue(attacks.fits(sword, Move.Trigger.USE));
		assertFalse(attacks.fits(stick, Move.Trigger.USE));
		assertFalse(attacks.fits(sword, Move.Trigger.HOLD));

		Holder stone = holding(new ItemStack(Items.STONE), ItemStack.EMPTY);
		assertEquals("anything anything", pick(attacks, stone, 0, IDLE) + " " + pick(attacks, stone, 0, IDLE), "a check that fails is false");
		assertEquals(2, attacks.attack(id("broken")).canStart().failures());

		attacks.checkTies();
		assertEquals(List.of(new LoadError(id("attacks/katana"), "holding", "unknown item 'othermod:katana'"),
			new LoadError(id("attacks/katana"), "offhand", "unknown item tag '#othermod:scabbards'"),
			new LoadError(id("attacks/twin_b"), "priority", "ties with ucmtest:attacks/twin_a, so it can never start")), scripts.warnings());
	}

	@Test
	void clientsPickWithoutTheActions() {
		Scripts scripts = load(
			"slash", """
				{"name": "Slash", "input": "click", "holding": ["minecraft:iron_sword"], "priority": 1, "cooldown": 5,
					"can_start": {"type": "greater_equal", "a": "$held", "b": 5}, "start": [
					{"type": "play_animation", "id": "swing", "of": "$this", "animation": "ucmtest:slash", "speed": 1.5, "swing_time": true,
						"hand": "off", "first_person": {"model": "ucmtest:poke"}, "lean": false, "fade_in": 1, "fade_out": 2, "loop": true, "duration": 1.5,
						"values": {"damage": {"type": "get", "property": "health", "of": "$this"}}},
					{"type": "stop_animation", "of": "$this"}
				]}""",
			"next", """
				{"input": "click", "after": "ucmtest:slash", "start": {"type": "play_animation", "of": "$this", "animation": "ucmtest:poke"}}""",
			"worked_out", """
				{"input": "click", "offhand": ["minecraft:shield"], "start": [{"type": "play_animation", "of": "$this", "animation": "ucmtest:poke",
					"speed": {"type": "random", "min": 1, "max": 2}}]}""",
			"late", """
				{"input": "click", "start": [{"type": "stop_animation", "of": "$this"},
					{"type": "play_animation", "of": "$this", "animation": "ucmtest:poke"}]}""",
			"broken", """
				{"input": "click", "priority": 50, "start": [{"type": "stop_animation", "of": "$nobody"}]}""");
		assertEquals(List.of("start[0].of"), scripts.errors().stream().map(LoadError::path).toList());
		Attacks server = scripts.attacks();
		Map<ResourceLocation, JsonElement> sent = server.files();
		assertEquals(Map.of(
			id("attacks/slash"), JsonParser.parseString("""
				{"name": "Slash", "input": "click", "holding": ["minecraft:iron_sword"], "priority": 1, "cooldown": 5,
					"can_start": {"type": "greater_equal", "a": "$held", "b": 5}, "start":
					{"type": "play_animation", "of": "$this", "animation": "ucmtest:slash", "speed": 1.5, "swing_time": true, "hand": "off",
						"first_person": {"model": "ucmtest:poke"}, "lean": false, "fade_in": 1, "fade_out": 2, "loop": true, "duration": 1.5}}"""),
			id("attacks/next"), JsonParser.parseString("""
				{"input": "click", "after": "ucmtest:slash", "start": {"type": "play_animation", "of": "$this", "animation": "ucmtest:poke"}}"""),
			id("attacks/worked_out"), JsonParser.parseString("{\"input\": \"click\", \"offhand\": [\"minecraft:shield\"]}"),
			id("attacks/late"), JsonParser.parseString("{\"input\": \"click\"}")), sent);

		Attacks client = Attacks.load(sent, null);
		assertEquals(new TreeSet<>(server.attacks().keySet()), new TreeSet<>(client.attacks().keySet()));
		Attack.Play play = new Attack.Play(id("slash"), 1.5F, true, InteractionHand.OFF_HAND, new Moves.View(id("poke"), true), false, 1, 2,
			Animation.Loop.LOOP, 30);
		assertEquals(List.of(play, play), List.of(server.attack(id("slash")).animation(), client.attack(id("slash")).animation()));
		assertEquals(new Attack.Play(id("poke"), 1, false, InteractionHand.MAIN_HAND, new Moves.View(null, false), true, 3, 3, null, Double.POSITIVE_INFINITY),
			client.attack(id("next")).animation());
		assertNull(server.attack(id("worked_out")).animation());
		assertNull(client.attack(id("worked_out")).animation());
		assertNull(server.attack(id("late")).animation());
		client.attacks().values().forEach(attack -> assertNull(attack.start(), "start of " + attack.id()));

		List<String> picks = new ArrayList<>();
		for (Attacks side : List.of(server, client)) {
			Holder sword = holding(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY), shield = holding(ItemStack.EMPTY, new ItemStack(Items.SHIELD));
			picks.add(pick(side, sword, 5, IDLE) + " " + pick(side, sword, 0, IDLE) + " " + pick(side, shield, 0, IDLE) + " "
				+ pick(side, sword, 5, running("slash", "combo")));
		}
		assertEquals(List.of("slash late worked_out next", "slash late worked_out next"), picks);
	}

	@Test
	void clientsDontPlayWhatIsTooFast() {
		String file = """
			{"input": "click", "start": {"type": "play_animation", "of": "$this", "animation": "ucmtest:poke", "speed": %s}}""";
		Attacks attacks = load("fast", file.formatted("100"), "too_fast", file.formatted("100.5"), "huge", file.formatted("1e300")).attacks();
		assertEquals(100, attacks.attack(id("fast")).animation().speed());
		assertNull(attacks.attack(id("too_fast")).animation());
		assertNull(attacks.attack(id("huge")).animation());
	}
}
