package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.HitOutline;
import com.alexander.ucm.editor.anim.Flight;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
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
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import org.joml.Intersectionf;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class ThirdPersonView extends SceneEditor {
	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private final ITransform bone, hit;
	private final PathHandle path;
	private final Zombie dummy;
	private boolean trail = true;
	private float zoom = 3.6F, middle = 1;
	@Nullable
	private Vector2i grabbed;
	private final Map<String, Shape> shapes = new HashMap<>();

	private record Shape(List<Vector3f> faces, List<Vector3f> edges) {
	}

	ThirdPersonView(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
		bone = new BoneHandle(screen);
		hit = new HitHandle(screen, player);
		path = new PathHandle(screen);
		dummy = EntityType.ZOMBIE.create(player.level());
		dummy.setYBodyRot(180);
		dummy.setYHeadRot(180);
		dummy.yBodyRotO = dummy.yHeadRotO = 180;
		topBar.setDisplay(false);
		gizmoBar.setDisplay(false);
		TrackedDummyWorld world = new TrackedDummyWorld();
		List<BlockPos> floor = BlockPos.betweenClosedStream(-1, -1, -1, 0, -1, 0).map(BlockPos::immutable).toList();
		floor.forEach(pos -> world.addBlock(pos, BlockInfo.fromBlockState(Blocks.SMOOTH_STONE.defaultBlockState())));
		scene.createScene(world).setTickWorld(false).setRenderedCore(floor, null, false);
		scene.setCenter(new Vector3f(0, 1, 0)).setZoom(zoom).setCameraYawAndPitch(125, 15);
		setTransformGizmoTarget(bone);
		transformGizmo.setMode(TransformGizmo.Mode.ROTATE);
		addEventListener(UIEvents.DRAG_END, e -> {
			transformGizmo.onMouseRelease(null);
			isCameraMoving = false;
		});
	}

	void target(Kind kind, AnimationScreen.Tab tab) {
		ITransform target = tab == AnimationScreen.Tab.HIT ? hit : screen.whole() ? path : bone;
		if (transformGizmo.getTargetTransform() != target) setTransformGizmoTarget(target);
		transformGizmo.setMode(target != bone ? TransformGizmo.Mode.TRANSLATE : switch (kind) {
			case ROTATION -> TransformGizmo.Mode.ROTATE;
			case POSITION -> TransformGizmo.Mode.TRANSLATE;
			case SCALE -> TransformGizmo.Mode.SCALE;
		});
		if (target == bone && !canGrab()) transformGizmo.setEnabled(false);
	}

	private boolean canGrab() {
		if (screen.inFirstPerson()) return false;
		if (screen.onAttack()) return screen.hitKeys().canShape() && !screen.onBlade();
		return screen.canEdit() && screen.preview().posed(screen.bone()) != null;
	}

	@Override
	protected void renderAfterWorld(MultiBufferSource buffers, float partialTicks) {
		if (screen.whole()) {
			drawMove(buffers);
			transformGizmo.setEnabled(!screen.inFirstPerson());
			super.renderAfterWorld(buffers, partialTicks);
			return;
		}
		AnimationScreen.Pose shown = screen.pose(false);
		screen.preview().draw(shown.animation(), shown.seconds(), new PoseStack(), buffers);
		if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch();
		Preview.Posed selected = screen.onAttack() ? null : screen.preview().seen(screen.bone());
		if (!screen.onAttack()) drawMoved(buffers);
		if (selected != null) {
			if (!ModelAnimator.ITEMS.contains(screen.bone())) Highlight.tint(Highlight.corners(selected), buffers);
			Highlight.outline(edges(screen.bone(), selected), buffers);
		}
		if (trail && screen.mob() == null) drawTrail(buffers.getBuffer(RenderType.debugQuads()));
		if (screen.onBlade()) drawBlade(buffers);
		else if (screen.shownHit() != null) drawHit(screen.shownHit().at(screen.hitKeys().time()), Vec3.ZERO, screen.bands().stream().anyMatch(band -> band.phase() == screen.hitPhase() && band.at(screen.time())), buffers);
		transformGizmo.setEnabled(canGrab());
		super.renderAfterWorld(buffers, partialTicks);
	}

	private void drawMoved(MultiBufferSource buffers) {
		List<Vector3f> cubes = new ArrayList<>(), edges = new ArrayList<>();
		Map<String, String> parents = screen.preview().parents();
		for (String name : parents.keySet()) {
			if (!MobPose.under(parents, name, screen.bone())) continue;
			Preview.Posed along = screen.preview().seen(name);
			if (along == null) continue;
			if (!ModelAnimator.ITEMS.contains(name)) cubes.addAll(Highlight.corners(along));
			edges.addAll(edges(name, along));
		}
		if (!edges.isEmpty()) Highlight.moved(cubes, edges, buffers);
	}

	private List<Vector3f> edges(String name, Preview.Posed posed) {
		List<Vector3f> faces = posed.faces().get();
		Shape shape = shapes.get(name);
		if (shape == null || !shape.faces.equals(faces)) {
			shape = new Shape(faces, Highlight.edges(faces.stream().map(face -> new Vector3f(face).div(16)).toList()));
			shapes.put(name, shape);
		}
		return Highlight.placed(shape.edges, posed);
	}

	void release() {
		path.release();
	}

	static Vector3f ahead(Vec3 spot) {
		return new Vector3f((float) -spot.z, (float) spot.y, (float) spot.x);
	}

	private void drawMove(MultiBufferSource buffers) {
		AnimationScreen.Pose shown = screen.pose(false);
		Vector3f spot = ahead(shown.spot()), enemy = ahead(shown.enemy());
		PoseStack pose = new PoseStack();
		pose.translate(spot.x, spot.y, spot.z);
		player.draw(shown.animation(), shown.seconds(), false, pose, buffers);
		EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
		dispatcher.setRenderShadow(false);
		dispatcher.render(dummy, enemy.x, enemy.y, enemy.z, 0, 1, new PoseStack(), buffers, LightTexture.FULL_BRIGHT);
		dispatcher.setRenderShadow(true);
		if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch();
		for (Band band : screen.bands()) {
			if (!band.hit() || !band.at(screen.time())) continue;
			Move.Hit hit = screen.attack().hit(band.phase());
			if (hit.area().shape() != Move.Shape.BLADE) {
				drawHit(hit.at(band.progress(screen.time())), shown.spot(), true, buffers);
				continue;
			}
			Blade now = player.swing().stream().min(Comparator.comparingDouble(moment -> Math.abs(moment.time() - shown.seconds()))).orElseThrow().blade().reaching(screen.reach(hit));
			line(buffers.getBuffer(RenderType.lines()), scene(now.hand()).add(spot), scene(now.tip()).add(spot));
		}
		VertexConsumer lines = buffers.getBuffer(RenderType.lines());
		Flight flight = screen.flight();
		for (Band band : screen.bands()) {
			if (band.phase() < 0) continue;
			Vec3 start = flight.spots().get(flight.starts()[band.phase()]);
			for (Move.Spot key : screen.attack().spots(band.phase())) {
				if (band.time(key.at()) > band.to() + 0.0005F) continue;
				boolean current = band.phase() == screen.movePhase() && key.equals(screen.moveKeys().current());
				Vector3f at = ahead(start.add(key.to()));
				float shade = current ? 0.3F : 1;
				LevelRenderer.renderLineBox(new PoseStack(), lines, at.x - 0.12, at.y - 0.12, at.z - 0.12, at.x + 0.12, at.y + 0.12, at.z + 0.12, 1, current ? 0.8F : 1, shade, 1);
			}
		}
		for (int i = 1; i < flight.spots().size(); i++) {
			boolean picked = flight.phase(i - 1) == screen.movePhase();
			line(lines, ahead(flight.spots().get(i - 1)), ahead(flight.spots().get(i)), picked ? EditorTheme.current().selected : 0xFF000000 | EditorTheme.current().trail);
		}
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

	private void drawHit(Move.Area area, Vec3 from, boolean hitting, MultiBufferSource buffers) {
		Vec3 at = new Vec3(ahead(from));
		List<List<Vec3>> loops = HitOutline.loops(area, player.getEyeHeight(), player.getBbHeight()).stream().map(loop -> loop.stream().map(at::add).toList()).toList();
		int alpha = hitting ? 0x58000000 : 0x28000000;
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
		line(lines, from, to, 0xFFFF8A50);
	}

	static void line(VertexConsumer lines, Vector3f from, Vector3f to, int color) {
		if (from.equals(to)) return;
		Vector3f along = new Vector3f(to).sub(from).normalize();
		lines.addVertex(from).setColor(color).setNormal(along.x, along.y, along.z);
		lines.addVertex(to).setColor(color).setNormal(along.x, along.y, along.z);
	}

	void zoomBack(boolean back) {
		if (back) scene.setCenter(new Vector3f(0, middle, 0)).setZoom(zoom);
		else zoom = scene.camZoom();
	}

	void fit(EntityDimensions size) {
		float high = size.height(), wide = size.width();
		for (String name : screen.preview().bones()) {
			Preview.Posed posed = screen.preview().posed(name);
			if (posed == null || posed.min().equals(posed.max())) continue;
			Vector3f pivot = posed.matrix().getTranslation(new Vector3f());
			high = Math.max(high, pivot.y);
			wide = Math.max(wide, 2 * Math.max(Math.abs(pivot.x), Math.abs(pivot.z)));
		}
		middle = high / 1.8F;
		zoom = 1 + 2.6F * Math.max(high, wide) / 1.8F;
		zoomBack(true);
	}

	void fit(Flight flight) {
		Vector3f far = ahead(flight.spots().getLast());
		float high = (float) flight.peak();
		scene.setCenter(new Vector3f(far.x / 2, 1 + high / 2, far.z / 2)).setZoom(4 + 1.1F * Math.max(high, far.length()));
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
		if (event.button == 0 && screen.inFirstPerson()) {
			screen.look(false);
			event.stopPropagation();
			return;
		}
		super.onMouseDown(event);
		if (event.button == 0) grabbed = event.propagationStopped && !screen.onAttack() ? new Vector2i((int) event.x, (int) event.y) : null;
		if (event.propagationStopped || event.button != 0 || event.target != scene || screen.whole() || !screen.preview().isPosed()) return;
		getMouseRay().ifPresent(this::pick);
	}

	@Override
	protected void onMouseUp(UIEvent event) {
		super.onMouseUp(event);
		if (event.button != 0) return;
		if (grabbed != null && grabbed.equals((int) event.x, (int) event.y)) getMouseRay().ifPresent(this::pick);
		grabbed = null;
	}

	private void pick(Ray ray) {
		String closest = null;
		float distance = Float.MAX_VALUE;
		Vector2f hit = new Vector2f();
		for (String bone : screen.preview().bones()) {
			Preview.Posed posed = screen.preview().posed(bone);
			if (posed == null || screen.mob() == null && bone.endsWith("_item") && !player.holds(bone)) continue;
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
