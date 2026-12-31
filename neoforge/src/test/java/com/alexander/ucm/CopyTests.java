package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.state.States;
import com.alexander.ucm.anim.GeckoJson;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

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

class CopyTests {
	private static final ResourceLocation FILE = ResourceLocation.parse("ucm:animations/golem"), OTHER = ResourceLocation.parse("ucm:animations/zombie");
	private static final Original ATTACK = new Original(ResourceLocation.parse("somemod:animations/golem.animation.json"), "Attack 1");
	private static final String OF = "\"copy_of\": {\"file\": \"somemod:animations/golem.animation.json\", \"animation\": \"Attack 1\"}";

	private static JsonObject json(String text) {
		return JsonParser.parseString(text).getAsJsonObject();
	}

	private static JsonObject file(String name, String animation) {
		return json("{\"animations\": {\"" + name + "\": " + animation + "}}");
	}

	private static List<String> errors(String animation) {
		List<LoadError> errors = new ArrayList<>();
		Animations.load(Map.of(FILE, file("a", animation)), errors);
		return errors.stream().map(error -> error.path() + " " + error.message()).toList();
	}

	private static JsonElement rotation(JsonObject animation) {
		return animation.getAsJsonObject("bones").getAsJsonObject("arm").get("rotation");
	}

	private static JsonElement copied(String rotation, Set<String> unknown) {
		return rotation(GeckoJson.copy(json("{\"bones\": {\"arm\": {\"rotation\": " + rotation + "}}}"), ATTACK, unknown));
	}

	private static JsonElement copied(String rotation) {
		Set<String> unknown = new TreeSet<>();
		JsonElement copied = copied(rotation, unknown);
		assertEquals(Set.of(), unknown);
		return copied;
	}

	@Test
	void copyFields() {
		Animation copy = Animations.parse(FILE, "a", json("{" + OF + ", \"replaces_original\": true}"));
		assertEquals(ATTACK, copy.copyOf());
		assertTrue(copy.replaces());
		assertFalse(Animations.parse(FILE, "a", json("{" + OF + "}")).replaces());
		assertEquals(1, errors("{\"replaces_original\": true}").size());
		assertEquals(1, errors("{" + OF + ", \"replaces_original\": \"yes\"}").size());
		assertTrue(errors("{\"copy_of\": {\"file\": \"No Good\", \"animation\": \"a\"}}").getFirst().startsWith("animations.a.copy_of"),
			errors("{\"copy_of\": \"a\"}").toString());
	}

	@Test
	void onlyOneCopyReplaces() {
		String on = "{" + OF + ", \"replaces_original\": true}";
		List<LoadError> errors = new ArrayList<>();
		Map<Animation, JsonObject> replacing = new HashMap<>();
		Map<ResourceLocation, Animation> loaded = Animations.load(Map.of(FILE, file("first", on), OTHER, file("second", on)), errors, replacing);
		assertEquals(Set.of(ResourceLocation.parse("ucm:first")), loaded.keySet());
		assertEquals(Map.of(loaded.get(ResourceLocation.parse("ucm:first")), json(on)), replacing);
		assertEquals(1, errors.size());
		assertEquals(OTHER, errors.getFirst().file());
		assertTrue(errors.getFirst().message().contains("ucm:first"), errors.getFirst().message());

		errors.clear();
		replacing.clear();
		loaded = Animations.load(Map.of(FILE, file("first", "{" + OF + "}"), OTHER, file("second", on)), errors, replacing);
		assertEquals(2, loaded.size());
		assertEquals(List.of(), errors);
		assertEquals(Set.of(loaded.get(ResourceLocation.parse("ucm:second"))), replacing.keySet());
	}

	@Test
	void oneCopyPerState() {
		String plain = "{" + OF + ", \"replaces_original\": true}";
		String rage = "{" + OF + ", \"replaces_original\": true, \"state\": \"ucm:rage\"}";
		List<LoadError> errors = new ArrayList<>();
		assertEquals(2, Animations.load(Map.of(FILE, file("first", plain), OTHER, file("second", rage)), errors).size());
		assertEquals(List.of(), errors);
		assertEquals(1, Animations.load(Map.of(FILE, file("first", rage), OTHER, file("second", rage)), errors).size());
		assertEquals("animations.second.replaces_original", errors.getFirst().path());
		assertTrue(errors("{" + OF + ", \"state\": \"ucm:rage\"}").getFirst().startsWith("animations.a.state "));
		Animation named = Animations.parse(ResourceLocation.parse("mypack:animations/golem"), "a",
			json("{" + OF + ", \"replaces_original\": true, \"state\": \"rage\"}"));
		assertEquals(ResourceLocation.parse("mypack:rage"), named.state());
	}

