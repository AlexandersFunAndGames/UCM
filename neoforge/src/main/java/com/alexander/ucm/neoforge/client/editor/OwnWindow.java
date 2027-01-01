package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.lowdragmc.lowdraglib2.client.window.OsWindow;
import com.lowdragmc.lowdraglib2.client.window.OsWindowEvent;
import com.lowdragmc.lowdraglib2.client.window.OsWindowManager;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import com.lowdragmc.lowdraglib2.gui.ui.window.ModularUIWindow;
import com.lowdragmc.lowdraglib2.gui.ui.window.WindowBounds;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.glfw.GLFWWindowFocusCallback;

import java.util.ArrayList;
import java.util.List;

// never use mc.screen here
public abstract class OwnWindow extends ModularUIWindow {
	public static final SystemToast.SystemToastId NO_WINDOW = new SystemToast.SystemToastId();
	private static final float OUTSIDE = -10_000;
	private static final List<OwnWindow> OPEN = new ArrayList<>();

	private final ModConfigSpec.ConfigValue<List<? extends Integer>> bounds;
	protected boolean focused;
	private float mouseX = OUTSIDE, mouseY = OUTSIDE;
	private int held = -1;

	protected OwnWindow(ModularUI ui, String title, ModConfigSpec.ConfigValue<List<? extends Integer>> bounds) {
		super(ui, title);
		this.bounds = bounds;
		setResizable(false);
	}

	protected abstract ModularUI shown();

	protected abstract GuiEventListener target();

	protected abstract void draw(GuiGraphics graphics, int mouseX, int mouseY, float partialTick);

	public boolean create(float part) {
		Minecraft mc = Minecraft.getInstance();
		boolean available = OsWindowManager.isAvailable();
		// on x11 glfw only releases the mouse while the game has focus
		if (available) mc.mouseHandler.releaseMouse();
		if (available && openAtLast((int) (mc.getWindow().getScreenWidth() * part), (int) (mc.getWindow().getScreenHeight() * part))) return true;
		SystemToast.addOrUpdate(mc.getToasts(), NO_WINDOW, Component.translatable("ucm.editor.window.none"),
			Component.translatable(available ? "ucm.editor.window.failed" : "ucm.editor.window.fullscreen"));
		return false;
	}

	private boolean openAtLast(int width, int height) {
		List<? extends Integer> last = bounds.get();
		int x = Integer.MIN_VALUE, y = Integer.MIN_VALUE;
		if (last.size() != 4) return open(x, y, width, height, true);
		if (onMonitor(last.get(0) + last.get(2) / 2, last.get(1))) {
			x = last.get(0);
			y = last.get(1);
		}
		return open(x, y, Math.max(MIN_WIDTH, last.get(2)), Math.max(MIN_HEIGHT, last.get(3)), true);
	}

	private static boolean onMonitor(int x, int y) {
		// wayland windows cannot pick their position
		PointerBuffer monitors = isWayland() ? null : GLFW.glfwGetMonitors();
		if (monitors == null) return false;
		int[] left = new int[1], top = new int[1];
		for (int i = 0; i < monitors.limit(); i++) {
			GLFWVidMode mode = GLFW.glfwGetVideoMode(monitors.get(i));
			GLFW.glfwGetMonitorPos(monitors.get(i), left, top);
			if (mode != null && x >= left[0] && x < left[0] + mode.width() && y >= top[0] && y < top[0] + mode.height()) return true;
		}
		return false;
	}

	private static boolean isWayland() {
		return GLFW.glfwGetPlatform() == GLFW.GLFW_PLATFORM_WAYLAND;
	}

	protected void front() {
		Minecraft.getInstance().mouseHandler.releaseMouse();
		OsWindow window = window();
		if (window.isIconified()) window.restore();
		window.focus();
	}

	public static double scale(long handle, double game) {
		for (OwnWindow open : OPEN) {
			if (open.window().handle() == handle) return fitting(open.window(), game);
		}
		return game;
	}

	public static boolean exists(long handle) {
		return handle == Minecraft.getInstance().getWindow().getWindow()
			|| OPEN.stream().anyMatch(open -> !open.window().isDestroyed() && open.window().handle() == handle);
	}

	private static double fitting(OsWindow window, double game) {
		int configured = UCMClientConfig.EDITOR_GUI_SCALE.get();
		int max = configured == 0 ? (int) game : configured, scale = 1;
		int width = window.getFramebufferWidth(), height = window.getFramebufferHeight();
		while (scale < max && width / (scale + 1) >= 320 && height / (scale + 1) >= 240) scale++;
		return Minecraft.getInstance().isEnforceUnicode() && scale % 2 != 0 ? scale + 1 : scale;
	}

	@Override
	public void onAttached(OsWindow window) {
		OPEN.add(this);
		super.onAttached(window);
	}

	@Override
	public void onDestroyed() {
		OPEN.remove(this);
		focused(false);
		WindowBounds last = restoredBounds();
		super.onDestroyed();
		getModularUI().onRemoved();
		if (last == null) return;
		bounds.set(List.of(last.x(), last.y(), last.width(), last.height()));
		bounds.save();
	}

