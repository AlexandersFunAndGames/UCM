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
}
