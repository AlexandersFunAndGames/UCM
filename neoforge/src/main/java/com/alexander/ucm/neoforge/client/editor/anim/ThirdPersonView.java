package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.SceneEditor;
import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.sceneobject.utils.TransformGizmo;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.math.Ray;
import com.lowdragmc.lowdraglib2.utils.data.BlockInfo;
import com.lowdragmc.lowdraglib2.utils.virtuallevel.TrackedDummyWorld;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import org.joml.Intersectionf;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.List;

final class ThirdPersonView extends SceneEditor {
	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private boolean trail = true;

	ThirdPersonView(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
		topBar.setDisplay(false);
		gizmoBar.layout(l -> l.top(0));
		for (int i = 0; i < 3; i++) gizmoBar.removeChild(gizmoBar.getChildren().getFirst());
		TrackedDummyWorld world = new TrackedDummyWorld();
		List<BlockPos> floor = BlockPos.betweenClosedStream(-1, -1, -1, 0, -1, 0).map(BlockPos::immutable).toList();
		floor.forEach(pos -> world.addBlock(pos, BlockInfo.fromBlockState(Blocks.SMOOTH_STONE.defaultBlockState())));
		scene.createScene(world).setTickWorld(false).setRenderedCore(floor, null, false);
		scene.setCenter(new Vector3f(0, 1, 0)).setZoom(3.6F).setCameraYawAndPitch(125, 15);
		setTransformGizmoTarget(new BoneHandle(screen, player));
		transformGizmo.setMode(TransformGizmo.Mode.ROTATE);
		addEventListener(UIEvents.DRAG_END, e -> transformGizmo.onMouseRelease(null));
	}

	void kind(Kind kind) {
		transformGizmo.setMode(switch (kind) {
			case ROTATION -> TransformGizmo.Mode.ROTATE;
			case POSITION -> TransformGizmo.Mode.TRANSLATE;
			case SCALE -> TransformGizmo.Mode.SCALE;
		});
	}

	@Override
	protected void renderAfterWorld(MultiBufferSource buffers, float partialTicks) {
		player.draw(screen.animation(), screen.time(), false, new PoseStack(), buffers);
		if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch();
		if (trail) drawTrail(buffers.getBuffer(RenderType.debugQuads()));
		transformGizmo.setEnabled(screen.canEdit());
		super.renderAfterWorld(buffers, partialTicks);
	}

	private void drawTrail(VertexConsumer quads) {
		List<PreviewPlayer.Blade> swing = player.swing();
		for (int i = 1; i < swing.size(); i++) {
			PreviewPlayer.Blade from = swing.get(i - 1), to = swing.get(i);
			float middle = (from.time() + to.time()) / 2;
			boolean hit = screen.bands().stream().anyMatch(band -> band.hit() && middle >= band.from() && middle < band.to());
			int color = hit ? 0xE8622C : 0x3F62A8, alpha = hit ? 0xB0000000 : 0x60000000;
			quads.addVertex(from.handle()).setColor(color | 0x10000000);
			quads.addVertex(from.tip()).setColor(color | alpha);
			quads.addVertex(to.tip()).setColor(color | alpha);
			quads.addVertex(to.handle()).setColor(color | 0x10000000);
		}
	}

	UIElement trailToggle() {
		return new Toggle().setText("ucm.animator.trail").setOn(true, false).setOnToggleChanged(on -> trail = on).layout(l -> l.width(46))
			.style(s -> s.tooltips(Component.translatable("ucm.animator.trail.tooltip")));
	}

	@Override
	protected void onMouseDown(UIEvent event) {
		super.onMouseDown(event);
		if (event.propagationStopped || event.button != 0 || event.target != scene || !player.isPosed()) return;
		getMouseRay().ifPresent(this::pick);
	}

	private void pick(Ray ray) {
		String closest = null;
		float distance = Float.MAX_VALUE;
		Vector2f hit = new Vector2f();
		for (String bone : PreviewPlayer.BONES) {
			PreviewPlayer.Posed posed = player.posed(bone);
			if (bone.endsWith("_item") && !screen.holds(bone)) continue;
			Matrix4f inverse = posed.matrix().scale(1 / 16F).invert();
			Vector3f from = inverse.transformPosition(new Vector3f(ray.startPos()));
			Vector3f along = inverse.transformDirection(new Vector3f(ray.endPos()).sub(ray.startPos()));
			if (Intersectionf.intersectRayAab(from, along, posed.min(), posed.max(), hit) && hit.x < distance) {
				distance = hit.x;
				closest = bone;
			}
		}
		if (closest != null) screen.select(closest);
	}
}
