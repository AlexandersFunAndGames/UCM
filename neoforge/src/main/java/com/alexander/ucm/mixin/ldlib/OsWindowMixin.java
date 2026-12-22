package com.alexander.ucm.mixin.ldlib;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.lowdragmc.lowdraglib2.client.window.OsWindow;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.Callback;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// for ixeris (windows on their own thread), safe next to Ember's Questing
@Mixin(value = OsWindow.class, remap = false)
public abstract class OsWindowMixin {
	// Windows won't share with a context that's current on another thread
	@WrapOperation(method = "create", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J"))
	private static long ucm$releaseContext(int width, int height, CharSequence title, long monitor, long share, Operation<Long> original) {
		long context = GLFW.glfwGetCurrentContext();
		GLFW.glfwMakeContextCurrent(0);
		try {
			return original.call(width, height, title, monitor, share);
		} finally {
			GLFW.glfwMakeContextCurrent(context);
		}
	}

	// the callbacks are shared between windows, glfwFreeCallbacks would free the game's too
	@WrapOperation(method = "destroy", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/Callbacks;glfwFreeCallbacks(J)V"))
	private void ucm$freeOwn(long handle, Operation<Void> original) {
		Callback[] own = {
			GLFW.glfwSetWindowCloseCallback(handle, null), GLFW.glfwSetFramebufferSizeCallback(handle, null), GLFW.glfwSetWindowSizeCallback(handle, null),
			GLFW.glfwSetWindowPosCallback(handle, null), GLFW.glfwSetWindowFocusCallback(handle, null), GLFW.glfwSetCursorPosCallback(handle, null),
			GLFW.glfwSetCursorEnterCallback(handle, null), GLFW.glfwSetMouseButtonCallback(handle, null), GLFW.glfwSetScrollCallback(handle, null),
			GLFW.glfwSetKeyCallback(handle, null), GLFW.glfwSetCharModsCallback(handle, null), GLFW.glfwSetDropCallback(handle, null)};
		for (Callback callback : own) if (callback != null) callback.free();
	}
}
