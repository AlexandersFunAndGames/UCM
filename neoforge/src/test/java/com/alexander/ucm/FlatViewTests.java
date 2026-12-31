package com.alexander.ucm;

import com.alexander.ucm.editor.anim.FlatView;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlatViewTests {
	@Test
	void pickingAViewAgainTurnsItAround() {
		assertEquals(FlatView.FRONT, FlatView.next(null, FlatView.FRONT));
		assertEquals(FlatView.BACK, FlatView.next(FlatView.FRONT, FlatView.FRONT));
		assertEquals(FlatView.FRONT, FlatView.next(FlatView.BACK, FlatView.FRONT));
		assertEquals(FlatView.BOTTOM, FlatView.next(FlatView.TOP, FlatView.TOP));
		assertEquals(FlatView.SIDE, FlatView.next(FlatView.TOP, FlatView.SIDE));
		assertEquals(FlatView.SIDE, FlatView.next(FlatView.OTHER_SIDE, FlatView.OTHER_SIDE));
	}

	@Test
	void eachViewLooksDownItsOwnAxis() {
		looks(FlatView.FRONT, 0, 0, 1);
		looks(FlatView.BACK, 0, 0, -1);
		looks(FlatView.SIDE, -1, 0, 0);
		looks(FlatView.OTHER_SIDE, 1, 0, 0);
		looks(FlatView.TOP, 0, 1, 0);
		looks(FlatView.BOTTOM, 0, -1, 0);
	}

	private static void looks(FlatView view, int x, int y, int z) {
		assertTrue(view.axis().equals(new Vector3f(x, y, z), 0.001F), view + " " + view.axis());
	}
}
