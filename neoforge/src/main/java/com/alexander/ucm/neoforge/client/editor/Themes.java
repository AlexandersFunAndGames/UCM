package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.UCMClientConfig;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

public final class Themes {
	public static ModularUI ui(UIElement root) {
		return ModularUI.of(UI.of(root, sheets()));
	}

	public static Button button(Runnable changed) {
		Button button = new Button();
		button.setText(name()).style(s -> s.tooltips(Component.translatable("ucm.editor.theme.tooltip")));
		button.setOnClick(e -> {
			UCMClientConfig.EDITOR_THEME.set(EditorTheme.current().next());
			UCMClientConfig.EDITOR_THEME.save();
			var styles = button.getModularUI().getStyleEngine();
			styles.clearAllStylesheets();
			styles.addStylesheets(sheets());
			button.setText(name());
			changed.run();
		});
		return button;
	}

	private static String name() {
		return "ucm.editor.theme." + EditorTheme.current().name().toLowerCase(Locale.ROOT);
	}

	private static List<Stylesheet> sheets() {
		return EditorTheme.current().sheets.stream().map(StylesheetManager.INSTANCE::getStylesheetSafe).toList();
	}

	public static void mark(Button button, boolean on) {
		if (on) button.addClass("__confirm-button__");
		else button.removeClass("__confirm-button__");
	}

	private Themes() {
	}
}
