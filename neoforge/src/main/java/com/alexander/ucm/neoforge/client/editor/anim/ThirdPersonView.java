package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.HitOutline;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.SceneEditor;
import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.sceneobject.utils.TransformGizmo;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.math.ITransform;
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
import net.minecraft.world.phys.Vec3;
import org.joml.Intersectionf;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;

final class ThirdPersonView extends SceneEditor {
	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private final ITransform bone, hit;
	private boolean trail = true;
	private float zoom = 3.6F;

	ThirdPersonView(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
		bone = new BoneHandle(screen, player);
		hit = new HitHandle(screen, player);
		topBar.setDisplay(false);
		gizmoBar.setDisplay(false);
		TrackedDummyWorld world = new TrackedDummyWorld();
		List<BlockPos> floor = BlockPos.betweenClosedStream(-1, -1, -1, 0, -1, 0).map(BlockPos::immutable).toList();
		floor.forEach(pos -> world.addBlock(pos, BlockInfo.fromBlockState(Blocks.SMOOTH_STONE.defaultBlockState())));
		scene.createScene(world).setTickWorld(false).setRenderedCore(floor, null, false);
		scene.setCenter(new Vector3f(0, 1, 0)).setZoom(zoom).setCameraYawAndPitch(125, 15);
		setTransformGizmoTarget(bone);
		transformGizmo.setMode(TransformGizmo.Mode.ROTATE);
		addEventListener(UIEvents.DRAG_END, e -> transformGizmo.onMouseRelease(null));
	}

	void target(Kind kind, boolean hitbox) {
		if (transformGizmo.getTargetTransform() != (hitbox ? hit : bone)) setTransformGizmoTarget(hitbox ? hit : bone);
		transformGizmo.setMode(hitbox ? TransformGizmo.Mode.TRANSLATE : switch (kind) {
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
		if (screen.onBlade()) drawBlade(buffers);
		else if (screen.shownHit() != null) drawHit(screen.shownHit().at(screen.hitTime()), buffers);
		transformGizmo.setEnabled(screen.onAttack() ? screen.canShapeHit() && !screen.onBlade() : screen.canEdit());
		super.renderAfterWorld(buffers, partialTicks);
	}

	private void drawTrail(VertexConsumer quads) {
		List<PreviewPlayer.Moment> swing = player.swing();
		for (int i = 1; i < swing.size(); i++) {
			PreviewPlayer.Moment from = swing.get(i - 1), to = swing.get(i);
			float middle = (from.time() + to.time()) / 2;
			if (screen.bladeHits(middle)) continue;
			boolean hit = screen.bands().stream().anyMatch(band -> band.hit() && band.at(middle));
			int color = hit ? 0xF0642A : EditorTheme.current().trail, alpha = hit ? 0xC0000000 : 0x80000000;
			quads.addVertex(scene(from.blade().hand())).setColor(color | 0x10000000);
			quads.addVertex(scene(from.blade().tip())).setColor(color | alpha);
			quads.addVertex(scene(to.blade().tip())).setColor(color | alpha);
			quads.addVertex(scene(to.blade().hand())).setColor(color | 0x10000000);
		}
	}

	private Vector3f scene(Vec3 fromEyes) {
		return fromEyes.add(0, player.getEyeHeight(), 0).toVector3f();
	}

	private void drawBlade(MultiBufferSource buffers) {
		List<PreviewPlayer.Moment> swing = player.swing().stream().filter(moment -> screen.bladeHits(moment.time())).toList();
		if (swing.isEmpty()) return;
		List<Blade> swept = Blade.swept(swing.stream().map(PreviewPlayer.Moment::blade).toList(), screen.reach());
		VertexConsumer quads = buffers.getBuffer(RenderType.debugQuads());
		for (int i = 1; i < swept.size(); i++) {
			Blade from = swept.get(i - 1), to = swept.get(i);
			for (Vec3 corner : List.of(from.hand(), from.tip(), to.tip(), to.hand())) quads.addVertex(scene(corner)).setColor(0x58F0642A);
		}
		VertexConsumer lines = buffers.getBuffer(RenderType.lines());
		for (int i = 1; i < swept.size(); i++) line(lines, scene(swept.get(i - 1).tip()), scene(swept.get(i).tip()));
		for (Blade side : List.of(swept.getFirst(), swept.getLast())) line(lines, scene(side.hand()), scene(side.tip()));
		if (!screen.bladeHits(screen.time())) return;
		Blade now = swing.stream().min(Comparator.comparingDouble(moment -> Math.abs(moment.time() - screen.time()))).orElseThrow().blade().reaching(screen.reach());
		line(lines, scene(now.hand()), scene(now.tip()));
	}

	private void drawHit(Move.Area area, MultiBufferSource buffers) {
		List<List<Vec3>> loops = HitOutline.loops(area, player.getEyeHeight(), player.getBbHeight());
		int alpha = screen.bands().stream().anyMatch(band -> band.phase() == screen.hitPhase() && band.at(screen.time())) ? 0x58000000 : 0x28000000;
		if (area.shape() != Move.Shape.SPHERE) {
			VertexConsumer quads = buffers.getBuffer(RenderType.debugQuads());
			List<Vec3> low = loops.get(0), high = loops.get(1);
			for (int i = 0; i < low.size(); i++) {
				int next = (i + 1) % low.size();
				for (Vec3 corner : List.of(low.get(i), low.get(next), high.get(next), high.get(i))) quads.addVertex(corner.toVector3f()).setColor(0xF0642A | alpha);
			}
		}
		VertexConsumer lines = buffers.getBuffer(RenderType.lines());
		for (List<Vec3> loop : loops) {
			for (int i = 0; i < loop.size(); i++) line(lines, loop.get(i).toVector3f(), loop.get((i + 1) % loop.size()).toVector3f());
		}
		if (area.shape() == Move.Shape.BOX) {
			for (int i = 0; i < 4; i++) line(lines, loops.get(0).get(i).toVector3f(), loops.get(1).get(i).toVector3f());
		}
	}

	private static void line(VertexConsumer lines, Vector3f from, Vector3f to) {
		if (from.equals(to)) return;
		Vector3f along = new Vector3f(to).sub(from).normalize();
		lines.addVertex(from).setColor(0xFFFF8A50).setNormal(along.x, along.y, along.z);
		lines.addVertex(to).setColor(0xFFFF8A50).setNormal(along.x, along.y, along.z);
	}

	void zoomBack(boolean back) {
		if (back) scene.setZoom(zoom);
		else zoom = scene.camZoom();
	}

	void fit(@Nullable Move.Hit hit) {
		if (hit == null) return;
		double reach = screen.onBlade() ? screen.reach() : hit.path(0, 1).stream().mapToDouble(area -> area.reach() + area.offset().length()).max().orElseThrow();
		scene.setZoom(Math.max(scene.camZoom(), 2 + 1.2F * (float) reach));
	}

	UIElement spaceButton() {
		Button button = new Button();
		button.setText("ucm.animator.space.local").setOnClick(e -> {
			boolean world = transformGizmo.getSpace() == TransformGizmo.Space.LOCAL;
			transformGizmo.setSpace(world ? TransformGizmo.Space.GLOBAL : TransformGizmo.Space.LOCAL);
			button.setText(world ? "ucm.animator.space.world" : "ucm.animator.space.local");
		});
		return button.style(s -> s.tooltips(Component.translatable("ucm.animator.space.tooltip")));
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
