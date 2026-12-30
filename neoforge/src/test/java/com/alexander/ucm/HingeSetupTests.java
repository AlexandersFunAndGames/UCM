package com.alexander.ucm;

import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.HingeSetups;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HingeSetupTests {
	@Test
	void everyChangeIsOneStep() {
		HingeSetups setups = new HingeSetups();
		setups.on("body", true);
		setups.point("body", new Vector3f(0, 12, 0), "hips");
		setups.attach("body", "head");
		// a drag moves the point many times
		setups.startDrag();
		setups.point("body", new Vector3f(1, 12, 0), null);
		setups.point("body", new Vector3f(2, 12, 0), null);
		setups.endDrag();
		setups.on("body", true);

		setups.undo();
		assertEquals(new Vector3f(0, 12, 0), setups.point("body"));
		assertEquals("hips", setups.name("body"));
		setups.redo();
		assertEquals(new Vector3f(2, 12, 0), setups.point("body"));
		assertNull(setups.name("body"));

		setups.undo();
		setups.undo();
		assertEquals(List.of(), List.copyOf(setups.along("body")));
		setups.undo();
		assertFalse(setups.moved("body"));
		setups.undo();
		assertFalse(setups.on("body"));
		assertFalse(setups.canUndo());
		setups.redo();
		assertTrue(setups.on("body"));
	}

	@Test
	void aBoneIsAlongOrStillButNotBoth() {
		HingeSetups setups = new HingeSetups();
		setups.attach("body", "head");
		setups.hold("body", "head");
		assertEquals(List.of(), List.copyOf(setups.along("body")));
		assertEquals(List.of("head"), List.copyOf(setups.still("body")));

		setups.undo();
		assertEquals(List.of("head"), List.copyOf(setups.along("body")));
		assertEquals(List.of(), List.copyOf(setups.still("body")));
		setups.redo();

		setups.attach("body", "head");
		assertEquals(List.of(), List.copyOf(setups.still("body")));
		setups.hold("body", "head");
		setups.hold("body", "head");
		assertEquals(List.of(), List.copyOf(setups.still("body")));
		assertEquals(List.of(), List.copyOf(setups.along("body")));
	}

	@Test
	void olderStepsWaitBehindANewAnimation() {
		HingeSetups setups = new HingeSetups();
		setups.on("body", true);
		setups.on("body", false);
		Clip made = Clip.empty(Constants.id("made"), "made");
		assertEquals(0, setups.undoAtSince(made.created()));

		setups.on("body", true);
		assertEquals(setups.undoAt(), setups.undoAtSince(made.created()));
		setups.undo();
		assertEquals(0, setups.undoAtSince(made.created()));
		assertEquals(setups.undoAt(), setups.undoAtSince(0));
	}
}
