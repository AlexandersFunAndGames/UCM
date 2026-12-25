package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.script.ValueType;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;

import javax.annotation.Nullable;
import java.util.function.Consumer;

interface BlockHost {
	void prompt(String title, String value, String regex, Consumer<String> onDone);

	void ask(Dialog dialog);

	Label status();

	void blocksEdited(boolean moved);

	Palette palette();

	@Nullable
	default ValueType fieldType() {
		return null;
	}

	default void readOnlyMenu(TreeBuilder.Menu menu) {
	}

	default void openOverride(String fileId, String text) {
	}

	default void addEntries() {
	}
}
