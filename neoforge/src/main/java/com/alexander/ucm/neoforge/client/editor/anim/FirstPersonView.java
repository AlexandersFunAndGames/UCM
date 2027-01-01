package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.AnimationCamera;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.client.editor.OwnWindow;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

final class FirstPersonView extends UIElement {
	// far enough that it still shows from high up
	private static final float GRID = 12;

	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private final ThrownPreview thrown;
	private final ThirdPersonView third;
	private final Label note = new Label();
	private final UIElement info = new UIElement();
	private final Matrix4f drawn = new Matrix4f();
	private final PreviewStage.Eye camera = new PreviewStage.Eye();
	// where you look on top of what the camera rows do
	private float yaw, pitch;
	private boolean looking;
	// the one this was last drawn in
	private long window;
	// where the cursor waits while you look around
	private double mouseX, mouseY;

	FirstPersonView(AnimationScreen screen, PreviewPlayer player, ThirdPersonView third) {
		this.screen = screen;
		this.player = player;
		this.third = third;
		thrown = new ThrownPreview(screen, player);
		setOverflowVisible(false);
		note.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		note.layout(l -> l.widthPercent(100));
		info.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).bottom(12).widthPercent(95).alignItems(AlignItems.FLEX_START).gapAll(2));
		addChild(info.addChildren(note));
		addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button != 0) return;
			if (!screen.inFirstPerson()) screen.look(true);
			else if (KeyState.isShiftDown()) {
				double[] x = new double[1], y = new double[1];
				GLFW.glfwGetCursorPos(window, x, y);
				mouseX = x[0];
				mouseY = y[0];
				InputConstants.grabOrReleaseMouse(window, GLFW.GLFW_CURSOR_DISABLED, mouseX, mouseY);
				looking = true;
			}
		});
		addEventListener(UIEvents.DOUBLE_CLICK, e -> {
			if (e.button == 0) yaw = pitch = 0;
		});
	}

	private void turn() {
		double[] x = new double[1], y = new double[1];
		GLFW.glfwGetCursorPos(window, x, y);
		// or buttons it would be over light up
		GLFW.glfwSetCursorPos(window, mouseX, mouseY);
		// as fast as in the game
		Options options = Minecraft.getInstance().options;
		double speed = Math.pow(options.sensitivity().get() * 0.6 + 0.2, 3) * 8 * 0.15;
		yaw += (float) ((x[0] - mouseX) * speed);
		pitch = (float) Mth.clamp(pitch + (y[0] - mouseY) * (options.invertYMouse().get() ? -speed : speed), -90, 90);
	}

	void release() {
		if (!looking) return;
		looking = false;
		// closing a window gives the cursor back on its own, and glfw crashes on a closed one
		if (OwnWindow.exists(window)) InputConstants.grabOrReleaseMouse(window, GLFW.GLFW_CURSOR_NORMAL, mouseX, mouseY);
	}

	void info(boolean shown, float width) {
		info.setDisplay(shown).layout(l -> l.widthPercent(width));
	}

	void refresh() {
		note.setText(screen.clip() == null ? Component.empty() : Component.translatable("ucm.animator.first_person.shared"));
	}

	@Override
	public void drawBackgroundAdditional(GUIContext context) {
		super.drawBackgroundAdditional(context);
		context.graphics.flush();
		window = context.surface.windowHandle();
		if (looking) turn();
		Pose shown = screen.pose();
		Vector3f eye = ThirdPersonView.ahead(shown.spot()).add(0, player.getEyeHeight(), 0);
		Rows rows = screen.rows.get();
		Vector3f turned = rows == null ? new Vector3f() : AnimationCamera.at(rows.cameras(), shown.seconds());
		turned.y += yaw;
		// past straight up or down it would be upside down, only a camera row may do that
		turned.x = Mth.clamp(turned.x + pitch, Math.min(turned.x, -90), Math.max(turned.x, 90));
		camera.turn(eye, turned.y, turned.x, turned.z);
		third.effects.seek(camera);
		turned.add(third.effects.kick());
		camera.turn(eye, turned.y, turned.x, turned.z);
		Matrix4f gui = context.graphics.pose().last().pose();
		Vector3f min = gui.transformPosition(new Vector3f(getContentX(), getContentY(), 0));
		Vector3f max = gui.transformPosition(
			new Vector3f(getContentX() + getContentWidth(), getContentY() + getContentHeight(), 0));
		UISurface surface = context.surface;
		double scale = surface.guiScale();
		int x = (int) (min.x * scale), width = (int) ((max.x - min.x) * scale), height = (int) ((max.y - min.y) * scale);
		if (width <= 0 || height <= 0) return;

		RenderSystem.backupProjectionMatrix();
		int y = surface.framebufferHeight() - (int) (max.y * scale);
		RenderSystem.viewport(x, y, width, height);
		RenderSystem.setProjectionMatrix(new Matrix4f().setPerspective((float) Math.toRadians(third.effects.fov(70)), (float) width / height, 0.05F, 1000), VertexSorting.DISTANCE_TO_ORIGIN);
		Matrix4fStack view = RenderSystem.getModelViewStack();
		view.pushMatrix();
		view.identity();
		RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
		RenderSystem.enableDepthTest();
		try {
			thrown.hands(() -> draw(view, shown, eye, turned));
		} finally {
			RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
			RenderSystem.disableDepthTest();
			view.popMatrix();
			RenderSystem.applyModelViewMatrix();
			RenderSystem.restoreProjectionMatrix();
			RenderSystem.viewport(0, 0, surface.framebufferWidth(), surface.framebufferHeight());
		}
		third.effects.shaders(surface.target(), x, y, width, height);
		context.graphics.pose().pushPose();
		context.graphics.pose().translate(getContentX(), getContentY(), 0);
		third.effects.screens(context.graphics, (int) getContentWidth(), (int) getContentHeight());
		context.graphics.pose().popPose();
		context.graphics.flush();
	}

	private void draw(Matrix4fStack view, Pose shown, Vector3f eye, Vector3f turned) {
		Minecraft mc = Minecraft.getInstance();
		MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
		// same rotation order as the game camera
		view.rotateZ(turned.z * Mth.DEG_TO_RAD).rotateX(turned.x * Mth.DEG_TO_RAD).rotateY(turned.y * Mth.DEG_TO_RAD);
		view.lookAt(eye.x, eye.y, eye.z, eye.x, eye.y, eye.z + 1, 0, 1, 0);
		drawn.set(view);
		RenderSystem.applyModelViewMatrix();
		Backdrop.draw(eye, buffers);
		// without anything to look at you can't tell that you move
		if (!Backdrop.shows(eye)) Grid.draw(buffers, new Vector3f(eye.x, 0, eye.z), eye, GRID);
		third.effects.throughEyes(shown, () -> screen.drawPreview(shown, true, shown.stack(), buffers));
		third.dummy.draw(buffers, third.effects);
		buffers.endBatch();
		third.effects.draw();
	}
}
