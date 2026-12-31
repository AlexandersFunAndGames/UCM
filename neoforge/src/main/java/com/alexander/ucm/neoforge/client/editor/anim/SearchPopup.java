package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

public abstract class SearchPopup extends Popup {
	protected final TextField search = new TextField();
	private List<String> words = List.of();

	SearchPopup() {
		Themes.roll(button);
		search.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.animator.search")));
		search.setTextResponder(text -> refill());
		search.layout(l -> l.widthPercent(100).height(16));
		list.addChild(search);
		// the opener toggles by itself, hiding first would reopen it
		list.setEnforceFocus(e -> {
			if (!onOpener() && !keepsOpen(e.relatedTarget)) hide();
		});
	}

	protected boolean onOpener() {
		return button.isSelfOrChildHover();
	}

	protected boolean keepsOpen(@Nullable UIElement focus) {
		return false;
	}

	protected int hover() {
		return EditorTheme.current().lane;
	}

	protected abstract void refill();

	void name(Component name) {
		button.setText(name);
	}

	@Override
	public void show() {
		super.show();
		search.setText("", false);
		refill();
		search.focus();
	}

	protected void split() {
		words = List.of(search.getText().toLowerCase(Locale.ROOT).split(" "));
	}

	protected boolean matches(String text) {
		return matchesLower(text.toLowerCase(Locale.ROOT));
	}

	protected boolean matchesLower(String text) {
		return words.stream().allMatch(text::contains);
	}
}