	@Test
	void newestStateOnWins() {
		ResourceLocation rage = ResourceLocation.parse("ucm:rage"), calm = ResourceLocation.parse("ucm:calm");
		Map<ResourceLocation, String> copies = new HashMap<>(Map.of(rage, "raging", calm, "calm"));
		copies.put(null, "plain");
		assertEquals("plain", Animation.pick(copies, Map.of()));
		assertEquals("plain", Animation.pick(copies, Map.of(ResourceLocation.parse("ucm:other"), new States.On(-1, 9))));
		assertEquals("raging", Animation.pick(copies, Map.of(rage, new States.On(-1, 5))));
		assertEquals("calm", Animation.pick(copies, Map.of(rage, new States.On(-1, 5), calm, new States.On(20, 8))));
		assertEquals("raging", Animation.pick(copies, Map.of(rage, new States.On(-1, 9), calm, new States.On(20, 8))));
		copies.remove(null);
		assertNull(Animation.pick(copies, Map.of()));
	}

	@Test
	void unknownStateOfACopy() {
		Scripts scripts = Scripts.load(Map.of(FILE, (JsonElement) file("a", "{" + OF + ", \"replaces_original\": true, \"state\": \"ucm:rage\"}")), Side.SERVER, null);
		assertEquals("animations.a.state", scripts.errors().getFirst().path());
	}

	@Test
	void copyKeepsTheRest() {
		JsonObject original = json("{\"loop\": \"loop\", \"animation_length\": 2, \"sound_effects\": {\"0.5\": {\"effect\": \"roar\"}}, \"bones\": {}}"),
			before = original.deepCopy();
		JsonObject copy = GeckoJson.copy(original, ATTACK, new TreeSet<>());
		assertEquals(before, original);
		assertEquals(original.get("sound_effects"), copy.get("sound_effects"));
		Animation animation = Animations.parse(FILE, "a", copy);
		assertEquals(Animation.Loop.LOOP, animation.loop());
		assertEquals(2, animation.length());
		assertEquals(ATTACK, animation.copyOf());
		assertTrue(animation.override());
		assertFalse(animation.replaces());
	}

	@Test
	void keysReadLikeGeckoLib() {
		assertEquals(json("{\"1\": {\"vector\": [1, 2, 3], \"easing\": \"catmullrom\"}}"),
			copied("{\"1\": {\"post\": {\"vector\": [1, 2, 3]}, \"lerp_mode\": \"catmullrom\"}}"));
		assertEquals(json("{\"1\": {\"vector\": [1, 2, 3], \"easing\": \"step\", \"easingArgs\": [5]}}"),
			copied("{\"1\": {\"vector\": [1, 2, 3], \"easing\": \"step\", \"easingArgs\": [5], \"lerp_mode\": \"catmullrom\"}}"));
		assertEquals(json("{\"1\": {\"pre\": [0, 0, 0], \"post\": [1, 2, 3]}}"),
			copied("{\"1\": {\"pre\": {\"vector\": [0, 0, 0]}, \"post\": [1, 2, 3], \"lerp_mode\": \"catmullrom\", \"easing\": \"easeOutQuad\"}}"));
		assertEquals(JsonParser.parseString("[1, 2, 3]"), copied("{\"vector\": [1, 2, 3], \"easing\": \"easeOutQuad\"}"));
		Set<String> unknown = new TreeSet<>();
		assertEquals(json("{\"1\": {\"vector\": [1, 2, 3]}}"), copied("{\"1\": {\"vector\": [1, 2, 3], \"easing\": \"easeSideways\"}}", unknown));
		assertEquals(Set.of("easeSideways"), unknown);
	}