	@Override
	protected void handleEvent(OsWindowEvent event) {
		switch (event) {
			case OsWindowEvent.FramebufferSize size -> {
				// windows reports 0x0 when minimized
				if (size.width() > 0 && size.height() > 0) super.handleEvent(size);
			}
			case OsWindowEvent.CloseRequest close -> onCloseRequested();
			case OsWindowEvent.Focus focus -> focused(focus.focused());
			case OsWindowEvent.MouseButton mouse -> input(mouse, mouse.mods());
			case OsWindowEvent.Key key -> input(key, key.mods());
			default -> input(event, -1);
		}
	}

	private void input(OsWindowEvent event, int modifiers) {
		GuiEventListener target = target();
		// a quick ctrl+s is released before this runs, trust the event modifiers
		KeyState.Source keys = key -> modifiers < 0 || modifier(key) == 0 ? window().isKeyDown(key) : (modifiers & modifier(key)) != 0;
		try (var active = ModularUI.scopedActive(shown()); var down = KeyState.scoped(keys)) {
			switch (event) {
				case OsWindowEvent.CursorPos cursor -> {
					float fromX = mouseX, fromY = mouseY;
					aim(cursor.x(), cursor.y());
					target.mouseMoved(mouseX, mouseY);
					if (held >= 0) target.mouseDragged(mouseX, mouseY, held, mouseX - fromX, mouseY - fromY);
				}
				case OsWindowEvent.MouseButton mouse -> {
					// a click can arrive before any cursor movement
					aim(window().getCursorX(), window().getCursorY());
					boolean press = mouse.action() == GLFW.GLFW_PRESS;
					held = press ? mouse.button() : -1;
					if (press) clicked(mouse.button());
					else released(mouse.button());
				}
				case OsWindowEvent.Scroll scroll -> target.mouseScrolled(mouseX, mouseY, scroll.deltaX(), scroll.deltaY());
				case OsWindowEvent.Key key -> {
					if (key.action() == GLFW.GLFW_RELEASE) target.keyReleased(key.key(), key.scancode(), key.mods());
					else pressed(key);
				}
				case OsWindowEvent.Char typed -> {
					for (char c : Character.toChars(typed.codepoint())) target.charTyped(c, typed.mods());
				}
				case OsWindowEvent.CursorEnter enter -> {
					if (enter.entered() || held >= 0) return;
					mouseX = mouseY = OUTSIDE;
					shown().refreshHoveredElementAtScreen(mouseX, mouseY);
					target.mouseMoved(mouseX, mouseY);
				}
				default -> {
				}
			}
		}
	}

	protected void clicked(int button) {
		target().mouseClicked(mouseX, mouseY, button);
	}

	protected void released(int button) {
		target().mouseReleased(mouseX, mouseY, button);
	}

	protected void pressed(OsWindowEvent.Key key) {
		target().keyPressed(key.key(), key.scancode(), key.mods());
	}

	private static int modifier(int key) {
		return switch (key) {
			case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> GLFW.GLFW_MOD_SHIFT;
			case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL -> GLFW.GLFW_MOD_CONTROL;
			case GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT -> GLFW.GLFW_MOD_ALT;
			case GLFW.GLFW_KEY_LEFT_SUPER, GLFW.GLFW_KEY_RIGHT_SUPER -> GLFW.GLFW_MOD_SUPER;
			default -> 0;
		};
	}

	private void aim(double x, double y) {
		mouseX = (float) (x * surface().guiScaledWidth() / surface().screenWidth());
		mouseY = (float) (y * surface().guiScaledHeight() / surface().screenHeight());
		shown().refreshHoveredElementAtScreen(mouseX, mouseY);
	}

	private void focused(boolean value) {
		Minecraft mc = Minecraft.getInstance();
		focused = value;
		// switching between our windows, the old one can be told last
		boolean anyFocused = OPEN.stream().anyMatch(open -> open.focused);
		EditorClient.windowFocused = anyFocused;
		if (anyFocused) mc.mouseHandler.releaseMouse();
		// wayland sends a covered game no frames, vsync would stall the editor
		if (isWayland()) mc.getWindow().updateVsync(!anyFocused && mc.options.enableVsync().get());
		long game = mc.getWindow().getWindow();
		if (GLFW.glfwGetWindowAttrib(game, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE) return;
		// fake focus or the game pauses and Dynamic FPS throttles it
		boolean active = anyFocused || OsWindowManager.hosts().stream().anyMatch(host -> host.window().isFocused());
		GLFWWindowFocusCallback callback = GLFW.glfwSetWindowFocusCallback(game, null);
		GLFW.glfwSetWindowFocusCallback(game, callback);
		if (callback != null) callback.invoke(game, active);
	}

	@Override
	public void renderFrame(float partialTick) {
		super.renderFrame(partialTick);
		// or the next sunrise renders with our blend func
		RenderSystem.defaultBlendFunc();
	}

	@Override
	protected void renderContents(GuiGraphics graphics, float partialTick) {
		EditorClient.drawingWindow = true;
		try (var active = ModularUI.scopedActive(shown()); var down = KeyState.scoped(window()::isKeyDown)) {
			draw(graphics, (int) mouseX, (int) mouseY, partialTick);
		} finally {
			EditorClient.drawingWindow = false;
		}
	}
}
