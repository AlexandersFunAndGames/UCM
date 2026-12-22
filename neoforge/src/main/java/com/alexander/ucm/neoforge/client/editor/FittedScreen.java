package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.UCMClientConfig;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public abstract class FittedScreen extends ModularUIScreen {
	private static boolean warned;

	protected FittedScreen(UIElement root, Component title) {
		super(Themes.ui(root), title);
	}

	protected abstract void show(Dialog dialog);

	@Override
	public void added() {
		super.added();
		int own = UCMClientConfig.EDITOR_GUI_SCALE.get();
		if (own > 0) scale(own);
	}

	@Override
	public void resize(Minecraft mc, int width, int height) {
		int own = UCMClientConfig.EDITOR_GUI_SCALE.get();
		if (own > 0) scale(own);
		super.resize(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
	}

	@Override
	public void removed() {
		super.removed();
		scale(Minecraft.getInstance().options.guiScale().get());
	}

	private static void scale(int scale) {
		Minecraft mc = Minecraft.getInstance();
		mc.getWindow().setGuiScale(mc.getWindow().calculateScale(scale, mc.isEnforceUnicode()));
	}

	@Override
	public void init() {
		super.init();
		boolean auto = minecraft.options.guiScale().get() == 0 && UCMClientConfig.EDITOR_GUI_SCALE.get() == 0;
		if (warned || !auto || !UCMClientConfig.AUTO_SCALE_WARNING.get()) return;
		warned = true;
		Dialog warning = new Dialog();
		warning.setTitle("ucm.editor.auto_scale");
		Label text = new Label();
		text.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		text.setText(Component.translatable("ucm.editor.auto_scale.text")).layout(l -> l.widthPercent(100));
		warning.addContent(text);
		warning.addButton(new Button().setText("ucm.editor.auto_scale.ok").setOnClick(e -> warning.close()));
		warning.addButton(new Button().setText("ucm.editor.auto_scale.never").setOnClick(e -> {
			UCMClientConfig.AUTO_SCALE_WARNING.set(false);
			UCMClientConfig.AUTO_SCALE_WARNING.save();
			warning.close();
		}));
		show(warning);
	}
}