	// geckolib drops the whole animation for a "-" formula and reads nan as an unset variable
	@Test
	void brokenFormulas() {
		assertEquals(json("{\"0\": [0, 1, \"-q.anim_time\"], \"1\": {\"vector\": [0, 0, 0], \"easing\": \"step\"}}"),
			copied("{\"0\": [\"-\", 1, \"-q.anim_time\"], \"1\": {\"vector\": [\" - \", \"-\", 0], \"easing\": \"step\"}}"));
		JsonObject animation = GeckoJson.copy(json("{\"bones\": {\"arm\": {\"scale\": {\"0\": [\"-(NaN-(math.sin(90) * 3))\", \"20 * -4 -NaN\", 0]}}}}"),
			ATTACK, new TreeSet<>());
		Vector3f out = new Vector3f();
		Animations.parse(FILE, "a", animation).bones().get("arm").scale().sample(0, new MolangContext(), out);
		assertEquals(new Vector3f(3, -80, 0), out);
	}

	@Test
	void geckoLibGetsTwoKeys() {
		JsonObject split = GeckoJson.toGecko(json("""
				{"bones": {"arm": {"rotation": {"0": [0, 0, 0], "1": {"pre": [1, 1, 1], "post": [2, 2, 2], "easing": "easeInQuad"}}}}}"""));
		assertEquals(json("{\"0\": [0, 0, 0], \"0.999\": {\"vector\": [1, 1, 1], \"easing\": \"easeInQuad\"}, \"1\": [2, 2, 2]}"), rotation(split));
	}

	@Test
	void geckoLibGetsThreeNumbers() {
		Clip clip = new Clip(FILE, "a", json("{\"animation_length\": 1, \"bones\": {\"arm\": {\"scale\": 1.5}}}"));
		clip.set("arm", Animations.Kind.SCALE, 0.5F, 1, 2, 3);
		assertEquals(json("{\"0\": [1.5, 1.5, 1.5], \"0.5\": [1, 2, 3]}"),
			GeckoJson.toGecko(clip.json()).getAsJsonObject("bones").getAsJsonObject("arm").get("scale"));
		JsonObject keys = json("{\"bones\": {\"arm\": {\"scale\": {\"0\": {\"vector\": 2, \"easing\": \"step\"}, \"1\": {\"pre\": 1, \"post\": {\"vector\": 2}}}}}}");
		assertEquals(json("{\"0\": {\"vector\": [2, 2, 2], \"easing\": \"step\"}, \"1\": {\"pre\": [1, 1, 1], \"post\": [2, 2, 2]}}"),
			GeckoJson.toGecko(keys).getAsJsonObject("bones").getAsJsonObject("arm").get("scale"));
	}

	// Float.parseFloat accepts all of these as a key time
	@Test
	void oddKeyTimes() {
		String key = "{\"pre\": [1, 1, 1], \"post\": [2, 2, 2], \"easing\": \"easeInQuad\"}",
			at1 = "{\"0.999\": {\"vector\": [1, 1, 1], \"easing\": \"easeInQuad\"}, \"1\": [2, 2, 2]}";
		for (String time : List.of("1f", " 1", "1.0", "1e0"))
			assertEquals(json(at1), rotation(GeckoJson.toGecko(json("{\"bones\": {\"arm\": {\"rotation\": {\"" + time + "\": " + key
				+ "}}}}"))), time);
		assertEquals(json("{\"0\": [2, 2, 2]}"), rotation(GeckoJson.toGecko(json("{\"bones\": {\"arm\": {\"rotation\": {\"1e-999999999\": " + key
			+ "}}}}"))));
	}

	// geckolib ends a 0 length animation right away, a single pose needs no length
	@Test
	void zeroLength() {
		assertEquals(0, GeckoJson.toGecko(json("{\"animation_length\": 0, \"bones\": {}}")).get("animation_length").getAsInt());
		Clip pose = new Clip(FILE, "a", json("{\"bones\": {\"arm\": {\"rotation\": [1, 2, 3]}}}"));
		pose.set("arm", Animations.Kind.ROTATION, 0, 4, 5, 6);
		assertFalse(GeckoJson.toGecko(pose.json()).has("animation_length"));
	}

