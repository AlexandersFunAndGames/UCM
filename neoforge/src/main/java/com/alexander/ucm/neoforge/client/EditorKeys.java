package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.neoforge.client.editor.FittedScreen;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class EditorKeys {
	// only clashes with itself, so nothing turns red next to the game keys
	public static final IKeyConflictContext CONTEXT = new IKeyConflictContext() {
		@Override
		public boolean isActive() {
			return ModList.get().isLoaded("ldlib2") && Minecraft.getInstance().screen instanceof FittedScreen;
		}

		@Override
		public boolean conflicts(IKeyConflictContext other) {
			return this == other;
		}
	};
	public static final List<KeyMapping> ALL = new ArrayList<>();
	public static final KeyMapping SAVE = control("save", GLFW.GLFW_KEY_S);
	public static final KeyMapping UNDO = control("undo", GLFW.GLFW_KEY_Z);
	public static final KeyMapping REDO = control("redo", GLFW.GLFW_KEY_Y);
	public static final KeyMapping FIND = control("find", GLFW.GLFW_KEY_F);
	public static final KeyMapping COPY = control("copy", GLFW.GLFW_KEY_C);
	public static final KeyMapping CUT = control("cut", GLFW.GLFW_KEY_X);
	public static final KeyMapping PASTE = control("paste", GLFW.GLFW_KEY_V);
	public static final KeyMapping DUPLICATE = control("duplicate", GLFW.GLFW_KEY_D);
	public static final KeyMapping DELETE = plain("delete", GLFW.GLFW_KEY_DELETE);
	public static final KeyMapping SELECT_ALL = control("select_all", GLFW.GLFW_KEY_A);
	public static final KeyMapping NEW = control("new", GLFW.GLFW_KEY_N);
	public static final KeyMapping RENAME = plain("rename", GLFW.GLFW_KEY_F2);
	public static final KeyMapping PLAY = plain("play", GLFW.GLFW_KEY_SPACE);
	public static final KeyMapping RESTART = mapping("restart", KeyModifier.SHIFT, GLFW.GLFW_KEY_SPACE);
	public static final KeyMapping START = plain("start", GLFW.GLFW_KEY_HOME);
	public static final KeyMapping END = plain("end", GLFW.GLFW_KEY_END);
	public static final KeyMapping STEP_BACK = plain("step_back", GLFW.GLFW_KEY_LEFT);
	public static final KeyMapping STEP_FORWARD = plain("step_forward", GLFW.GLFW_KEY_RIGHT);
	public static final KeyMapping PREVIOUS_KEY = control("previous_key", GLFW.GLFW_KEY_LEFT);
	public static final KeyMapping NEXT_KEY = control("next_key", GLFW.GLFW_KEY_RIGHT);
	public static final KeyMapping KEY_POSE = plain("key_pose", GLFW.GLFW_KEY_K);
	public static final KeyMapping PREVIOUS_ANIMATION = plain("previous_animation", GLFW.GLFW_KEY_PAGE_UP);
	public static final KeyMapping NEXT_ANIMATION = plain("next_animation", GLFW.GLFW_KEY_PAGE_DOWN);
	public static final KeyMapping VIEW = plain("view", GLFW.GLFW_KEY_V);
	public static final KeyMapping MINI_VIEW = mapping("mini_view", KeyModifier.SHIFT, GLFW.GLFW_KEY_V);
	public static final KeyMapping VIEW_FRONT = plain("view_front", GLFW.GLFW_KEY_1);
	public static final KeyMapping VIEW_SIDE = plain("view_side", GLFW.GLFW_KEY_2);
	public static final KeyMapping VIEW_TOP = plain("view_top", GLFW.GLFW_KEY_3);
	public static final KeyMapping FRAME = plain("frame", GLFW.GLFW_KEY_F);

	// mouse buttons go through the key shortcuts as codes below -1
	public static int mouse(int button) {
		return -2 - button;
	}

	// asks KeyState, the editor can have its own window
	public static boolean pressed(KeyMapping mapping, int key, int scanCode) {
		InputConstants.Key input = key < -1 ? InputConstants.Type.MOUSE.getOrCreate(-2 - key) : InputConstants.getKey(key, scanCode);
		if (!mapping.getKey().equals(input)) return false;
		// AltGr reports ctrl and alt, it types letters
		return switch (mapping.getKeyModifier()) {
			case CONTROL -> KeyState.isCtrlDown() && !KeyState.isAltDown();
			case SHIFT -> KeyState.isShiftDown() && !KeyState.isCtrlDown() && !KeyState.isAltDown();
			case ALT -> KeyState.isAltDown() && !KeyState.isCtrlDown();
			case NONE -> !KeyState.isCtrlDown() && !KeyState.isAltDown() && !shiftTaken(input);
		};
	}

	// shift is held and another shortcut wants shift with this key
	private static boolean shiftTaken(InputConstants.Key input) {
		return KeyState.isShiftDown() && ALL.stream().anyMatch(other -> other.getKeyModifier() == KeyModifier.SHIFT && other.getKey().equals(input));
	}

	// ctrl shift z redoes as well, whatever undo and redo are bound to
	public static boolean redo(int key, int scanCode) {
		return key == GLFW.GLFW_KEY_Z && KeyState.isCtrlDown() && KeyState.isShiftDown() && !KeyState.isAltDown() || pressed(REDO, key, scanCode);
	}

	// follows a rebind while a tooltip or help text is already up
	public static Component name(KeyMapping mapping) {
		return Component.keybind(mapping.getName());
	}

	private static KeyMapping control(String name, int key) {
		return mapping(name, KeyModifier.CONTROL, key);
	}

	private static KeyMapping plain(String name, int key) {
		return mapping(name, KeyModifier.NONE, key);
	}

	private static KeyMapping mapping(String name, KeyModifier modifier, int key) {
		KeyMapping mapping = new KeyMapping("key.ucm.editors." + name, CONTEXT, modifier, InputConstants.Type.KEYSYM, key, "key.categories.ucm.editors");
		ALL.add(mapping);
		return mapping;
	}

	private EditorKeys() {
	}
}
