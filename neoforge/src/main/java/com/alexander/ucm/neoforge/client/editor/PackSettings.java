package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.PackMirrors;
import com.alexander.ucm.neoforge.EditorAskMirrorPayload;
import com.alexander.ucm.neoforge.EditorChangePackPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorMirrorPayload;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.mojang.blaze3d.platform.NativeImage;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

class PackSettings extends Dialog {
	private final TextField name = new TextField().setTextRegexValidator(".{0," + EditorPacks.MAX_NAME + "}");
	// (?s) because hand written descriptions can have line breaks
	private final TextField description = new TextField().setTextRegexValidator("(?s).{0," + EditorPacks.MAX_DESCRIPTION + "}");
	private final Label refused = new Label();
	private final Button save = new Button();
	private final Button choose = new Button();
	private final Button remove = new Button();
	private final UIElement picture = new UIElement();
	private final FittedScreen screen;
	private final PackIcons icons;
	private final EditorPacks.Pack pack;
	private final TextField folder = new TextField();
	private final Button copy = new Button();
	private final Button stop = new Button();
	private final Label note = new Label();
	private final UIElement mirroring = new UIElement().layout(l -> l.widthPercent(100).gapAll(3));
	private String mirrored = "";
	// the next click may overwrite
	private boolean differs;
	@Nullable
	private byte[] icon;

	PackSettings(FittedScreen screen, PackIcons icons, EditorPacks.Pack pack) {
		this.screen = screen;
		this.icons = icons;
		this.pack = pack;
		setTitle("ucm.editor.pack.settings");
		overlay.layout(l -> l.width(270));
		name.setText(pack.name(), false);
		description.setText(pack.description(), false);
		name.setTextResponder(text -> edited());
		description.setTextResponder(text -> edited());
		refused.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).layout(l -> l.widthPercent(100));
		refused.setDisplay(false);
		Runnable done = () -> {
			save.setActive(false);
			choose.setActive(false);
			EditorChangePackPayload change = new EditorChangePackPayload(pack.id(), name.getValue(), description.getValue(), icon != null);
			if (icon == null) PacketDistributor.sendToServer(change);
			else if (!PackTransfer.send(icon, change)) refuse(Component.translatable("ucm.editor.zip.busy"));
		};
		save.setText("ucm.editor.save").setOnClick(e -> done.run());
		Asks.enter(name, save, done);
		picture.layout(l -> l.width(32).height(32).flexShrink(0))
			.style(s -> s.backgroundTexture(DynamicTexture.of(() -> icon == null ? icons.of(pack) : icons.picked())));
		choose.setText("ucm.editor.pack.icon.choose").setOnClick(e -> choose());
		remove.setText("ucm.editor.pack.icon.remove").setOnClick(e -> icon(new byte[0]));
		showIcon();
		addContent(EditorScreen.field("ucm.editor.new.name", name));
		addContent(EditorScreen.field("ucm.editor.pack.description", description));
		UIElement iconRow = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4))
			.addChildren(picture, choose, remove);
		addContent(EditorScreen.field("ucm.editor.pack.icon", iconRow));
		folder.setTextResponder(text -> {
			differs = false;
			note.setDisplay(false);
			mirrorButtons();
		});
		copy.setOnClick(e -> {
			copy.setActive(false);
			PacketDistributor.sendToServer(new EditorMirrorPayload(pack.id(), folder.getValue(), differs));
		});
		stop.setText("ucm.editor.mirror.stop").setOnClick(e -> PacketDistributor.sendToServer(new EditorMirrorPayload(pack.id(), "", false)));
		Label about = new Label();
		about.setText(Component.translatable("ucm.editor.mirror.description"));
		for (Label text : new Label[] {about, note}) text.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).layout(l -> l.widthPercent(100));
		note.setDisplay(false);
		mirroring.addChildren(EditorScreen.field("ucm.editor.mirror", folder), about,
			new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).gapAll(4)).addChildren(copy, stop), note);
		// only the world's owner gets an answer
		mirroring.setDisplay(false);
		PacketDistributor.sendToServer(new EditorAskMirrorPayload(pack.id()));
		addContent(mirroring);
		addContent(refused);
		addButton(save);
		addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> close()));
	}

	void mirror(PackMirrors.State state) {
		if (!state.pack().equals(pack.id())) return;
		mirroring.setDisplay(true);
		differs = state.message().equals("ucm.editor.mirror.differs");
		if (state.ok()) mirrored = state.folder();
		// shows the folder that's asked about or used, a refused path stays as typed
		if (state.ok() || differs) folder.setText(state.folder(), false);
		note.setText(FileLabels.mirror(state));
		note.setDisplay(!state.message().isEmpty());
		mirrorButtons();
	}

	private void mirrorButtons() {
		boolean on = !mirrored.isEmpty() && folder.getValue().equals(mirrored);
		copy.setText(differs ? "ucm.editor.mirror.overwrite" : on ? "ucm.editor.mirror.now" : "ucm.editor.mirror.start");
		copy.setActive(!folder.getValue().isBlank());
		stop.setDisplay(!mirrored.isEmpty());
	}

	private void showIcon() {
		boolean any = icon == null ? pack.icon() != 0 : icon.length > 0;
		picture.setDisplay(any);
		remove.setActive(any);
	}

	private void icon(byte[] png) {
		icon = png;
		showIcon();
		edited();
	}

	// the screen only tracks one dialog, close this and reopen after
	private void choose() {
		close();
		screen.zips.pick("ucm.editor.pack.icon.title", suffixFilter(".png"), PackSettings::isPng, "ucm.editor.pack.icon.choose",
			"ucm.editor.pack.icon.limits", this::read)
			.setOnClose(() -> screen.show(this));
	}

	private static boolean isPng(File file) {
		return file.getName().toLowerCase(Locale.ROOT).endsWith(".png") && file.isFile();
	}

	private void read(File file) {
		Util.ioPool().execute(() -> {
			byte[] png;
			try (InputStream in = new FileInputStream(file)) {
				png = in.readNBytes(EditorPacks.MAX_ICON + 1);
			} catch (IOException e) {
				Constants.LOGGER.warn("Couldn't read {}", file, e);
				Minecraft.getInstance().execute(() -> refuse(Component.translatable("ucm.editor.zip.unreadable", file.getName())));
				return;
			}
			String bad = EditorPacks.badIcon(png);
			NativeImage image = bad == null ? PackIcons.read(png) : null;
			Minecraft.getInstance().execute(() -> {
				if (image == null) refuse(Component.translatable(bad == null ? "ucm.editor.pack.icon.not_png" : bad));
				else if (EditorClient.listener != screen) image.close();
				else {
					icons.pick(image);
					icon(png);
				}
			});
		});
	}

	private void edited() {
		refused.setDisplay(false);
		save.setActive(!name.getValue().isBlank());
	}

	void refuse(Component message) {
		refused.setText(message);
		refused.setDisplay(true);
		save.setActive(!name.getValue().isBlank());
		choose.setActive(true);
	}
}