	@Test
	void copiesPlayLikeTheRest() {
		String bones = "\"bones\": {\"arm\": {\"scale\": {\"0\": [0, 0, 0], \"1\": [1, 1, 1], "
			+ "\"2\": {\"vector\": [3, 3, 3], \"easing\": \"catmullrom\"}, \"3\": {\"vector\": [4, 4, 4], \"easing\": \"easeInQuint\"}}}}}";
		for (String start : List.of("{", "{" + OF + ", ")) {
			Animation.Channel scale = Animations.parse(FILE, "a", json(start + bones)).bones().get("arm").scale();
			assertEquals(2, at(scale, 1.5F), 1e-4);
			assertEquals(3.03125F, at(scale, 2.5F), 1e-4);
		}
	}

	// geckolib splines only see pre of a split key, our own animations keep the key before
	@Test
	void curveAfterASplitKey() {
		String keys = """
				{"0": [0, 0, 0], "1": {"pre": [1, 1, 1], "post": [1, 1, 1]}, "2": {"vector": [3, 3, 3], "easing": "catmullrom"}, "3": [4, 4, 4]}""";
		JsonObject own = json("{\"bones\": {\"arm\": {\"scale\": " + keys + "}}}");
		assertEquals(2, at(Animations.parse(FILE, "a", own).bones().get("arm").scale(), 1.5F), 1e-4);
		assertEquals(1.9375F, at(Animations.parse(FILE, "a", GeckoJson.copy(own, ATTACK, new TreeSet<>())).bones().get("arm").scale(), 1.5F), 1e-4);
	}

	private static float at(Animation.Channel channel, float seconds) {
		Vector3f out = new Vector3f();
		channel.sample(seconds, new MolangContext(), out);
		return out.x;
	}

	@Test
	void switchIsOneStep() {
		Clip original = new Clip(ATTACK.file(), "attack", GeckoJson.copy(json("{\"animation_length\": 1, \"bones\": {}}"), ATTACK, new TreeSet<>()));
		Clip copy = original.copy(FILE, "animation.golem_attack");
		assertTrue(copy.isNew() && copy.dirty() && !original.dirty());
		assertEquals(ResourceLocation.parse("ucm:golem_attack"), copy.animation().id());
		copy.replaces(true);
		assertTrue(copy.animation().replaces());
		copy.undo();
		assertFalse(copy.animation().replaces() || copy.canUndo());
		copy.redo();
		copy.replaces(false);
		assertEquals(ATTACK, copy.animation().copyOf());
		assertEquals(original.json(), copy.json());
	}

	@Test
	void walkFromNothing() {
		Original walk = new Original(ResourceLocation.parse("minecraft:zombie"), "walk");
		String made = Clip.replacing(OTHER, "animation.shamble", walk, 0.5F).json().toString();
		List<LoadError> errors = new ArrayList<>();
		Map<ResourceLocation, Animation> loaded = Animations.load(Map.of(OTHER, file("animation.shamble", made)), errors);
		assertEquals(List.of(), errors);
		Animation shamble = loaded.get(ResourceLocation.parse("ucm:shamble"));
		assertTrue(shamble.replaces());
		assertEquals(walk, shamble.copyOf());
		assertEquals(Animation.Loop.LOOP, shamble.loop());
		assertEquals(0.5F, shamble.length());
		assertEquals(Set.of(), shamble.queries());
		assertEquals(shamble, Animation.replacement(loaded.values().stream(), walk));
		assertNull(Animation.replacement(loaded.values().stream(), new Original(walk.file(), "idle")));
		Animations.load(Map.of(OTHER, file("animation.shamble", made), FILE, file("animation.other", made)), errors);
		assertEquals(1, errors.size());
	}

	@Test
	void standingFadesWithSteps() {
		Original idle = new Original(ResourceLocation.parse("minecraft:cow"), "idle");
		JsonObject made = Clip.replacing(OTHER, "animation.graze", idle, 2).json();
		JsonObject copied = json("{\"loop\": true, \"copy_of\": {\"file\": \"minecraft:cow\", \"animation\": \"idle\"}, \"replaces_original\": true}");
		assertWeights(made, 0, 0.5F, 1);
		assertWeights(copied, 1, 1, 1);
	}

	// at full walk, half and still
	private static void assertWeights(JsonObject animation, float full, float half, float still) {
		Animation standing = Animations.parse(OTHER, "animation.graze", animation);
		assertEquals(full, standing.standingWeight(1));
		assertEquals(half, standing.standingWeight(0.5F));
		assertEquals(still, standing.standingWeight(0));
		assertEquals(full, standing.standingWeight(1.5F));
	}
}
