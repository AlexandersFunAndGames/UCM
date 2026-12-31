package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.PackMirrors;
import com.alexander.ucm.editor.Recovery;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorOverwriteCopyPayload;
import com.alexander.ucm.neoforge.RecoveryClient;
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
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Tuple;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

public abstract class FittedScreen extends ModularUIScreen implements EditorClient.Listener {
	private static boolean warned;

	protected final Button help = new Button();
	@Nullable
	private Menu<?, ?> menu;
	protected final PackZips zips = new PackZips(this);
	private final GuideBox guide = new GuideBox(this);
	@Nullable
	protected Dialog dialog;
	// not asked about again until the editor is reopened
	private final Set<PackMirrors.State> keptCopies = new HashSet<>();
	private boolean moving;

	protected FittedScreen(UIElement root, Component title) {
		super(Themes.ui(root), title);
		help.setText(Component.literal("?")).setOnClick(e -> helpMenu()).setId("help");
		help.layout(l -> l.width(14)).style(s -> s.tooltips(Component.translatable("ucm.editor.help")));
	}

	protected abstract Dialog shortcutsDialog();

	private void helpMenu() {
		Component tutorial = Component.translatable("ucm.editor.start.tutorial"), keys = Component.translatable("ucm.editor.shortcuts");
		Component discord = Component.translatable("ucm.editor.discord"), issue = Component.translatable("ucm.editor.report_issue");
		Map<Component, String> ids = Map.of(tutorial, "tutorial", keys, "shortcuts", discord, "discord", issue, "report_issue");
		TreeBuilder.Menu items = TreeBuilder.Menu.start();
		if (UCMClientConfig.TUTORIAL_BUTTON.get()) items.leaf(IGuiTexture.EMPTY, tutorial, () -> GuideDialogs.chapters(this));
		items.leaf(IGuiTexture.EMPTY, keys, () -> show(shortcutsDialog()));
		items.crossLine()
			.leaf(IGuiTexture.EMPTY, discord, () -> GuideDialogs.link(this, GuideStep.Link.DISCORD))
			.leaf(IGuiTexture.EMPTY, issue, () -> GuideDialogs.link(this, GuideStep.Link.ISSUES));
		menu(help, items).getNodeUIs().forEach((node, item) -> {
			if (node.getContent() != null) item.setId(ids.get(node.getKey().getB()));
		});
	}

	protected Menu<Tuple<IGuiTexture, Component>, Runnable> menu(UIElement button, TreeBuilder.Menu items) {
		UIElement root = modularUI.ui.rootElement;
		ButtonMenu opened = new ButtonMenu(items, TreeBuilder.Menu::uiProvider, button);
		Vector2f below = new Vector2f(button.getPositionX(), button.getPositionY() + button.getSizeHeight());
		Vector2f at = root.worldToLocalLayoutOffset(button.localToWorld(below));
		int widest = opened.getNodeUIs().keySet().stream().mapToInt(node -> minecraft.font.width(node.getKey().getB())).max().orElse(0) + 30;
		opened.setHoverTextureProvider(node -> node.getContent() == null ? IGuiTexture.EMPTY : Themes.menuHover(node)).setCloseOnClick(false)
			.layout(l -> l.left(Math.min(at.x, root.getSizeWidth() - widest)).top(at.y).width(widest));
		if (!opened.show(root)) return opened;
		closeMenu();
		menu = opened;
		// or the button's tooltip covers its own menu
		UIEventListener quiet = e -> e.hoverTooltips = HoverTooltips.empty();
		button.addEventListener(UIEvents.HOVER_TOOLTIPS, quiet);
		opened.setOnClose(() -> button.removeEventListener(UIEvents.HOVER_TOOLTIPS, quiet));
		// Menu picks on mouse down, the release would land in the other window
		opened.getNodeUIs().forEach((node, item) -> item.addEventListener(UIEvents.CLICK, e -> {
			if (e.button != GLFW.GLFW_MOUSE_BUTTON_LEFT || node.getContent() == null) return;
			opened.close();
			node.getContent().run();
		}));
		return opened;
	}

