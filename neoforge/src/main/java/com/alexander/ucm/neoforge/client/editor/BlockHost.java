package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.script.ValueType;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

interface BlockHost {
	void prompt(String title, String value, String regex, Consumer<String> onDone);

	void ask(Dialog dialog);

	Label status();

	void blocksEdited(boolean moved);

	Palette palette();

	// custom ones the formula query picker offers after the built in ones
	default Map<String, Component> queries() {
		return Map.of();
	}

	default List<Completion> names(boolean temp) {
		return List.of();
	}

	@Nullable
	default ValueType fieldType() {
		return null;
	}

	default String hint() {
		return "ucm.animator.rows.block.hint";
	}

	default void readOnlyMenu(TreeBuilder.Menu menu) {
	}

	default void openOverride(String fileId, String text) {
	}

	default void addEntries() {
	}
}
