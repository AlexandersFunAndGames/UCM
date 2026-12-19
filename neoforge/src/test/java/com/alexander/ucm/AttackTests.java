package com.alexander.ucm;

import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.HitOutline;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttackTests {
	private static final String JSON = """
		{"length": "attack_speed", "phases": [
			{"name": "windup", "duration": 5, "animation": "ucmtest:sweep"},
			{"name": "swing", "duration": 2, "hit": {"shape": "arc", "range": 3, "angle": 150, "damage": 0.8, "crit": true}}]}""";

	private static Attack attack() {
		return new Attack(ResourceLocation.parse("ucmtest:moves/sweep"), JsonParser.parseString(JSON).getAsJsonObject());
	}

	@Test
	void editsOnlyTheHit() {
		Attack attack = attack();
		assertEquals(List.of(1), attack.hits());
		attack.set(1, 0, "range", 4.5F);
		attack.set(1, "hitstun", 8);
		assertEquals(4.5F, attack.hit(1).area().range());
		assertEquals(8, attack.hit(1).hitstun());
		JsonObject expected = JsonParser.parseString(JSON.replace("\"range\": 3", "\"range\": 4.5").replace("\"crit\": true", "\"crit\": true, \"hitstun\": 8")).getAsJsonObject();
		assertEquals(expected, attack.json());
		attack.undo();
		attack.undo();
		assertFalse(attack.dirty());
		assertEquals(3, attack.hit(1).area().range());
	}

	@Test
	void shapesKeepTheReach() {
		Attack attack = attack();
		attack.shape(1, Move.Shape.BOX);
		assertEquals(3, attack.hit(1).area().size().z);
		attack.set(1, 0, "size", new Vec3(2, 2, 5));
		assertEquals(new Vec3(2, 2, 5), attack.hit(1).area().size());
		attack.shape(1, Move.Shape.SPHERE);
		assertEquals(5, attack.hit(1).area().range());
		attack.shape(1, Move.Shape.ARC);
		assertEquals(90, attack.hit(1).area().angle());
		assertTrue(attack.hit(1).crit());
	}

	@Test
	void tinyHitsStillLoad() {
		Attack attack = new Attack(ResourceLocation.parse("ucmtest:moves/sweep"), JsonParser.parseString(JSON.replace("\"range\": 3", "\"range\": 0.0004")).getAsJsonObject());
		attack.shape(1, Move.Shape.BOX);
		attack.shape(1, Move.Shape.SPHERE);
		assertTrue(attack.hit(1).area().range() > 0);
	}

	@Test
	void outlineMatchesTheHit() {
		outline(new Move.Area(Move.Shape.ARC, 3, 100, Vec3.ZERO, Vec3.ZERO, 0), new Vec3(0, 0.9, 1.5));
		outline(new Move.Area(Move.Shape.ARC, 3, 360, Vec3.ZERO, Vec3.ZERO, 0), new Vec3(0, 0.9, 0));
		outline(new Move.Area(Move.Shape.BOX, 0, 90, new Vec3(1, 2, 4), Vec3.ZERO, 0), new Vec3(0, 1.62, 2));
		outline(new Move.Area(Move.Shape.SPHERE, 2, 90, Vec3.ZERO, Vec3.ZERO, 0), new Vec3(0, 1.62, 0));
		Vec3 offset = new Vec3(2, 0.5, 1);
		outline(new Move.Area(Move.Shape.ARC, 3, 100, Vec3.ZERO, offset, 90), new Vec3(-2.5, 1.4, 2));
		outline(new Move.Area(Move.Shape.BOX, 0, 90, new Vec3(1, 2, 4), offset, 90), new Vec3(-3, 2.12, 2));
		outline(new Move.Area(Move.Shape.SPHERE, 2, 90, Vec3.ZERO, offset, 90), new Vec3(-1, 2.12, 2));
	}

	private static void outline(Move.Area hit, Vec3 middle) {
		AABB self = new AABB(-0.3, 0, -0.3, 0.3, 1.8, 0.3);
		for (List<Vec3> loop : HitOutline.loops(hit, 1.62, 1.8)) {
			for (Vec3 corner : loop) {
				Vec3 in = middle.lerp(corner, 0.97), out = middle.lerp(corner, 1.03);
				assertTrue(Hits.inside(hit, new Vec3(0, 1.62, 0), 0, self, new AABB(in, in)), hit.shape() + " misses " + in);
				assertFalse(Hits.inside(hit, new Vec3(0, 1.62, 0), 0, self, new AABB(out, out)), hit.shape() + " hits " + out);
			}
		}
	}

	@Test
	void buildsASlam() {
		Attack attack = phases("");
		assertNull(attack.push(0, new Vec3(0, 1.1, 0)));
		assertNull(attack.flag(0, "reset", true));
		assertNull(attack.flag(0, "carry", true));
		assertNull(attack.addHit(0));
		assertNull(attack.addPhase(0));
		assertNull(attack.rename(1, "slam"));
		assertNull(attack.push(1, new Vec3(0, -2, 0)));
		assertNull(attack.flag(1, "land", true));
		assertNull(attack.duration(1, 40));
		assertNull(attack.steer(1, 0));
		assertNull(attack.animation(1, ResourceLocation.parse("ucmtest:dive")));
		List<Move.Phase> phases = attack.move().phases();
		assertEquals(List.of("a", "slam", "b", "c"), phases.stream().map(Move.Phase::name).toList());
		assertEquals(List.of(0, 2), attack.hits());
		assertTrue(phases.get(0).carry() && phases.get(0).movement().reset() && phases.get(1).land());
		assertEquals(new Vec3(0, -2, 0), phases.get(1).movement().impulse());
		assertEquals(0, phases.get(1).movement().input());
		assertEquals(40, phases.get(1).duration());
		assertEquals(ResourceLocation.parse("ucmtest:dive"), phases.get(1).animation());
		while (attack.canUndo()) attack.undo();
		assertFalse(attack.dirty());
	}

	@Test
	void turningThingsOffLeavesNothingBehind() {
		Attack attack = phases("");
		attack.push(0, new Vec3(1, 0, 0));
		attack.flag(0, "turn", false);
		attack.flag(0, "carry", true);
		attack.steer(0, 0.5F);
		attack.push(0, Vec3.ZERO);
		attack.flag(0, "turn", true);
		attack.flag(0, "carry", false);
		attack.steer(0, 1);
		assertFalse(attack.dirty());
	}

	@Test
	void refusesWhatTheGameWouldNotLoad() {
		Attack attack = attack();
		attack.shape(1, Move.Shape.BLADE);
		JsonObject before = attack.json().deepCopy();
		assertNotNull(attack.animation(0, null));
		assertNotNull(attack.deletePhase(0));
		assertNotNull(attack.rename(1, "windup"));
		assertNotNull(attack.rename(1, ""));
		assertEquals(before, attack.json());
		attack.undo();
		assertFalse(attack.canUndo());
		assertNotNull(attack.deletePhase(0));
		assertNull(attack.deletePhase(1));
		assertNotNull(attack.deletePhase(0));
	}

	@Test
	void newAnimationKeepsTheFirstPersonMode() {
		Attack attack = new Attack(ResourceLocation.parse("ucmtest:moves/sweep"), JsonParser.parseString(JSON.replace("\"ucmtest:sweep\"", "\"ucmtest:sweep\", \"first_person\": \"vanilla\"")).getAsJsonObject());
		assertNull(attack.animation(0, ResourceLocation.parse("ucmtest:stab")));
		assertFalse(attack.move().phases().get(0).model());
	}

	@Test
	void editsLandOnTheKey() {
		Attack attack = attack();
		attack.addKey(1, 0);
		attack.set(1, 0, "yaw", -60);
		attack.set(1, 1, "yaw", 60);
		assertEquals(List.of(0F, 1F), attack.times(1));
		assertEquals(0, attack.hit(1).at(0.5F).yaw());
		assertEquals(0, attack.hit(1).area().yaw());
		attack.set(1, 0.5F, "offset", new Vec3(1, 0, 0));
		assertEquals(List.of(0F, 0.5F, 1F), attack.times(1));
		assertEquals(0, attack.hit(1).at(0.5F).yaw());
		assertEquals(new Vec3(0.5, 0, 0), attack.hit(1).at(0.25F).offset());
		assertFalse(attack.moveKey(1, 0.5F, 1));
		assertTrue(attack.moveKey(1, 0.5F, 0.25F));
		assertEquals(List.of(0F, 0.25F, 1F), attack.times(1));
		while (attack.canUndo()) attack.undo();
		assertFalse(attack.dirty());
	}

	@Test
	void lastKeyLeavesTheHitWhereItWas() {
		Attack attack = attack();
		attack.addKey(1, 0.5F);
		attack.set(1, 0.5F, "range", 5);
		attack.set(1, 0.5F, "offset", new Vec3(0, 1, 0));
		Move.Area before = attack.hit(1).at(0);
		attack.deleteKey(1, 0.5F);
		assertEquals(List.of(), attack.times(1));
		assertEquals(before, attack.hit(1).area());
	}

	@Test
	void shapesKeepTheKeys() {
		Attack attack = attack();
		attack.addKey(1, 0);
		attack.set(1, 0, "yaw", -60);
		attack.set(1, 1, "range", 6);
		attack.shape(1, Move.Shape.BOX);
		assertEquals(3, attack.hit(1).at(0).size().z);
		assertEquals(6, attack.hit(1).at(1).size().z);
		assertEquals(-60, attack.hit(1).at(0).yaw());
		attack.shape(1, Move.Shape.ARC);
		assertEquals(6, attack.hit(1).at(1).range());
	}

	private static void border(Attack attack, int phase, double speed) {
		Move from = attack.move();
		int[] old = from.durations(speed);
		for (int ticks = 1; ticks < old[phase] + old[phase + 1]; ticks++) {
			attack.resize(from, phase, ticks, speed);
			int[] expected = old.clone();
			expected[phase] = ticks;
			expected[phase + 1] = old[phase] + old[phase + 1] - ticks;
			assertArrayEquals(expected, attack.move().durations(speed), "phase " + phase + " to " + ticks + " at speed " + speed);
		}
		attack.resize(from, phase, old[phase], speed);
		assertFalse(attack.dirty(), "dragged back at speed " + speed);
	}

	private static Attack phases(String head) {
		return attack(head, 5, 2, 6);
	}

	private static Attack attack(String head, int a, int b, int c) {
		return new Attack(ResourceLocation.parse("ucmtest:moves/sweep"), JsonParser.parseString("{" + head + """
			"phases": [{"name": "a", "duration": %s}, {"name": "b", "duration": %s, "hit": {"shape": "sphere", "range": 2}}, {"name": "c", "duration": %s}]}""".formatted(a, b, c)).getAsJsonObject());
	}

	@Test
	void bordersOnlyMoveThemselves() {
		for (int phase = 0; phase < 2; phase++) {
			border(phases(""), phase, 1.6);
			border(phases("\"length\": 31,"), phase, 1.6);
			for (double speed : new double[] {0.5, 0.9, 1.2, 1.6, 2, 4}) border(phases("\"length\": \"attack_speed\","), phase, speed);
		}
	}

	@Test
	void tinyPhasesKeepTheirBorders() {
		Attack attack = attack("\"length\": \"attack_speed\",", 5, 1, 7);
		assertArrayEquals(new int[] {2, 1, 2}, attack.move().durations(4));
		border(attack, 0, 4);
		border(attack("\"length\": \"attack_speed\",", 5, 1, 7), 1, 4);
	}

	@Test
	void everyPhaseKeepsATick() {
		Attack attack = phases("");
		attack.resize(attack.move(), 0, 50, 1.6);
		assertArrayEquals(new int[] {6, 1, 6}, attack.move().durations(1.6));
		attack.resize(attack.move(), 0, -3, 1.6);
		assertArrayEquals(new int[] {1, 6, 6}, attack.move().durations(1.6));
	}

	@Test
	void onlyTickMovesGetLonger() {
		Attack attack = phases("");
		attack.resize(attack.move(), 2, 10, 1.6);
		assertArrayEquals(new int[] {5, 2, 10}, attack.move().durations(1.6));
		Attack weighted = phases("\"length\": 20,");
		weighted.resize(weighted.move(), 2, 12, 1.6);
		assertFalse(weighted.dirty());
	}
}
