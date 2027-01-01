package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Draft;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;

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
	boolean closing;

	Press(AnimationScreen screen, Stage stage) {
		this.screen = screen;
		this.stage = stage;
	}

	boolean isDown() {
		return pressed != null;
	}

	void down(ModularUI in, int button) {
		closing = hasOpen(screen.getModularUI()) || hasOpen(stage.getModularUI());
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

	private static boolean hasOpen(ModularUI ui) {
		return ui.ui.rootElement.getChildren().stream().anyMatch(e -> e instanceof Menu || e.hasClass("__selector_dialog__"));
	}

	void up(int button) {
		// another button can still be down
		if (button == 0) stage.firstPerson.release();
		if (button == this.button) letGo();
	}

	void letGo() {
		if (pressed == null) return;
		pressed.forEach(Draft::endDrag);
		pressed = null;
		stage.thirdPerson.release();
		screen.refreshValues();
	}

	void endDrags() {
		drafts().forEach(Draft::endDrag);
	}

	private Stream<Draft> drafts() {
		// hinges first, undo compares the newest drag step with the clip
		return Stream.<Draft>of(screen.hinges.setups(), screen.clip(), screen.rows.get()).filter(Objects::nonNull);
	}
}
