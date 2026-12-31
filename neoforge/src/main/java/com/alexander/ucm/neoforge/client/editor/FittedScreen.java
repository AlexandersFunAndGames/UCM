package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.PackMirrors;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorOverwriteCopyPayload;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.editor.anim.Popup;
import com.alexander.ucm.script.compile.LoadError;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

public abstract class FittedScreen extends ModularUIScreen implements EditorClient.Listener {
	private static boolean warned;

	protected final Button tutorial = new Button();
	protected final PackZips zips = new PackZips(this);
	private final GuideBox guide = new GuideBox(this);
	@Nullable
	protected Dialog dialog;
	// not asked about again until the editor is reopened
	private final Set<PackMirrors.State> keptCopies = new HashSet<>();
	private boolean moving;

	protected FittedScreen(UIElement root, Component title) {
		super(Themes.ui(root), title);
		tutorial.setText("ucm.editor.start.tutorial").setOnClick(e -> GuideDialogs.chapters(this)).setId("tutorial");
		tutorial.setDisplay(UCMClientConfig.TUTORIAL_BUTTON.get());
	}

	protected abstract void show(Dialog dialog);

	protected abstract void leave(Runnable then);

	protected abstract void gone();

	protected abstract FittedScreen fresh();

	protected abstract void say(Component message);

	protected abstract Stream<ResourceLocation> unsaved();

	protected abstract void opened(String pack, Component message);

	@Override
	public void deleted(EditorPacks.Deleted deleted) {
		boolean lostUnsaved = deleted.ok() && EditorClient.isListed(EditorClient.packs)
			&& unsaved().anyMatch(id -> EditorClient.files.stream().noneMatch(file -> file.id().equals(id.toString())));
		String message = deleted.message() + (lostUnsaved ? ".unsaved" : "");
		say(Component.translatable(message, PackPicker.plain(deleted.name()), PackPicker.name(EditorClient.pack, false)));
	}

	@Override
	public void exported(boolean ok, String message, @Nullable Path file) {
		zips.exported(ok, message, file);
	}

	@Override
	public void imported(EditorPacks.Imported imported) {
		zips.imported(imported);
	}

	@Override
	public void mirror(PackMirrors.State state) {
		if (!state.message().isEmpty()) say(FileLabels.mirror(state));
	}

	protected static Component withCopies(Component message, EditorFiles.Result result) {
		MutableComponent all = message.copy();
		result.copied().forEach(state -> all.append(" \u00b7 ").append(FileLabels.mirror(state)));
		return all;
	}

	protected void askAboutCopies(EditorFiles.Result result) {
		// another dialog can hold unsaved text, the status names the files too
		if (asking()) return;
		result.copied().stream().filter(state -> state.message().equals(PackMirrors.CHANGED) && !keptCopies.contains(state)).findFirst().ifPresent(state -> {
			Component question = FileLabels.mirror(new PackMirrors.State(state.pack(), false, "", "ucm.editor.mirror.changed", state.files()));
			Dialog ask = Asks.choice(question, "ucm.editor.mirror.changed.overwrite",
				() -> PacketDistributor.sendToServer(new EditorOverwriteCopyPayload(state.pack(), state.files())));
			ask.addButton(new Button().setText("ucm.editor.mirror.changed.keep").setOnClick(e -> {
				keptCopies.add(state);
				ask.close();
			}));
			ask.setId("copies");
			show(ask);
		});
	}

	// then can close the screen, and the question with it
	protected void afterCopies(Runnable then) {
		if (asked().equals("copies")) dialog.setOnClose(then);
		else then.run();
	}

	@Override
	public void onFilesDrop(List<Path> paths) {
		if (asking()) return;
		if (paths.size() == 1 && BlockbenchImport.takes(paths.getFirst().toFile())) BlockbenchImport.read(this, paths.getFirst().toFile());
		else zips.drop(paths);
	}

	public void importBlockbench() {
		BlockbenchImport.choose(this);
	}

	@Override
	public void checked(int edit, String id, List<LoadError> errors) {
		if (asking() && dialog instanceof ActionsWindow actions) actions.checked(edit, id, errors);
	}

	protected abstract Showing showing();

	protected String asked() {
		return asking() ? dialog.getId() : "";
	}

	@Override
	public boolean isPauseScreen() {
		return UCMClientConfig.EDITOR_PAUSE.get();
	}

	@Override
	public void tick() {
		super.tick();
		tutorial.setDisplay(UCMClientConfig.TUTORIAL_BUTTON.get());
		Themes.mark(tutorial, !Guide.SAVED.opened);
		guide.tick();
	}

	protected void frame() {
	}

	protected void again() {
	}

