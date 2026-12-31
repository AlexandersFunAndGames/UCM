package com.alexander.ucm;

import com.alexander.ucm.editor.anim.FlatView;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FlatViewTests {
	@Test
	void pickingAViewAgainTurnsItAround() {
		assertEquals(FlatView.FRONT, FlatView.next(null, FlatView.FRONT));
		assertEquals(FlatView.BACK, FlatView.next(FlatView.FRONT, FlatView.FRONT));
		assertEquals(FlatView.FRONT, FlatView.next(FlatView.BACK, FlatView.FRONT));
		assertEquals(FlatView.BOTTOM, FlatView.next(FlatView.TOP, FlatView.TOP));
		assertEquals(FlatView.SIDE, FlatView.next(FlatView.TOP, FlatView.SIDE));
	}
}
