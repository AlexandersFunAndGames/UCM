package com.alexander.ucm.neoforge.client.editor;

import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.utils.UIElementProvider;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Tuple;

import javax.annotation.Nullable;

// a menu that a second click on its button closes
public class ButtonMenu extends Menu<Tuple<IGuiTexture, Component>, Runnable> {
	@Nullable
	private final UIElement button;
	private boolean gone;

	public ButtonMenu(TreeBuilder.Menu items, UIElementProvider<Tuple<IGuiTexture, Component>> provider, @Nullable UIElement button) {
		super(items.build(), provider);
		this.button = button;
	}

	// null for right click menus
	@Nullable
	public static UIElement pressed(ModularUI ui) {
		UIElement at = ui.getLastHoveredElement();
		while (at != null && !(at instanceof Button)) at = at.getParent();
		return at;
	}

	// false when the click was there to close it
	public boolean show(UIElement root) {
		if (button != null) {
			for (UIElement child : root.getChildren()) {
				if (child instanceof ButtonMenu shown && shown.button == button) {
					shown.close();
					return false;
				}
			}
		}
		root.addChild(this);
		return true;
	}

	@Override
	public void close() {
		gone = true;
		super.close();
	}

	// or pressing the button closes it and the click opens it again
	@Override
	protected void onBlur(UIEvent event) {
		if (!gone && button != null && button.isSelfOrChildHover()) focus();
		else super.onBlur(event);
	}
}
