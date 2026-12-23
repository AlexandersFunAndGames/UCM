package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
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
import net.minecraft.client.renderer.LightTexture;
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
	private final Button own = new Button();
	private final UIElement info = new UIElement();

	FirstPersonView(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
		thrown = new ThrownPreview(screen, player);
		setOverflowVisible(false);
		note.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		note.layout(l -> l.widthPercent(100));
		own.setText("ucm.animator.move.first_person.make").setOnClick(e -> screen.ownFirstPerson(screen.pose(true).phase()));
		own.style(s -> s.tooltips(Component.translatable("ucm.animator.move.first_person.own.tooltip")));
		addChild(info.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).bottom(12).widthPercent(95).alignItems(AlignItems.FLEX_START).gapAll(2)).addChildren(note, own));
		addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button == 0 && !screen.inFirstPerson()) screen.look(true);
		});
	}

	void info(boolean shown, float width) {
		info.setDisplay(shown).layout(l -> l.widthPercent(width));
	}

	void refresh() {
		Move.Phase phase = screen.phase(screen.pose(true).phase());
		own.setDisplay(phase != null && phase.firstPerson() == null && screen.drafts.canOpen(phase.animation()));
		if (phase == null) note.setText(screen.clip() == null || screen.whole() ? Component.empty() : Component.translatable("ucm.animator.first_person.shared"));
		else if (screen.ownVersion(phase) != null) note.setText(Component.translatable("ucm.animator.first_person.own", phase.firstPerson().getPath()));
		else note.setText(phase.model() ? "ucm.animator.first_person.shared" : "ucm.animator.vanilla");
	}

	@Override
	public void drawBackgroundAdditional(GUIContext context) {
		super.drawBackgroundAdditional(context);
		context.graphics.flush();
		Matrix4f gui = context.graphics.pose().last().pose();
		Vector3f min = gui.transformPosition(new Vector3f(getContentX(), getContentY(), 0));
		Vector3f max = gui.transformPosition(new Vector3f(getContentX() + getContentWidth(), getContentY() + getContentHeight(), 0));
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
		Move.Phase phase = screen.phase(shown.phase());
		if (phase == null || phase.model()) {
			float eyes = player.getEyeHeight();
			view.lookAt(0, eyes, 0, 0, eyes, 1, 0, 1, 0);
			RenderSystem.applyModelViewMatrix();
			player.draw(shown.animation(), shown.seconds(), true, new PoseStack(), buffers);
		} else {
			RenderSystem.applyModelViewMatrix();
			Playing playing = new Playing(shown.animation(), mc.player.level().getGameTime(), 1, 0, 20, phase.firstPerson(), false, false, 0);
			FirstPerson.holder = player;
			try {
				ClientAnimations.preview(shown.animation(), mc.player.getId(), playing, () -> mc.gameRenderer.itemInHandRenderer.renderHandsWithItems(shown.seconds() * 20, new PoseStack(), buffers, mc.player, LightTexture.FULL_BRIGHT));
			} finally {
				FirstPerson.holder = null;
			}
		}
		buffers.endBatch();
	}
}
