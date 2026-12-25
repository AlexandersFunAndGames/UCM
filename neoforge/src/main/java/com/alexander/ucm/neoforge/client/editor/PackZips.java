package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.PackZip;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorImportPayload;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.FileNode;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class PackZips {
	private final FittedScreen screen;
	@Nullable
	private String importing;
	private byte[] zip;

	PackZips(FittedScreen screen) {
		this.screen = screen;
	}

	void export(String pack) {
		if (unsaved(pack)) screen.say(Component.translatable("ucm.editor.zip.export_save_first"));
		else {
			screen.say(Component.translatable("ucm.editor.zip.exporting", PackPicker.name(pack, false)));
			PackTransfer.export(pack);
		}
	}

	void exported(boolean ok, String message, @Nullable Path file) {
		screen.say(Component.translatable(message, file == null ? "" : "ucm_packs/" + file.getFileName()));
		if (!ok) return;
		Guide.exported();
		Util.getPlatform().openPath(file.getParent());
	}

	void choose() {
		pick("ucm.editor.zip.import", Dialog.suffixFilter(".zip"), PackZips::isZip, "ucm.editor.zip.confirm", "ucm.editor.zip.drop_too", this::read);
	}

	Dialog pick(String title, Predicate<FileNode> kinds, Predicate<File> takes, String action, String hint, Consumer<File> read) {
		Path own = Minecraft.getInstance().gameDirectory.toPath().resolve("ucm_packs").toAbsolutePath().normalize();
		Predicate<FileNode> shown = node -> kinds.test(node)
			&& (!node.getKey().getName().startsWith(".") || own.startsWith(node.getKey().toPath()));
		File home = new File(System.getProperty("user.home"));
		if (!home.isDirectory()) home = Minecraft.getInstance().gameDirectory;
		// the dialog cannot go above its start folder
		Dialog dialog = Dialog.showFileDialog(title, home, true, new File(home, "Downloads"), shown,
			Dialog.FileFeature.OPEN_FOLDER, read);
		TextField path = dialog.select("text-field", TextField.class).findFirst().orElseThrow();
		Button confirm = dialog.select(".__confirm-button__", Button.class).findFirst().orElseThrow();
		ScrollerView tree = dialog.select("scroller-view", ScrollerView.class).findFirst().orElseThrow();
		// newer ldlib refuses typed paths outside of home
		confirm.setOnClick(e -> {
			dialog.close();
			read.accept(new File(path.getText()));
		}).setText(action).setActive(false);
		// picking in the tree does not fire the text field listeners
		dialog.addEventListener(UIEvents.TICK, e -> confirm.setActive(takes.test(new File(path.getText()))));
		dialog.overlay.layout(l -> l.maxHeightPercent(100));
		dialog.contentContainer.layout(l -> l.flexShrink(1).minHeight(0));
		tree.layout(l -> l.flexShrink(1).minHeight(30));
		dialog.addContent(text(Component.translatable(hint)));
		screen.show(dialog);
		return dialog;
	}

	void drop(List<Path> files) {
		if (files.size() == 1) read(files.getFirst().toFile());
		else screen.say(Component.translatable("ucm.editor.zip.pick"));
	}

	private void read(File file) {
		if (!isZip(file)) {
			screen.say(Component.translatable("ucm.editor.zip.pick"));
			return;
		}
		if (importing != null) {
			screen.say(Component.translatable("ucm.editor.zip.busy"));
			return;
		}
		String name = file.getName();
		importing = name;
		Util.ioPool().execute(() -> {
			byte[] bytes = null;
			String refused = "ucm.editor.zip.too_big";
			try (FileInputStream in = new FileInputStream(file)) {
				if (file.length() <= PackZip.MAX_ZIP) bytes = in.readAllBytes();
			} catch (IOException e) {
				Constants.LOGGER.warn("Couldn't read {}", file, e);
				refused = "ucm.editor.zip.unreadable";
			}
			byte[] read = bytes;
			String why = refused;
			Minecraft.getInstance().execute(() -> {
				if (EditorClient.listener != screen) return;
				if (read != null) send(name, read, EditorPacks.Choice.ASK);
				else {
					importing = null;
					screen.say(Component.translatable(why, name));
				}
			});
		});
	}

	// File and not Path, windows throws on a path with a quote or ?
	private static boolean isZip(File file) {
		return file.getName().toLowerCase(Locale.ROOT).endsWith(".zip") && file.isFile();
	}

	private void send(String name, byte[] bytes, EditorPacks.Choice choice) {
		importing = name;
		zip = bytes;
		screen.say(Component.translatable("ucm.editor.zip.importing", name));
		if (!PackTransfer.send(bytes, new EditorImportPayload(name, choice))) imported(EditorPacks.Imported.refused("", "ucm.editor.zip.busy"));
	}

	void imported(EditorPacks.Imported imported) {
		if (imported.message().equals("ucm.editor.zip.taken")) {
			if (zip != null) taken(imported.id());
			return;
		}
		importing = null;
		zip = null;
		Object names = String.join(", ", imported.shared());
		int more = imported.count() - imported.shared().size();
		if (more > 0) names = Component.translatable("ucm.editor.renamed.more", names, more);
		Component message = Component.translatable(imported.message(), names);
		if (imported.ok()) screen.opened(imported.id(), message);
		else screen.say(message);
	}

	private void taken(String pack) {
		String name = importing;
		byte[] bytes = zip;
		screen.say(Component.empty());
		Dialog ask = new Dialog();
		ask.titleBar.setDisplay(false);
		ask.overlay.layout(l -> l.width(220));
		ask.addContent(text(Component.translatable("ucm.editor.zip.taken", PackPicker.name(pack, true))));
		ask.addContent(text(Component.translatable("ucm.editor.zip.replace_note")).layout(l -> l.marginTop(4)));
		ask.addButton(new Button().setText("ucm.editor.zip.replace").setOnClick(e -> {
			ask.close();
			if (unsaved(pack)) screen.say(Component.translatable("ucm.editor.zip.replace_save_first"));
			else send(name, bytes, EditorPacks.Choice.REPLACE);
		}));
		ask.addButton(new Button().setText("ucm.editor.zip.keep_both").setOnClick(e -> {
			ask.close();
			send(name, bytes, EditorPacks.Choice.KEEP_BOTH);
		}));
		ask.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> ask.close()));
		ask.setOnClose(() -> {
			importing = null;
			zip = null;
		});
		screen.show(ask);
	}

	boolean unsaved(String pack) {
		return screen.unsaved().anyMatch(id -> EditorClient.files.stream()
			.filter(listed -> listed.id().equals(id.toString()))
			.map(listed -> listed.in(EditorClient.pack).pack())
			.findFirst().map(pack::equals).orElse(true));
	}

	private static Label text(Component text) {
		Label label = new Label();
		label.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		label.setText(text).layout(l -> l.widthPercent(100));
		return label;
	}
}