	protected void closeMenu() {
		if (menu != null) menu.close();
	}

	protected boolean closedMenu(int key) {
		if (key != GLFW.GLFW_KEY_ESCAPE || menu == null || menu.getParent() == null) return false;
		menu.close();
		return true;
	}

	protected abstract void show(Dialog dialog);

	protected abstract void leave(Runnable then);

	protected abstract void gone();

	protected abstract FittedScreen fresh();

	protected abstract void say(Component message);

	protected abstract Stream<ResourceLocation> unsaved();

	// unsaved drafts, wherever they are while this screen is up
	public abstract List<Draft> drafts();

	@Nullable
	public abstract EditorClient.Script script();

	// typed text that isn't in the drafts or the script yet
	public abstract void commit();

	// recovered work arrived in EditorClient
	protected abstract void restored();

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
		Themes.mark(help, UCMClientConfig.TUTORIAL_BUTTON.get() && !Guide.SAVED.opened);
		guide.tick();
		Recovery.Saved pending = RecoveryClient.pending();
		if (pending != null && !asking()) show(recoveryDialog(pending));
		// a kept script means the script editor is still on its way
		if (EditorClient.script != null) return;
		Component notice = RecoveryClient.takeNotice();
		if (notice != null) say(notice);
	}

	private Dialog recoveryDialog(Recovery.Saved pending) {
		Dialog ask = new Dialog();
		String when = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withZone(ZoneId.systemDefault())
			.format(Instant.ofEpochMilli(pending.time()));
		ask.setTitle(Component.translatable("ucm.editor.recovery.title", when).getString());
		ask.overlay.layout(l -> l.width(260));
		List<String> files = pending.entries().stream().map(Recovery.Entry::file).distinct().toList();
		Label names = new Label();
		names.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		names.setText(Component.literal(String.join("\n", files))).layout(l -> l.widthPercent(100));
		ScrollerView list = new ScrollerView().addScrollViewChild(names);
		list.layout(l -> l.widthPercent(100).height(Math.min(files.size() * 10 + 8, height - 90)));
		ask.addContent(list);
		ask.addButton(new Button().setText("ucm.editor.recovery.restore").setOnClick(e -> {
			ask.close();
			RecoveryClient.restore();
			restored();
		}).setId("recovery_restore"));
		ask.addButton(new Button().setText("ucm.editor.recovery.throw_away").setOnClick(e -> {
			ask.close();
			RecoveryClient.throwAway();
		}).setId("recovery_throw_away"));
		ask.setId("recovery");
		return ask;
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

	public record Shortcut(Component keys, String does) {
	}

	// lines are the keys and the end of a lang key under title
	public static Dialog shortcutDialog(int height, String title, List<Shortcut> lines) {
		Dialog dialog = new Dialog();
		dialog.setTitle(title);
		dialog.overlay.layout(l -> l.width(280));
		dialog.addClass("ucm_shortcuts");
		ScrollerView list = new ScrollerView();
		list.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		for (Shortcut line : lines) {
			Label keys = new Label();
			keys.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
			keys.setText(line.keys()).layout(l -> l.width(84));
			Label does = new Label();
			does.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
			does.setText(Component.translatable(title + "." + line.does())).layout(l -> l.widthPercent(100).flex(1).flexShrink(1));
			list.addScrollViewChild(new UIElement()
				.layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4).paddingBottom(3))
				.addChildren(keys, does));
		}
		// leaves room for the title and the button on a small screen
		list.layout(l -> l.widthPercent(100).height(Math.min(lines.size() * 13 + 8, height - 70)));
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
		if (closedMenu(key)) return true;
		if (key == GLFW.GLFW_KEY_ESCAPE && modularUI.getFocusedElement() instanceof SuggestField field && field.open()) {
			field.hide();
			return true;
		}
		Popup open = Popup.open();
		if (open != null && open.pressed(key)) return true;
		return asking() && dialog instanceof BlockWindow window && window.pressed(key, scanCode) || super.keyPressed(key, scanCode, modifiers);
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
