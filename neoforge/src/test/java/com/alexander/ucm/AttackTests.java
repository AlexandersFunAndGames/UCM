package com.alexander.ucm;

import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Flight;
import com.alexander.ucm.editor.anim.Target;
import com.alexander.ucm.editor.anim.HitOutline;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityDimensions;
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
		attack.set(1, 0, 0, "range", 4.5F);
		attack.set(1, 0, "hitstun", 8);
		assertEquals(4.5F, attack.hit(1, 0).area().range());
		assertEquals(8, attack.hit(1, 0).hitstun());
		JsonObject expected = JsonParser.parseString(JSON.replace("\"range\": 3", "\"range\": 4.5").replace("\"crit\": true", "\"crit\": true, \"hitstun\": 8")).getAsJsonObject();
		assertEquals(expected, attack.json());
		attack.undo();
		attack.undo();
		assertFalse(attack.dirty());
		assertEquals(3, attack.hit(1, 0).area().range());
	}

	@Test
	void writesEffectsAndTiming() {
		Attack attack = attack();
		ResourceLocation sound = ResourceLocation.parse("minecraft:entity.player.attack.crit"), crit = ResourceLocation.parse("minecraft:crit");
		assertNull(attack.cooldown(30));
		assertNull(attack.length(0, 1.6));
		assertEquals(0, attack.move().length());
		assertArrayEquals(new int[] {9, 4}, attack.move().durations(1.6));
		assertNull(attack.length(Move.ATTACK_SPEED, 1.6));
		assertNull(attack.phaseSound(0, sound));
		assertNull(attack.hitEffect(1, 0, "sound", sound));
		assertNull(attack.hitEffect(1, 0, "particle", crit));
		assertNull(attack.hitFlag(1, 0, "ignore_iframes", true));
		assertNull(attack.hitFlag(1, 0, "crit", false));
		attack.interrupt(1, 0, true);
		assertNull(attack.interruptEffect(1, 0, "sound", sound));
		assertEquals(30, attack.move().cooldown());
		assertEquals("attack_speed", attack.json().get("length").getAsString());
		assertEquals(sound, attack.hitEffect(1, 0, "sound"));
		assertEquals(sound, attack.interruptEffect(1, 0, "sound"));
		assertEquals(crit, attack.hit(1, 0).particle());
		assertTrue(attack.hit(1, 0).ignoreIframes());
		assertFalse(attack.hit(1, 0).crit());
		assertNull(attack.hitEffect(1, 0, "sound", null));
		assertNull(attack.hit(1, 0).sound());
		Attack loud = new Attack(ResourceLocation.parse("ucmtest:moves/sweep"), JsonParser.parseString(JSON.replace("\"crit\": true", "\"sound\": {\"id\": \"mypack:a\", \"pitch\": 1.5}")).getAsJsonObject());
		loud.hitEffect(1, 0, "sound", sound);
		assertEquals(1.5F, loud.hit(1, 0).sound().pitch());
		assertEquals(sound, loud.hitEffect(1, 0, "sound"));
	}

	@Test
	void knowsWhatRedoBringsBack() {
		Attack attack = attack();
		ResourceLocation own = ResourceLocation.parse("ucmtest:sweep.first_person");
		attack.firstPerson(0, Attack.ownBody(own));
		assertNull(attack.nextAdded(0));
		attack.undo();
		assertEquals(own, attack.nextAdded(0));
		assertNull(attack.nextAdded(1));
		attack.redo();
		assertNull(attack.nextAdded(0));
		attack.addPhase(1);
		attack.undo();
		assertNull(attack.nextAdded(0));
	}

	@Test
	void shapesKeepTheReach() {
		Attack attack = attack();
		attack.shape(1, 0, Move.Shape.BOX);
		assertEquals(3, attack.hit(1, 0).area().size().z);
		attack.set(1, 0, 0, "size", new Vec3(2, 2, 5));
		assertEquals(new Vec3(2, 2, 5), attack.hit(1, 0).area().size());
		attack.shape(1, 0, Move.Shape.SPHERE);
		assertEquals(5, attack.hit(1, 0).area().range());
		attack.shape(1, 0, Move.Shape.ARC);
		assertEquals(90, attack.hit(1, 0).area().angle());
		assertTrue(attack.hit(1, 0).crit());
	}

	@Test
	void leavingTheBladeDropsItsPart() {
		Attack attack = attack();
		attack.shape(1, 0, Move.Shape.BLADE);
		assertNull(attack.span(1, 0, "from", 0.75F));
		attack.shape(1, 0, Move.Shape.SPHERE);
		assertEquals(Move.Shape.SPHERE, attack.hit(1, 0).area().shape());
		assertFalse(attack.json().getAsJsonArray("phases").get(1).getAsJsonObject().getAsJsonObject("hit").has("from"));
	}

	@Test
	void tinyHitsStillLoad() {
		Attack attack = new Attack(ResourceLocation.parse("ucmtest:moves/sweep"), JsonParser.parseString(JSON.replace("\"range\": 3", "\"range\": 0.0004")).getAsJsonObject());
		attack.shape(1, 0, Move.Shape.BOX);
		attack.shape(1, 0, Move.Shape.SPHERE);
		assertTrue(attack.hit(1, 0).area().range() > 0);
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
	void comboWindowToggles() {
		Attack attack = new Attack(ResourceLocation.parse("ucmtest:moves/sweep"), JsonParser.parseString(JSON.replace("\"crit\": true}}]", "\"crit\": true}}, {\"name\": \"recover\", \"duration\": 6}]")).getAsJsonObject());
		assertTrue(attack.move().phases().get(2).combo());
		assertNull(attack.flag(2, "combo", false));
		assertNull(attack.flag(1, "combo", true));
		assertNull(attack.earlyClicks(true));
		assertEquals(List.of(false, true, false), attack.move().phases().stream().map(Move.Phase::combo).toList());
		assertTrue(attack.move().earlyClicks());
		attack.flag(2, "combo", true);
		attack.flag(1, "combo", false);
		attack.earlyClicks(false);
		assertFalse(attack.dirty());
		while (attack.canUndo()) attack.undo();
		assertTrue(attack.move().phases().get(2).combo());
	}

	@Test
	void flightGoesUpAndLands() {
		Attack attack = new Attack(ResourceLocation.parse("ucmtest:moves/slam"), JsonParser.parseString("""
			{"phases": [{"name": "rise", "duration": 11, "carry": true, "movement": {"impulse": [0, 1.05, 0], "reset": true}, "hit": {"shape": "sphere", "range": 3}},
				{"name": "slam", "duration": 40, "carry": true, "land": true, "movement": {"impulse": [0, -1.8, 0], "reset": true}},
				{"name": "impact", "duration": 2}]}""").getAsJsonObject());
		Flight flight = Flight.of(attack.move(), 1.6, 3);
		assertEquals(3, flight.starts()[0]);
		assertEquals(14, flight.starts()[1]);
		assertTrue(flight.peak() > 5 && flight.peak() < 8, "peak " + flight.peak());
		assertTrue(flight.starts()[2] < 20, "landed at " + flight.starts()[2]);
		assertEquals(0, flight.spots().get(flight.starts()[2]).y);
		EntityDimensions size = EntityDimensions.scalable(0.6F, 1.8F).withEyeHeight(1.62F);
		Target taken = Target.of(Target.Run.whole(attack.move(), flight, 1.6), size, size, 1.2, (hit, phase, tick) -> List.of(), hit -> 3, Move.Hit::damage, null);
		assertEquals(flight.peak(), taken.spot(14).y, 0.1);
		assertEquals(-1, flight.phase(2));
		assertEquals(1, flight.phase(14));
		Vec3 end = flight.spots().get(14), moved = new Vec3(2, 1, -1);
		attack.push(0, new Vec3(0, 1.05, 0).add(flight.push(0, end.add(moved))));
		assertTrue(Flight.of(attack.move(), 1.6, 3).spots().get(14).distanceTo(end.add(moved)) < 0.05);
	}

	@Test
	void movementKeys() {
		Attack attack = phases("");
		List<Move.Spot> keys = List.of(new Move.Spot(0.4F, new Vec3(0, 2, 0), Easing.LINEAR), new Move.Spot(1, new Vec3(3, 2, -1), Easing.EASE_OUT_QUAD));
		assertNull(attack.path(0, keys));
		assertEquals(keys, attack.spots(0));
		Flight flight = Flight.of(attack.move(), 1.6, 0);
		assertEquals(0, flight.spots().get(2).distanceTo(new Vec3(0, 2, 0)), 1e-6);
		assertEquals(0, flight.spots().get(5).distanceTo(new Vec3(3, 2, -1)), 1e-6);
		assertEquals(3, flight.spots().get(6).x, 1e-6);
		attack.push(0, new Vec3(0, 1, 0));
		assertEquals(keys, attack.spots(0));
		assertNull(attack.path(0, List.of()));
		assertTrue(attack.spots(0).isEmpty());
	}

	@Test
	void pushTurnsIntoKeys() {
		Attack attack = phases("");
		attack.push(0, new Vec3(0.5, 0.8, 0));
		Flight before = Flight.of(attack.move(), 1.6, 0);
		assertNull(attack.path(0, before.corners(0).stream().map(tick -> new Move.Spot(tick / 5F, before.spots().get(tick), Easing.LINEAR)).toList()));
		Flight after = Flight.of(attack.move(), 1.6, 0);
		for (int tick = 0; tick <= 5; tick++) assertTrue(after.spots().get(tick).distanceTo(before.spots().get(tick)) < 0.16, "tick " + tick);
	}

	@Test
	void draggingOffTheGround() {
		Attack attack = phases("");
		Flight flight = Flight.of(attack.move(), 1.6, 0);
		assertEquals(0, flight.push(0, new Vec3(1, -3, 0)).y);
		Vec3 end = new Vec3(1, 2, 0);
		attack.push(0, flight.push(0, end));
		assertTrue(Flight.of(attack.move(), 1.6, 0).spots().get(5).distanceTo(end) < 0.05);
		attack.push(0, new Vec3(0, 0.5, 0));
		assertEquals(0.4216, Flight.of(attack.move(), 1.6, 0).spots().get(1).y, 1e-4);
	}

	@Test
	void refusesWhatTheGameWouldNotLoad() {
		Attack attack = attack();
		attack.shape(1, 0, Move.Shape.BLADE);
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
	void firstPersonVersions() {
		Attack attack = attack();
		JsonObject before = attack.json().deepCopy();
		ResourceLocation own = ResourceLocation.parse("ucmtest:sweep.first_person");
		assertEquals(Attack.BODY, attack.firstPerson(0));
		assertNull(attack.firstPerson(0, Attack.ownBody(own)));
		assertTrue(attack.move().phases().get(0).model() && attack.plays(own));
		assertNotNull(attack.firstPerson(0, Attack.ownBody(ResourceLocation.parse("ucmtest:sweep"))));
		assertNotNull(attack.firstPerson(1, Attack.ownBody(own)));
		assertEquals(Attack.ownBody(own), attack.firstPerson(0));
		assertNull(attack.firstPerson(0, Attack.HANDS));
		assertFalse(attack.move().phases().get(0).model());
		assertNull(attack.firstPerson(0, Attack.BODY));
		assertEquals(before, attack.json());
		attack.firstPerson(0, Attack.ownBody(own));
		assertNull(attack.animation(0, ResourceLocation.parse("ucmtest:stab")));
		assertFalse(attack.plays(own));
	}

	@Test
	void copiedClipIsNewUntilSaved() {
		Clip clip = new Clip(ResourceLocation.parse("ucmtest:animations/combat"), "animation.sweep", JsonParser.parseString("{\"animation_length\": 1, \"bones\": {\"head\": {\"rotation\": [5, 0, 0]}}}").getAsJsonObject());
		Clip copy = clip.copy("animation.sweep.first_person");
		assertEquals(ResourceLocation.parse("ucmtest:sweep.first_person"), copy.animation().id());
		assertTrue(copy.isNew() && copy.dirty() && !clip.dirty());
		copy.set("head", Animations.Kind.ROTATION, 0, 9, 0, 0);
		assertEquals(5, clip.value("head", Animations.Kind.ROTATION, 0)[0], 0.001F);
		copy.saved(copy.json().deepCopy());
		assertFalse(copy.isNew() || copy.dirty());
	}

	@Test
	void editsLandOnTheKey() {
		Attack attack = attack();
		attack.addKey(1, 0, 0);
		attack.set(1, 0, 0, "yaw", -60);
		attack.set(1, 0, 1, "yaw", 60);
		assertEquals(List.of(0F, 1F), attack.times(1, 0));
		assertEquals(0, attack.hit(1, 0).at(0.5F).yaw());
		assertEquals(0, attack.hit(1, 0).area().yaw());
		attack.set(1, 0, 0.5F, "offset", new Vec3(1, 0, 0));
		assertEquals(List.of(0F, 0.5F, 1F), attack.times(1, 0));
		assertEquals(0, attack.hit(1, 0).at(0.5F).yaw());
		assertEquals(new Vec3(0.5, 0, 0), attack.hit(1, 0).at(0.25F).offset());
		assertFalse(attack.moveKey(1, 0, 0.5F, 1));
		assertTrue(attack.moveKey(1, 0, 0.5F, 0.25F));
		assertEquals(List.of(0F, 0.25F, 1F), attack.times(1, 0));
		while (attack.canUndo()) attack.undo();
		assertFalse(attack.dirty());
	}

	@Test
	void lastKeyLeavesTheHitWhereItWas() {
		Attack attack = attack();
		attack.addKey(1, 0, 0.5F);
		attack.set(1, 0, 0.5F, "range", 5);
		attack.set(1, 0, 0.5F, "offset", new Vec3(0, 1, 0));
		Move.Area before = attack.hit(1, 0).at(0);
		attack.deleteKey(1, 0, 0.5F);
		assertEquals(List.of(), attack.times(1, 0));
		assertEquals(before, attack.hit(1, 0).area());
	}

	@Test
	void thrownSwapsItsFields() {
		Attack attack = attack();
		attack.addKey(1, 0, 0.5F);
		attack.span(1, 0, "before", 0.8F);
		assertNull(attack.shape(1, 0, Move.Shape.THROWN));
		assertEquals(3, attack.hit(1, 0).area().range());
		assertEquals(new Move.Thrown(1.2F, 0.8F, 0, true, false, 40, 0), attack.hit(1, 0).thrown());
		for (String field : List.of("speed", "width", "pierce", "spin", "tilt")) attack.set(1, 0, field, 2);
		attack.hitFlag(1, 0, "returns", false);
		attack.span(1, 0, "after", 1);
		assertEquals(new Move.Thrown(2, 2, 2, false, false, 2, 2), attack.hit(1, 0).thrown());
		attack.addHitbox(1);
		assertEquals("a move can only throw the weapon once", attack.shape(1, 1, Move.Shape.THROWN));
		assertEquals(Move.Shape.ARC, attack.hit(1, 1).area().shape());
		for (Move.Shape shape : List.of(Move.Shape.BOX, Move.Shape.THROWN, Move.Shape.BLADE, Move.Shape.THROWN, Move.Shape.ARC)) assertNull(attack.shape(1, 0, shape));
		assertNull(attack.hit(1, 0).thrown());
		assertEquals(3, attack.hit(1, 0).area().range());
	}

	@Test
	void shapesKeepTheKeys() {
		Attack attack = attack();
		attack.addKey(1, 0, 0);
		attack.set(1, 0, 0, "yaw", -60);
		attack.set(1, 0, 1, "range", 6);
		attack.shape(1, 0, Move.Shape.BOX);
		assertEquals(3, attack.hit(1, 0).at(0).size().z);
		assertEquals(6, attack.hit(1, 0).at(1).size().z);
		assertEquals(-60, attack.hit(1, 0).at(0).yaw());
		attack.shape(1, 0, Move.Shape.ARC);
		assertEquals(6, attack.hit(1, 0).at(1).range());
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

	@Test
	void hitboxesGoInAList() {
		Attack attack = attack();
		JsonObject single = attack.json().getAsJsonArray("phases").get(1).getAsJsonObject().getAsJsonObject("hit").deepCopy();
		assertNull(attack.addHitbox(1));
		assertEquals(2, attack.move().phases().get(1).hits().size());
		attack.set(1, 1, "damage", 2);
		attack.set(1, 1, 0, "range", 1.5F);
		assertEquals(single, hitJson(attack).get(0));
		assertEquals(2, attack.hit(1, 1).damage());
		assertEquals(1.5F, attack.hit(1, 1).area().range());
		assertEquals(3, attack.hit(1, 0).area().range());
		assertNull(attack.moveHitbox(1, 1, 0));
		assertEquals(2, attack.hit(1, 0).damage());
		assertEquals(single, hitJson(attack).get(1));
		assertNull(attack.removeHitbox(1, 0));
		assertEquals(single, attack.json().getAsJsonArray("phases").get(1).getAsJsonObject().get("hit"));
		assertNotNull(attack.removeHitbox(1, 0));
	}

	private static JsonArray hitJson(Attack attack) {
		return attack.json().getAsJsonArray("phases").get(1).getAsJsonObject().getAsJsonArray("hit");
	}

	@Test
	void newHitboxesAreArcsInFront() {
		Attack attack = attack();
		assertNull(attack.addHitbox(1));
		assertNull(attack.addHit(0));
		for (Move.Area area : List.of(attack.hit(1, 1).area(), attack.hit(0, 0).area())) {
			assertEquals(Move.Shape.ARC, area.shape());
			assertEquals(3, area.range());
			assertEquals(90, area.angle());
		}
	}

	@Test
	void keysStayOnTheirHitbox() {
		Attack attack = attack();
		attack.addHitbox(1);
		attack.addKey(1, 1, 0);
		attack.addKey(1, 1, 1);
		attack.set(1, 1, 1, "range", 5);
		assertEquals(List.of(0F, 1F), attack.times(1, 1));
		assertEquals(List.of(), attack.times(1, 0));
		assertTrue(Float.isNaN(attack.keyAt(1, 0, 1)));
		assertTrue(attack.moveKey(1, 1, 1, 0.5F));
		assertEquals(List.of(0F, 0.5F), attack.times(1, 1));
		assertEquals(5, attack.hit(1, 1).at(0.5F).range());
		attack.deleteKey(1, 1, 0);
		attack.deleteKey(1, 1, 0.5F);
		assertEquals(List.of(), attack.times(1, 1));
		assertEquals(5, attack.hit(1, 1).area().range());
		attack.shape(1, 1, Move.Shape.BOX);
		assertEquals(Move.Shape.ARC, attack.hit(1, 0).area().shape());
		assertNull(attack.interrupt(1, 1, true));
		assertNull(attack.hit(1, 0).interrupt());
		assertNotNull(attack.hit(1, 1).interrupt());
	}

	@Test
	void spansLeaveDefaultsOut() {
		Attack attack = attack();
		attack.addHitbox(1);
		assertNull(attack.span(1, 1, "after", 0.5F));
		assertEquals(0.5F, attack.hit(1, 1).after());
		assertEquals(0, attack.hit(1, 0).after());
		JsonObject before = attack.json().deepCopy();
		assertNotNull(attack.span(1, 1, "before", 0.25F));
		assertNotNull(attack.span(1, 1, "from", 0.5F));
		assertEquals(before, attack.json());
		assertNull(attack.span(1, 1, "after", 0));
		assertFalse(hitJson(attack).get(1).getAsJsonObject().has("after"));
	}

	@Test
	void copyRenamesItsOwnAnimations() {
		Attack attack = new Attack(ResourceLocation.parse("ucmtest:moves/sweep"), JsonParser.parseString("""
			{"cooldown": 3, "phases": [
				{"name": "windup", "duration": 5, "animation": "ucmtest:sweep", "first_person": {"model": "ucmtest:sweep.first_person"}},
				{"name": "swing", "duration": 2, "animation": "other:swing", "first_person": "ucmtest:sweeping",
					"branches": [{"on": "click", "move": "ucmtest:sweep"}, {"on": "click", "move": "ucmtest:jab"}]},
				{"name": "end", "duration": 2, "animation": "ucmtest:gone"}]}""").getAsJsonObject());
		Attack copy = attack.copy(ResourceLocation.parse("mypack:cleave"), id -> !id.getPath().equals("gone"));
		assertEquals(ResourceLocation.parse("mypack:moves/cleave"), copy.file());
		assertTrue(copy.dirty());
		assertEquals(JsonParser.parseString("""
			{"cooldown": 3, "phases": [
				{"name": "windup", "duration": 5, "animation": "mypack:cleave", "first_person": {"model": "mypack:cleave.first_person"}},
				{"name": "swing", "duration": 2, "animation": "other:swing", "first_person": "mypack:cleave_sweeping",
					"branches": [{"on": "click", "move": "mypack:cleave"}, {"on": "click", "move": "ucmtest:jab"}]},
				{"name": "end", "duration": 2, "animation": "ucmtest:gone"}]}"""), copy.json());
		assertEquals(ResourceLocation.parse("ucmtest:sweep"), attack.move().phases().getFirst().animation());
	}
}
