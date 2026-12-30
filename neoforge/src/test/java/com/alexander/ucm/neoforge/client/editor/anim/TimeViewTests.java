package com.alexander.ucm.neoforge.client.editor.anim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TimeViewTests {
	@Test
	void zoomsAroundTheCursorAndStaysInside() {
		TimeView view = new TimeView();
		view.span(100, 400, 4);
		float time = view.at(300);
		view.zoom(300, 3);
		assertEquals(300, view.x(time), 0.01F);
		assertEquals(1.3F, view.at(view.x(1.3F)), 0.0001F);
		view.scroll(-100);
		assertEquals(0, view.start());
		view.scroll(100);
		assertEquals(500, view.x(4), 0.01F);
		view.zoom(300, -100);
		assertEquals(0, view.start());
		assertEquals(100, view.scale(), 0.0001F);
	}

	@Test
	void zoomsUpToAQuarterSecondAcross() {
		TimeView view = new TimeView();
		view.span(0, 1920, 2);
		view.zoom(0, 100);
		assertEquals(0.25F, view.end() - view.start(), 0.0001F);
		assertEquals(8 * 1920 / 2F, view.scale(), 0.01F);
		view.fit();
		view.span(0, 1920, 0.2F);
		view.zoom(0, 100);
		assertEquals(1920 / 0.2F, view.scale(), 0.01F);
	}
}
