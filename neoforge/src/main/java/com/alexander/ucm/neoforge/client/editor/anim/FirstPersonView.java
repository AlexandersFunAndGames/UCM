package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.AnimationCamera;
import com.alexander.ucm.editor.anim.Rows;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

final class FirstPersonView extends UIElement {
	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private final ThrownPreview thrown;
	private final Label note = new Label();
	private final UIElement info = new UIElement();
	private final Matrix4f drawn = new Matrix4f();

	FirstPersonView(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
		thrown = new ThrownPreview(screen, player);
		setOverflowVisible(false);
		note.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		note.layout(l -> l.widthPercent(100));
		info.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).bottom(12).widthPercent(95).alignItems(AlignItems.FLEX_START).gapAll(2));
		addChild(info.addChildren(note));
		addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button == 0 && !screen.inFirstPerson()) screen.look(true);
		});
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
		Matrix4f gui = context.graphics.pose().last().pose();
		Vector3f min = gui.transformPosition(new Vector3f(getContentX(), getContentY(), 0));
		Vector3f max = gui.transformPosition(
			new Vector3f(getContentX() + getContentWidth(), getContentY() + getContentHeight(), 0));
		UISurface surface = context.surface;
		double scale = surface.guiScale();
		int x = (int) (min.x * scale), width = (int) ((max.x - min.x) * scale), height = (int) ((max.y - min.y) * scale);
		if (width <= 0 || height <= 0) return;

		RenderSystem.backupProjectionMatrix();
		RenderSystem.viewport(x, surface.framebufferHeight() - (int) (max.y * scale), width, height);
		RenderSystem.setProjectionMatrix(new Matrix4f().setPerspective(70 * Mth.DEG_TO_RAD, (float) width / height, 0.05F, 100), VertexSorting.DISTANCE_TO_ORIGIN);
		Matrix4fStack view = RenderSystem.getModelViewStack();
		view.pushMatrix();
		view.identity();
		RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
		RenderSystem.enableDepthTest();
		try {
			thrown.hands(() -> draw(view));
		} finally {
			RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
			RenderSystem.disableDepthTest();
			view.popMatrix();
			RenderSystem.applyModelViewMatrix();
			RenderSystem.restoreProjectionMatrix();
			RenderSystem.viewport(0, 0, surface.framebufferWidth(), surface.framebufferHeight());
		}
	}

	private void draw(Matrix4fStack view) {
		Minecraft mc = Minecraft.getInstance();
		MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
		Pose shown = screen.pose(true);
		float eyes = player.getEyeHeight();
		Rows rows = screen.rows.get();
		Vector3f turned = rows == null ? new Vector3f() : AnimationCamera.at(rows.cameras(), shown.seconds());
		// same rotation order as the game camera
		view.rotateZ(turned.z * Mth.DEG_TO_RAD).rotateX(turned.x * Mth.DEG_TO_RAD).rotateY(turned.y * Mth.DEG_TO_RAD);
		view.lookAt(0, eyes, 0, 0, eyes, 1, 0, 1, 0);
		drawn.set(view);
		RenderSystem.applyModelViewMatrix();
		player.draw(screen.along.playing(shown.seconds()), shown.animation(), shown.seconds(), true, new PoseStack(), buffers);
		buffers.endBatch();
	}
}
