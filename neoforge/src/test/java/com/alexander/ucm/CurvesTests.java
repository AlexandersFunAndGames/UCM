package com.alexander.ucm;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Curves;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CurvesTests {
	private static final ResourceLocation FILE = ResourceLocation.parse("ucmtest:animations/curves");
	private static final String BONES = """
		{"animation_length": 1, "bones": {"head": {"rotation": {
			"0": [0, 5, "q.life_time"],
			"0.5": {"pre": [10, 5, 0], "post": [40, 5, 0]},
			"1.0": [12.5, -5, 0]
		}}}}""";

	private static Clip clip() {
		return new Clip(FILE, "curves", JsonParser.parseString(BONES).getAsJsonObject());
	}

	@Test
	void pixelsAndValuesGoBothWays() {
		Curves.Range range = new Curves.Range(-10, 30);
		assertEquals(100, range.y(30, 100, 80));
		assertEquals(180, range.y(-10, 100, 80));
		assertEquals(10, range.at(range.y(10, 100, 80), 100, 80), 0.001F);
		assertEquals(-5, range.by(10, 80));
		assertEquals(10, range.grid(80, 12));
	}

	@Test
	void rangeFitsFlatAndNegativeCurves() {
		Curves.Range flat = Curves.Range.fit(0, 0, 1);
		assertEquals(-10, flat.from());
		assertEquals(10, flat.to());
		Curves.Range negative = Curves.Range.fit(-90, -30, 1);
		assertTrue(negative.from() < -90 && negative.to() > -30 && negative.to() < 0, negative.toString());
		assertEquals(new Curves.Range(-10, 50), new Curves.Range(-10, 30).grown(50));
		assertEquals(new Curves.Range(-5, 15), new Curves.Range(-10, 30).zoom(0, 0.5F, 1));
	}

	@Test
	void draggedValuesSnapAndStayPutWithoutAPull() {
		assertEquals(0, Curves.dragged(12.5F, 0.1F, 1));
		assertEquals(5.5F, Curves.dragged(12.5F, 5.4F, 1), 0.001F);
		assertEquals(0.3F, Curves.dragged(1, 0.32F, Curves.step(Kind.POSITION)), 0.001F);
		assertEquals(0.32F, Curves.dragged(1, 0.32F, 0));
	}

	@Test
	void oneAxisOfSeveralKeysMovesAndFormulasStay() {
		Clip clip = clip();
		Clip.Track track = new Clip.Track("head", Kind.ROTATION);
		Clip.Key first = new Clip.Key(track, 0), jump = new Clip.Key(track, 0.5F);
		clip.setAxis(Map.of(first, 7F, jump, 50F), 0);
		clip.setAxis(Map.of(first, 99F), 2);
		var keys = clip.json().getAsJsonObject("bones").getAsJsonObject("head").getAsJsonObject("rotation");
		assertEquals("[7,5,\"q.life_time\"]", keys.get("0").toString());
		assertEquals("{\"pre\":[20,5,0],\"post\":[50,5,0]}", keys.get("0.5").toString());
		assertEquals("[12.5,-5,0]", keys.get("1").toString());
	}

	@Test
	void theSameMouseGivesTheSameValueAfterTheRangeGrew() {
		Curves.ValueDrag drag = new Curves.ValueDrag(new Curves.Range(-10, 50));
		assertEquals(75, drag.by(20, 20, -100, 80, 1));
		assertEquals(95, drag.range().to());
		assertEquals(75, drag.by(20, 20, -100, 80, 1));
		assertEquals(95, drag.range().to());
	}

	@Test
	void nothingIsWrittenUntilTheValueMoved() {
		Clip clip = new Clip(FILE, "curves", JsonParser.parseString("""
			{"bones": {"head": {"rotation": {"0": [0, 0, 0], "0.5": {"vector": [90, 0, 0], "easing": "easeInExpo"}}}}}""").getAsJsonObject());
		Clip.Key first = new Clip.Key(new Clip.Track("head", Kind.ROTATION), 0);
		float drawn = clip.curves("head", Kind.ROTATION, new float[] {0})[0][0];
		assertTrue(drawn > 0.05F, "expo starts a little off its key");
		assertEquals(0, clip.stored(first, 0));
		assertTrue(Float.isNaN(clip().stored(new Clip.Key(new Clip.Track("head", Kind.ROTATION), 0), 2)), "formula");
		Curves.ValueDrag drag = new Curves.ValueDrag(new Curves.Range(-10, 30));
		assertTrue(Float.isNaN(drag.by(0, drawn, 0, 80, 1)));
		assertEquals(5, drag.by(0, drawn, -10, 80, 1));
		assertEquals(0, drag.by(0, drawn, 0, 80, 1), "back where it started is written");
	}

	@Test
	void aHugeValueStillHasGridLines() {
		for (Kind kind : Kind.values()) {
			Curves.Range range = Curves.Range.fit(999999999, 999999999, Curves.step(kind));
			for (int i = 0; i < 20; i++) {
				float step = range.grid(80, 14);
				assertTrue(step > 0 && range.from() + step > range.from() && range.to() > range.from(), range + " " + step);
				range = range.zoom(range.from(), 0.2F, Curves.step(kind));
			}
		}
	}

	@Test
	void curvesLeaveOutOnlyTheUnknownFormulaAxis() {
		float[][] curves = clip().curves("head", Kind.ROTATION, new float[] {0.5F, 0.75F});
		assertArrayEquals(new float[] {40, 26.25F}, curves[0], 0.001F);
		assertArrayEquals(new float[] {5, 0}, curves[1], 0.001F);
		assertTrue(Float.isNaN(curves[2][0]));
		assertTrue(clip().hasFormula("head", Kind.ROTATION, 2));
	}
}
