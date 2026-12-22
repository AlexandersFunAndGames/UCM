package com.alexander.ucm;

import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BranchTests {
	private static final ResourceLocation FILE = ResourceLocation.parse("test:moves/slash");

	private static List<Move.Branch> branches(String branches) {
		Move move = MoveParser.parse(FILE, JsonParser.parseString("{\"phases\": [{\"name\": \"a\", \"duration\": 4}, {\"name\": \"b\", \"duration\": 4, \"branches\": [" + branches + "]}]}"));
		assertNotNull(move);
		return move.phases().get(1).branches();
	}

	private static LoadError error(String branch) {
		List<LoadError> errors = new ArrayList<>();
		assertNull(MoveParser.parse(FILE, JsonParser.parseString("{\"phases\": [{\"name\": \"a\", \"duration\": 4}, {\"name\": \"b\", \"duration\": 4, \"branches\": [" + branch + "]}]}"), errors));
		assertEquals(1, errors.size(), errors.toString());
		return errors.getFirst();
	}

	@Test
	void everyKindParses() {
		List<Move.Branch> list = branches("""
			{"on": "hold", "if": {"held": 8}, "move": "test:heavy"},
			{"on": "click", "if": {"ground": false, "sprinting": true}, "move": "test:air_kick", "after": 0.25, "before": 0.75},
			{"on": "use", "stop": true},
			{"on": "hit", "move": "test:twist"},
			{"on": "release", "if": {"held": 4, "sneaking": true, "falling": false}, "move": "test:heavy"},
			{"on": "key_3", "if": {"recent_hits": 2, "within": 40}, "move": "test:finisher"},
			{"on": "land", "move": "test:slam"}""");
		assertEquals(7, list.size());
		assertEquals(new Move.Branch(Move.Trigger.HOLD, ResourceLocation.parse("test:heavy"), 0, 1, new Move.Conditions(null, null, null, null, 8, 0, 100)), list.get(0));
		assertEquals(new Move.Branch(Move.Trigger.CLICK, ResourceLocation.parse("test:air_kick"), 0.25F, 0.75F, new Move.Conditions(false, true, null, null, 0, 0, 100)), list.get(1));
		assertEquals(new Move.Branch(Move.Trigger.USE, null, 0, 1, Move.Conditions.NONE), list.get(2));
		assertEquals(Move.Trigger.HIT, list.get(3).on());
		assertEquals(new Move.Conditions(null, null, true, false, 4, 0, 100), list.get(4).conditions());
		assertEquals(new Move.Conditions(null, null, null, null, 0, 2, 40), list.get(5).conditions());
		assertEquals(Move.Trigger.KEY_3, list.get(5).on());
		assertEquals(Move.Trigger.LAND, list.get(6).on());
	}

	@Test
	void badBranchesSayWhere() {
		String at = "phases[1].branches[0].";
		assertEquals(at + "on", error("{\"on\": \"shout\", \"move\": \"test:a\"}").path());
		assertEquals(at + "stop", error("{\"on\": \"click\", \"move\": \"test:a\", \"stop\": true}").path());
		assertEquals("phases[1].branches[0]", error("{\"on\": \"click\"}").path());
		assertEquals(at + "before", error("{\"on\": \"click\", \"move\": \"test:a\", \"after\": 0.6, \"before\": 0.4}").path());
		assertEquals(at + "before", error("{\"on\": \"click\", \"move\": \"test:a\", \"after\": 0.5, \"before\": 0.5}").path());
		assertEquals(at + "after", error("{\"on\": \"click\", \"move\": \"test:a\", \"after\": 1.5}").path());
		assertEquals(at + "speed", error("{\"on\": \"click\", \"move\": \"test:a\", \"speed\": 2}").path());
		assertEquals(at + "if.grounded", error("{\"on\": \"click\", \"move\": \"test:a\", \"if\": {\"grounded\": true}}").path());
		assertEquals(at + "if.recent_hits", error("{\"on\": \"hit\", \"move\": \"test:a\", \"if\": {\"recent_hits\": 0}}").path());
		assertEquals(at + "if.held", error("{\"on\": \"hold\", \"move\": \"test:a\", \"if\": {\"held\": 2.5}}").path());
		assertEquals(at + "if.within", error("{\"on\": \"hit\", \"move\": \"test:a\", \"if\": {\"recent_hits\": 2, \"within\": 7.5}}").path());
		assertEquals(at + "if.within", error("{\"on\": \"hit\", \"move\": \"test:a\", \"if\": {\"within\": 20}}").path());
		assertEquals(at + "if.ground", error("{\"on\": \"click\", \"move\": \"test:a\", \"if\": {\"ground\": \"no\"}}").path());
	}

	private static List<LoadError> load(Map<String, String> files) {
		Map<ResourceLocation, JsonElement> json = new HashMap<>();
		files.forEach((file, text) -> json.put(ResourceLocation.parse(file), JsonParser.parseString(text)));
		List<LoadError> errors = new ArrayList<>();
		Moves.load(json, id -> true, id -> Map.of(), JsonOps.INSTANCE, errors);
		return errors;
	}

	@Test
	void targetsHaveToLoad() {
		String broken = "{\"phases\": [{\"name\": \"a\", \"duration\": 4, \"branches\": [{\"on\": \"click\", \"move\": \"test:gone\"}]}]}";
		String leans = "{\"phases\": [{\"name\": \"a\", \"duration\": 4, \"branches\": [{\"on\": \"hit\", \"move\": \"test:broken\"}]}]}";
		List<LoadError> errors = load(Map.of("test:moves/broken", broken, "test:moves/leans", leans,
			"test:weapons/sword", "{\"items\": [\"minecraft:iron_sword\"], \"attacks\": [\"test:broken\"], \"branches\": [{\"on\": \"key_1\", \"move\": \"test:leans\"}]}"));
		assertTrue(errors.stream().anyMatch(e -> e.path().equals("phases[0].branches[0].move") && e.message().equals("unknown move 'test:gone'")), errors.toString());
		assertTrue(errors.stream().anyMatch(e -> e.file().getPath().equals("moves/leans") && e.message().contains("failed to load")), errors.toString());
		assertTrue(errors.stream().anyMatch(e -> e.file().getPath().equals("weapons/sword")), errors.toString());

		String self = "{\"phases\": [{\"name\": \"a\", \"duration\": 4, \"branches\": [{\"on\": \"hold\", \"move\": \"test:self\"}]}]}";
		assertEquals(List.of(), load(Map.of("test:moves/self", self, "test:weapons/sword",
			"{\"items\": [\"minecraft:iron_sword\"], \"attacks\": [\"test:self\"], \"branches\": [{\"on\": \"click\", \"if\": {\"sneaking\": true}, \"move\": \"test:self\"}]}")));
	}

	@Test
	void weaponBranchesOnlyStartMoves() {
		String slash = "{\"phases\": [{\"name\": \"a\", \"duration\": 4}]}";
		for (String branch : List.of("{\"on\": \"hold\", \"move\": \"test:slash\"}", "{\"on\": \"release\", \"move\": \"test:slash\"}", "{\"on\": \"key_2\", \"stop\": true}",
			"{\"on\": \"click\", \"move\": \"test:slash\", \"after\": 0.5}")) {
			List<LoadError> errors = load(Map.of("test:moves/slash", slash, "test:weapons/sword", "{\"items\": [\"minecraft:iron_sword\"], \"attacks\": [\"test:slash\"], \"branches\": [" + branch + "]}"));
			assertEquals(1, errors.size(), branch + " " + errors);
			assertTrue(errors.getFirst().path().startsWith("branches[0]."), errors.toString());
		}
	}

	@Test
	void editorKeepsBranches() {
		JsonObject json = JsonParser.parseString("""
			{"phases": [{"name": "windup", "duration": 5, "animation": "ucmtest:sweep", "branches": [{"on": "hold", "if": {"held": 8}, "move": "test:heavy"}]},
				{"name": "swing", "duration": 2}]}""").getAsJsonObject();
		Attack attack = new Attack(ResourceLocation.parse("ucmtest:moves/sweep"), json);
		assertNull(attack.rename(0, "charge"));
		assertNull(attack.duration(0, 7));
		assertNull(attack.addPhase(0));
		assertEquals(json.getAsJsonArray("phases").get(0).getAsJsonObject().get("branches"), attack.json().getAsJsonArray("phases").get(0).getAsJsonObject().get("branches"));
		assertEquals(1, attack.move().phases().getFirst().branches().size());
	}

	private static final String SWEEP = """
		{"length": "attack_speed", "phases": [
			{"name": "windup", "duration": 5, "animation": "ucmtest:sweep"},
			{"name": "swing", "duration": 2, "hit": {"shape": "arc", "range": 3, "angle": 150, "damage": 0.8, "crit": true}}]}""";

	private static Attack sweep() {
		return new Attack(ResourceLocation.parse("ucmtest:moves/sweep"), JsonParser.parseString(SWEEP).getAsJsonObject());
	}

	private static JsonElement branchList(Attack attack) {
		return attack.json().getAsJsonArray("phases").get(1).getAsJsonObject().get("branches");
	}

	@Test
	void editingBranchesRoundTrips() {
		Attack attack = sweep();
		ResourceLocation heavy = ResourceLocation.parse("test:heavy");
		assertNull(attack.addBranch(1, -1));
		assertEquals(JsonParser.parseString("[{\"on\": \"click\", \"stop\": true}]"), branchList(attack));
		assertNull(attack.branchOn(1, 0, Move.Trigger.KEY_2));
		assertNull(attack.branchTarget(1, 0, heavy));
		assertNull(attack.branchAfter(1, 0, 0.25F));
		assertNull(attack.branchBefore(1, 0, 0.75F));
		assertNull(attack.branchState(1, 0, "ground", false));
		assertNull(attack.branchHeld(1, 0, 8));
		assertNull(attack.branchRecentHits(1, 0, 2));
		assertNull(attack.branchWithin(1, 0, 40));
		assertEquals(JsonParser.parseString("""
			[{"on": "key_2", "move": "test:heavy", "after": 0.25, "before": 0.75, "if": {"ground": false, "held": 8, "recent_hits": 2, "within": 40}}]"""), branchList(attack));
		assertEquals(new Move.Branch(Move.Trigger.KEY_2, heavy, 0.25F, 0.75F, new Move.Conditions(false, null, null, null, 8, 2, 40)), attack.move().phases().get(1).branches().getFirst());

		assertNull(attack.addBranch(1, 0));
		assertNull(attack.moveBranch(1, 1, 0));
		assertEquals(Move.Trigger.CLICK, attack.move().phases().get(1).branches().getFirst().on());
		assertNull(attack.branchTarget(1, 1, null));
		assertNull(attack.branchRecentHits(1, 1, 0));
		assertNull(attack.branchState(1, 1, "ground", null));
		assertNull(attack.branchHeld(1, 1, 0));
		assertNull(attack.branchAfter(1, 1, 0));
		assertNull(attack.branchBefore(1, 1, 1));
		assertNull(attack.branchOn(1, 1, Move.Trigger.CLICK));
		assertEquals(JsonParser.parseString("[{\"on\": \"click\", \"stop\": true}, {\"on\": \"click\", \"stop\": true}]"), branchList(attack));

		assertNull(attack.deleteBranch(1, 1));
		assertNull(attack.deleteBranch(1, 0));
		assertEquals(JsonParser.parseString(SWEEP), attack.json());
	}

	@Test
	void backwardsWindowIsRefused() {
		Attack attack = sweep();
		assertNull(attack.addBranch(1, -1));
		assertNull(attack.branchTarget(1, 0, ResourceLocation.parse("test:heavy")));
		assertNull(attack.branchBefore(1, 0, 0.5F));
		JsonElement before = branchList(attack).deepCopy();
		assertEquals("has to come after \"after\"", attack.branchAfter(1, 0, 0.5F));
		assertEquals(before, branchList(attack));
	}

	@Test
	void interruptTurnsOnTunesAndOff() {
		Attack attack = sweep();
		assertNull(attack.interrupt(1, 0, true));
		assertNull(attack.interrupt(1, 0, "damage", 2));
		assertNull(attack.interrupt(1, 0, "hitstun", 12));
		assertEquals(JsonParser.parseString("{\"damage\": 2, \"hitstun\": 12}"), attack.json().getAsJsonArray("phases").get(1).getAsJsonObject().getAsJsonObject("hit").get("interrupt"));
		assertEquals(new Move.Interrupt(2, 12, attack.hit(1, 0).interrupt().sound(), attack.hit(1, 0).interrupt().particle(), 4, 2), attack.hit(1, 0).interrupt());
		assertNull(attack.interrupt(1, 0, "damage", 1));
		assertNull(attack.interrupt(1, 0, "hitstun", 0));
		assertEquals(JsonParser.parseString("{}"), attack.json().getAsJsonArray("phases").get(1).getAsJsonObject().getAsJsonObject("hit").get("interrupt"));
		assertNull(attack.interrupt(1, 0, false));
		assertEquals(JsonParser.parseString(SWEEP), attack.json());
	}
}
