package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.UCMClientConfig;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class GuideDialogs {
	static void offer(FittedScreen screen) {
		Dialog ask = dialog("ucm.tutorial.offer", 240);
		ask.addContent(wrapped(Component.translatable("ucm.tutorial.offer.text")));
		ask.setAutoClose(false).setOnClose(() -> {
			UCMClientConfig.TUTORIAL_OFFERED.set(true);
			if (!Guide.isRunning()) screen.say(Component.translatable("ucm.tutorial.offer.later"));
			UCMClientConfig.TUTORIAL_OFFERED.save();
		});
		ask.addButton(new Button().setText("ucm.tutorial.offer.start").setOnClick(e -> {
			Guide.go(GuideStep.CHAPTERS.getFirst());
			ask.close();
		}));
		ask.addButton(new Button().setText("ucm.tutorial.offer.no").setOnClick(e -> ask.close()));
		screen.show(ask);
	}

	static void chapters(FittedScreen screen) {
		Guide.seen();
		Dialog list = dialog("ucm.editor.start.tutorial", 270);
		ScrollerView rows = new ScrollerView();
		rows.scrollerStyle(s -> s.adaptiveHeight(true)).layout(l -> l.widthPercent(100).flexShrink(1).minHeight(30));
		rows.viewPort.layout(l -> l.paddingAll(0)).style(s -> s.background(IGuiTexture.EMPTY));
		rows.viewContainer.layout(l -> l.gapAll(2));
		list.overlay.layout(l -> l.maxHeightPercent(96));
		list.contentContainer.layout(l -> l.flexShrink(1).minHeight(0));
		list.addContent(rows);
		for (String chapter : GuideStep.CHAPTERS) {
			boolean kept = Guide.isKept(chapter);
			Label name = wrapped(Component.translatable("ucm.tutorial." + chapter).withStyle(ChatFormatting.BOLD));
			Label about = wrapped(Component.translatable(kept && !Guide.isRunning() ? "ucm.tutorial.stopped" : "ucm.tutorial." + chapter + ".about"));
			for (Label label : List.of(name, about)) label.addClass("__button_text__");
			Button pick = new Button().noText();
			pick.layout(l -> l.flex(1).heightAuto().flexDirection(FlexDirection.COLUMN).paddingAll(5).gapAll(2));
			pick.addChildren(name, about);
			pick.setOnClick(e -> {
				list.close();
				Guide.go(chapter);
			});
			UIElement row = new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4))
				.addChild(pick);
			if (kept) row.addChild(new Button().setText("ucm.tutorial.start_over").setOnClick(e -> {
				list.close();
				Guide.startOver(chapter);
			}));
			rows.addScrollViewChild(row);
		}
		if (UCMClientConfig.TUTORIAL_OFFERED.get() && !Guide.isRunning()) {
			list.addContent(wrapped(Component.translatable("ucm.tutorial.hide.back")));
			list.addButton(new Button().setText("ucm.tutorial.hide").setOnClick(e -> {
				UCMClientConfig.TUTORIAL_BUTTON.set(false);
				UCMClientConfig.TUTORIAL_BUTTON.save();
				list.close();
			}));
		}
		list.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> list.close()));
		screen.show(list);
	}

	static void link(FittedScreen screen, GuideStep.Link link) {
		if (link == GuideStep.Link.SOUNDS) {
			sounds(screen);
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (!mc.options.chatLinksPrompt().get()) {
			Util.getPlatform().openUri(link.address);
			return;
		}
		if (screen.asked().equals("link")) return;
		Runnable back = back(screen);
		Dialog ask = dialog("ucm.tutorial.link", 270);
		ask.setId("link");
		ask.addContent(wrapped(Component.literal(link.address)));
		ask.setOnClose(back);
		ask.addButton(new Button().setText("ucm.tutorial.link.open").setOnClick(e -> {
			ask.close();
			Util.getPlatform().openUri(link.address);
		}));
		ask.addButton(new Button().setText("ucm.tutorial.link.copy").setOnClick(e -> {
			ask.close();
			mc.keyboardHandler.setClipboard(link.address);
			screen.say(Component.translatable("ucm.tutorial.link.copied"));
		}));
		ask.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> ask.close()));
		screen.show(ask);
	}

	private static void sounds(FittedScreen screen) {
		if (screen.asked().equals("sounds")) return;
		SoundList list = new SoundList(screen);
		list.setOnClose(back(screen));
		screen.show(list);
		list.search.focus();
	}

	private static Runnable back(FittedScreen screen) {
		Dialog under = screen.asking() ? screen.dialog : null;
		return () -> screen.dialog = under;
	}

	public static void easings(FittedScreen screen) {
		link(screen, GuideStep.Link.EASINGS);
	}

	private static Dialog dialog(String title, int width) {
		Dialog dialog = new Dialog();
		dialog.setTitle(title);
		dialog.overlay.layout(l -> l.width(width));
		return dialog;
	}

	private static Label wrapped(Component text) {
		Label label = new Label();
		label.setText(text).textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).layout(l -> l.widthPercent(100));
		return label;
	}

	private GuideDialogs() {
	}
}
