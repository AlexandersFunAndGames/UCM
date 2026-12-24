package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Draft;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

final class Press {
	private final AnimationScreen screen;
	private final Stage stage;
	@Nullable
	private List<Draft> pressed;
	private int button;

	Press(AnimationScreen screen, Stage stage) {
		this.screen = screen;
		this.stage = stage;
	}

	boolean isDown() {
		return pressed != null;
	}

	void down(ModularUI in, int button) {
		ModularUI other = in == screen.getModularUI() ? stage.getModularUI() : screen.getModularUI();
		if (other != in) {
			Popup open = Popup.open();
			if (open != null && open.getModularUI() == other) open.clickedElsewhere(in.getLastHoveredElement());
			other.clearFocus();
		}
		if (pressed != null) return;
		pressed = drafts().toList();
		this.button = button;
		endDrags();
		pressed.forEach(Draft::startDrag);
	}

	void up(int button) {
		if (button == this.button) letGo();
	}

	void letGo() {
		if (pressed == null) return;
		pressed.forEach(Draft::endDrag);
		pressed = null;
		stage.thirdPerson.release();
		screen.moveKeys().release();
		screen.refreshValues();
	}

	void endDrags() {
		drafts().forEach(Draft::endDrag);
	}

	private Stream<Draft> drafts() {
		return Stream.<Draft>of(screen.clip(), screen.rows.get(), screen.attack(), screen.phasePanel.weapon()).filter(Objects::nonNull);
	}
}
