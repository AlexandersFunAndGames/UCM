package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.lowdragmc.lowdraglib2.client.window.OsWindowEvent;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.io.File;

public final class EditorWindow extends OwnWindow {
	@Nullable
	private static EditorWindow current;

	@Nullable
	private FittedScreen screen;

	private EditorWindow() {
		super(ModularUI.of(UI.of(new UIElement())), "UCM", UCMClientConfig.EDITOR_WINDOW_BOUNDS);
	}

	public static void register(IEventBus modEventBus) {
		ResourceManagerReloadListener reload = manager -> {
			ClientIds.clear();
			IdSearch.clear();
			if (EditorClient.listener instanceof EditorScreen editor) editor.reloaded();
		};
		modEventBus.addListener(RegisterClientReloadListenersEvent.class, event -> event.registerReloadListener(reload));
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> {
			if (current != null) current.screen.tick();
		});
		NeoForge.EVENT_BUS.addListener(TagsUpdatedEvent.class, event -> {
			if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) {
				ClientIds.clear();
				IdSearch.clear();
			}
		});
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> shut());
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.Clone.class, event -> {
			if (current != null) current.attach(current.screen.fresh());
		});
	}

	@Nullable
	public static FittedScreen screen() {
		return current == null ? null : current.screen;
	}

	public static boolean hosts(FittedScreen screen) {
		return screen() == screen;
	}

	public static boolean minimized(FittedScreen screen) {
		return hosts(screen) && current.window().isIconified();
	}

	static void shut() {
		if (current != null) current.close();
	}

	static boolean show(FittedScreen next) {
		if (current == null) {
			EditorWindow window = new EditorWindow();
			if (!window.create(0.8F)) return false;
			current = window;
		} else {
			current.screen.removed();
		}
		current.attach(next);
		raise();
		return true;
	}

	static void raise() {
		current.front();
	}

	private void attach(FittedScreen next) {
		screen = next;
		setTitle(next.getTitle().getString());
		fit();
	}

	private void fit() {
		screen.init(Minecraft.getInstance(), surface().guiScaledWidth(), surface().guiScaledHeight());
	}

	@Override
	public void onDestroyed() {
		current = null;
		screen.removed();
		if (focused) GLFW.glfwFocusWindow(Minecraft.getInstance().getWindow().getWindow());
		super.onDestroyed();
	}

	@Override
	public void onCloseRequested() {
		screen.closeWindow();
	}

	@Override
	protected void handleEvent(OsWindowEvent event) {
		if (event instanceof OsWindowEvent.FileDrop drop) screen.onFilesDrop(drop.files().stream().map(File::toPath).toList());
		else super.handleEvent(event);
	}

	@Override
	protected ModularUI shown() {
		return screen.getModularUI();
	}

	@Override
	protected GuiEventListener target() {
		return screen;
	}

	@Override
	public void renderFrame(float partialTick) {
		if (screen.width != surface().guiScaledWidth() || screen.height != surface().guiScaledHeight()) fit();
		super.renderFrame(partialTick);
	}

	@Override
	protected void draw(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		screen.renderTo(surface(), graphics, mouseX, mouseY, partialTick);
	}
}