	protected static void open(Class<? extends FittedScreen> kind, Supplier<FittedScreen> make) {
		Minecraft mc = Minecraft.getInstance();
		FittedScreen hosted = EditorWindow.screen();
		if (kind.isInstance(hosted)) {
			hosted.again();
			EditorWindow.raise();
			return;
		}
		boolean ownWindow = hosted != null || UCMClientConfig.EDITOR_WINDOW.get() && !(mc.screen instanceof FittedScreen);
		EditorTheme.take();
		FittedScreen next = make.get();
		if (!ownWindow || !EditorWindow.show(next)) mc.setScreen(next);
	}

	protected void flipWindow() {
		if (EditorWindow.hosts(this)) putBack();
		else popOut();
	}

	private void popOut() {
		moving = true;
		minecraft.setScreen(null);
		if (!EditorWindow.show(this)) minecraft.setScreen(this);
		moving = false;
	}

	private void putBack() {
		moving = true;
		EditorWindow.shut();
		// setScreen alone would leave a chest open server side
		if (minecraft.player.hasContainerOpen()) minecraft.player.closeContainer();
		minecraft.setScreen(this);
		moving = false;
	}

	@Override
	public void added() {
		super.added();
		int ownScale = UCMClientConfig.EDITOR_GUI_SCALE.get();
		if (ownScale > 0) scale(ownScale);
	}

	// Minecraft restores its own GUI scale before calling this
	@Override
	public void resize(Minecraft mc, int width, int height) {
		int ownScale = UCMClientConfig.EDITOR_GUI_SCALE.get();
		if (ownScale > 0) scale(ownScale);
		super.resize(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
	}

	@Override
	public final void removed() {
		if (minecraft.screen == this) scale(minecraft.options.guiScale().get());
		if (moving) return;
		gone();
		super.removed();
	}

	private static void scale(int scale) {
		Minecraft mc = Minecraft.getInstance();
		mc.getWindow().setGuiScale(mc.getWindow().calculateScale(scale, mc.isEnforceUnicode()));
	}

	public void raise() {
		if (EditorWindow.hosts(this)) {
			EditorWindow.raise();
			return;
		}
		long game = minecraft.getWindow().getWindow();
		if (GLFW.glfwGetWindowAttrib(game, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE) GLFW.glfwRestoreWindow(game);
		GLFW.glfwFocusWindow(game);
	}

	// lines are the keys and the end of a lang key under title
	public static Dialog shortcutDialog(int height, String title, String[][] lines) {
		Dialog dialog = new Dialog();
		dialog.setTitle(title);
		dialog.overlay.layout(l -> l.width(280));
		dialog.addClass("ucm_shortcuts");
		ScrollerView list = new ScrollerView();
		list.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		for (String[] line : lines) {
			Label keys = new Label();
			keys.setText(Component.literal(line[0])).layout(l -> l.width(72));
			Label does = new Label();
			does.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
			does.setText(Component.translatable(title + "." + line[1])).layout(l -> l.widthPercent(100).flex(1).flexShrink(1));
			list.addScrollViewChild(new UIElement()
				.layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4).paddingBottom(3))
				.addChildren(keys, does));
		}
		// leaves room for the title and the button on a small screen
		list.layout(l -> l.widthPercent(100).height(Math.min(lines.length * 13 + 8, height - 70)));
		dialog.addContent(list);
		dialog.addButton(new Button().setText("ucm.editor.close").setOnClick(e -> dialog.close()).setId("shortcuts_close"));
		dialog.setId("shortcuts_dialog");
		return dialog;
	}

	protected boolean asking() {
		return dialog != null && dialog.getParent() != null;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return super.shouldCloseOnEsc() && (asking() || !EditorWindow.hosts(this));
	}

	@Override
	public void onClose() {
		if (asking()) dialog.close();
		else leave(this::close);
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if (key == GLFW.GLFW_KEY_ESCAPE && modularUI.getFocusedElement() instanceof SuggestField field && field.open()) {
			field.hide();
			return true;
		}
		Popup open = Popup.open();
		if (open != null && open.pressed(key)) return true;
		return asking() && dialog instanceof BlockWindow window && window.pressed(key, modifiers) || super.keyPressed(key, scanCode, modifiers);
	}

	void closeWindow() {
		if (asking()) dialog.close();
		// closing the dialog can have closed the window too
		if (!asking() && EditorWindow.hosts(this)) leave(this::close);
	}

	void close() {
		if (EditorWindow.hosts(this)) EditorWindow.shut();
		else super.onClose();
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, width, height, EditorTheme.current().back);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		frame();
		super.render(graphics, mouseX, mouseY, partialTick);
	}

	// render() always draws into the game window
	void renderTo(UISurface surface, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		frame();
		renderBackground(graphics, mouseX, mouseY, partialTick);
		modularUI.getWidget().render(graphics, mouseX, mouseY, partialTick, surface);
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
