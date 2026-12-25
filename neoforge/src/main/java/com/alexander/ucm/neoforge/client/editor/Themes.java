package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.texture.VanillaSpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.gui.util.ITreeNode;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Tuple;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

public final class Themes {
	private static final IGuiTexture RAISED = VanillaSpriteTexture.of("widget/button");
	private static final IGuiTexture RAISED_DARK = VanillaSpriteTexture.of("widget/button").setColor(0xFF8C8C96);
	public static final ResourceLocation SHEET = Constants.id("textures/gui/editor.png");
	public static final IGuiTexture REMOVE = icon(80, 0, 32, 16), ADD = icon(96, 0, 48, 16), UP = icon(0, 16, 64, 16), DOWN = icon(16, 16, 80, 16),
		POP_OUT = icon(0, 32, 96, 16), PUT_BACK = icon(16, 32, 112, 16), PREVIEW = icon(32, 32, 48, 32), PREVIEW_ON_BLUE = SpriteTexture.of(SHEET).setSprite(48, 32, 10, 10),
		PLAY = icon(64, 32, 80, 32), PLAY_ON_BLUE = SpriteTexture.of(SHEET).setSprite(80, 32, 10, 10);
	public static final IGuiTexture DIM = new ColorRectTexture(0x80000000);

	private static IGuiTexture icon(int u, int v, int flatU, int flatV) {
		SpriteTexture white = SpriteTexture.of(SHEET).setSprite(u, v, 10, 10);
		SpriteTexture dark = SpriteTexture.of(SHEET).setSprite(flatU, flatV, 10, 10).setColor(EditorTheme.LIGHT.text);
		return DynamicTexture.of(() -> EditorTheme.current() == EditorTheme.LIGHT ? dark : white);
	}

	public static ModularUI ui(UIElement root) {
		ModularUI ui = ModularUI.of(UI.of(root, sheets()));
		ui.getTaffyTree().enableRounding();
		return ui;
	}

	public static boolean isEditor(UIElement element) {
		ModularUI ui = element.getModularUI();
		return ui != null && ui.ui.rootElement.hasClass("ucm_editor");
	}

	public static Button windowButton(IGuiTexture icon, Runnable click) {
		Button button = new Button();
		button.noText().addPreIcon(icon).layout(l -> l.width(14)).addEventListener(UIEvents.CLICK, e -> {
			if (e.button == GLFW.GLFW_MOUSE_BUTTON_LEFT) click.run();
		});
		return button;
	}

	public static Button button(BooleanSupplier whole, Runnable changed) {
		Button button = new Button();
		label(button, whole.getAsBoolean());
		button.setOnClick(e -> {
			UCMClientConfig.EDITOR_THEME.set(EditorTheme.current().next());
			UCMClientConfig.EDITOR_THEME.save();
			var styles = button.getModularUI().getStyleEngine();
			styles.clearAllStylesheets();
			styles.addStylesheets(sheets());
			label(button, whole.getAsBoolean());
			changed.run();
		});
		return button;
	}

	public static void label(Button button, boolean whole) {
		Component name = Component.translatable("ucm.editor.theme." + EditorTheme.current().name().toLowerCase(Locale.ROOT));
		Component style = Component.translatable("ucm.editor.theme", name), next = Component.translatable("ucm.editor.theme.tooltip");
		button.setText(whole ? style : name).style(s -> s.tooltips(whole ? new Component[] {next} : new Component[] {style, next}));
	}

	public static IGuiTexture picked() {
		return switch (EditorTheme.current()) {
			case MINECRAFT -> RAISED;
			case DEEPSLATE -> RAISED_DARK;
			default -> new ColorRectTexture(EditorTheme.current().pickedLane);
		};
	}

	public static IGuiTexture menuHover(ITreeNode<Tuple<IGuiTexture, Component>, Runnable> item) {
		return TreeBuilder.Menu.isCrossLine(item.getKey()) ? IGuiTexture.EMPTY : new ColorRectTexture(EditorTheme.current().pickedLane);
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
