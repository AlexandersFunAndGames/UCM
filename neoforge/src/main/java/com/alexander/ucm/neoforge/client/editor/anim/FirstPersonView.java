package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;

final class FirstPersonView extends UIElement {
	private final AnimationScreen screen;
	private final PreviewPlayer player;

	private record Source(boolean model, @Nullable ResourceLocation hands) {
	}

	FirstPersonView(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
		setOverflowVisible(false);
	}

	static boolean isVanilla(ResourceLocation animation) {
		Source source = source(animation);
		return !source.model && source.hands == null;
	}

	private static Source source(ResourceLocation animation) {
		for (Move move : ClientMoves.moves().moves().values()) {
			for (Move.Phase phase : move.phases()) {
				if (animation.equals(phase.firstPerson()) || animation.equals(phase.animation())) return new Source(phase.model(), phase.firstPerson());
			}
		}
		return new Source(true, null);
	}

	@Override
	public void drawBackgroundAdditional(GUIContext context) {
		super.drawBackgroundAdditional(context);
		context.graphics.flush();
		Matrix4f gui = context.graphics.pose().last().pose();
		Vector3f min = gui.transformPosition(new Vector3f(getContentX(), getContentY(), 0));
		Vector3f max = gui.transformPosition(new Vector3f(getContentX() + getContentWidth(), getContentY() + getContentHeight(), 0));
		Window window = Minecraft.getInstance().getWindow();
		double scale = window.getGuiScale();
		int x = (int) (min.x * scale), width = (int) ((max.x - min.x) * scale), height = (int) ((max.y - min.y) * scale);
		if (width <= 0 || height <= 0) return;

		RenderSystem.backupProjectionMatrix();
		RenderSystem.viewport(x, window.getHeight() - (int) (max.y * scale), width, height);
		RenderSystem.setProjectionMatrix(new Matrix4f().setPerspective(70 * Mth.DEG_TO_RAD, (float) width / height, 0.05F, 100), VertexSorting.DISTANCE_TO_ORIGIN);
		Matrix4fStack view = RenderSystem.getModelViewStack();
		view.pushMatrix();
		view.identity();
		RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
		RenderSystem.enableDepthTest();
		try {
			draw(view);
		} finally {
			RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
			RenderSystem.disableDepthTest();
			view.popMatrix();
			RenderSystem.applyModelViewMatrix();
			RenderSystem.restoreProjectionMatrix();
			RenderSystem.viewport(0, 0, window.getWidth(), window.getHeight());
		}
	}

	private void draw(Matrix4fStack view) {
		Minecraft mc = Minecraft.getInstance();
		MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
		Animation animation = screen.animation();
		Source source = source(animation.id());
		if (source.model) {
			float eyes = player.getEyeHeight();
			view.lookAt(0, eyes, 0, 0, eyes, 1, 0, 1, 0);
			RenderSystem.applyModelViewMatrix();
			player.draw(animation, screen.time(), true, new PoseStack(), buffers);
		} else {
			RenderSystem.applyModelViewMatrix();
			Playing playing = new Playing(animation, mc.player.level().getGameTime(), 1, 0, 20, source.hands, false, false);
			ClientAnimations.preview(animation, mc.player.getId(), playing, () -> mc.gameRenderer.itemInHandRenderer.renderHandsWithItems(screen.time() * 20, new PoseStack(), buffers, mc.player, LightTexture.FULL_BRIGHT));
		}
		buffers.endBatch();
	}
}
