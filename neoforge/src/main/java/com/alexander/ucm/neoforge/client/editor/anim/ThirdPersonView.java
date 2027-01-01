package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.HitOutline;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Walk;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.client.anim.Corners;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.client.scene.WorldSceneRenderer;
import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.SceneEditor;
import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.sceneobject.utils.TransformGizmo;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.math.ITransform;
import com.lowdragmc.lowdraglib2.math.Ray;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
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
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

final class ThirdPersonView extends SceneEditor {
	private static final int HITTING = 0x58F0642A, WAITING = 0x28F0642A, EDGE = 0xFFFF8A50, OTHER_FILL = 0x14C8C8C8, OTHER_LINE = 0x90C8C8C8;
	// debugQuads writes depth, so overlapping pieces of a swing fight
	private static final RenderType TRAIL = RenderType.create("ucm_editor_trail", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
		RenderType.CompositeState.builder()
			.setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
			.setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
			.setCullState(RenderStateShard.NO_CULL)
			.setWriteMaskState(RenderStateShard.COLOR_WRITE)
			.createCompositeState(false));
	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private final BoneHandle bone;
	private final RowHitHandle rowHit;
	private final RowPathHandle rowPath;
	private final ThrownPreview thrown;
	final Aim aim;
	final TargetPreview dummy;
	final Ground ground;
	final PreviewEffects effects;
	final Views views;
	private final PreviewStage.Eye eye = new PreviewStage.Eye();
	private boolean trail = true;
	private float zoom = 3.6F, centerY = 1;
	private boolean zoomedOut;
	@Nullable
	private Vector2i pressed, menuAt;
	private Vector3f menuEye = new Vector3f();
	private boolean onHandle;
	private final Map<String, Shape> shapes = new HashMap<>();

	private Vector3f stands = new Vector3f();

	private record Shape(List<Vector3f> faces, List<Vector3f> edges) {
	}

	ThirdPersonView(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
		bone = new BoneHandle(screen);
		rowHit = new RowHitHandle(screen);
		rowPath = new RowPathHandle(screen);
		thrown = new ThrownPreview(screen, player);
		aim = new Aim(screen, player);
		dummy = new TargetPreview(screen, player, thrown, this::targetInView);
		topBar.setDisplay(false);
		gizmoBar.setDisplay(false);
		ground = new Ground(screen, scene, () -> renderAfterWorld(Minecraft.getInstance().renderBuffers().bufferSource(),
			Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)));
		effects = new PreviewEffects(screen, ground, dummy);
		views = new Views(screen, this, scene);
		scene.setBeforeWorldRender(drawn -> {
			if (!views.isFlat()) Backdrop.draw(scene.getRenderer().getEyePos(), Minecraft.getInstance().renderBuffers().bufferSource());
		});
		// ldlib snaps to quarter blocks
		transformGizmo.setSnapTranslate(1 / 16F);
		transformGizmo.setSnapScale(0.1F);
		scene.setCenter(new Vector3f(0, 1, 0)).setZoom(zoom).setCameraYawAndPitch(125, 15);
		setTransformGizmoTarget(bone);
		transformGizmo.setMode(TransformGizmo.Mode.ROTATE);
		// the scene misses mouse up when released outside of it
		addEventListener(UIEvents.DRAG_END, e -> {
			transformGizmo.onMouseRelease(null);
			isCameraMoving = false;
		});
	}

	void target(Kind kind) {
		ITransform target = aim.isOn() ? aim : screen.hinges.isMoving() ? screen.hinges : row();
		if (transformGizmo.getTargetTransform() != target) setTransformGizmoTarget(target);
		transformGizmo.setMode(target != bone ? TransformGizmo.Mode.TRANSLATE : switch (kind) {
			case ROTATION -> TransformGizmo.Mode.ROTATE;
			case POSITION -> TransformGizmo.Mode.TRANSLATE;
			case SCALE -> TransformGizmo.Mode.SCALE;
		});
		if (!canGrab()) transformGizmo.setEnabled(false);
		dummy.refresh();
		List<AABB> way = dummy.way();
		ground.refresh(room(way), walked(), way.isEmpty() ? -1 : way.getFirst().maxZ);
	}

	private ITransform row() {
		Rows.Row picked = screen.rows.picked();
		if (picked == null) return bone;
		return switch (picked.spot().kind()) {
			case HITBOXES -> rowHit;
			case MOVEMENT -> rowPath;
			default -> bone;
		};
	}

	private AABB walked() {
		AABB walked = new AABB(Vec3.ZERO, Vec3.ZERO);
		Rows rows = screen.rowPreview.rows();
		if (rows != null) {
			for (Vec3 spot : screen.rowPreview.path(rows).spots()) {
				Vec3 at = new Vec3(ahead(spot));
				walked = walked.minmax(new AABB(at, at));
			}
		}
		return walked.inflate(0.3);
	}

	private List<AABB> room(List<AABB> way) {
		EntityDimensions size = size();
		List<AABB> room = new ArrayList<>(List.of(size.makeBoundingBox(Vec3.ZERO)));
		if (!way.isEmpty()) room.add(room.getFirst().minmax(way.getFirst()));
		room.addAll(way);
		return room;
	}

	private EntityDimensions size() {
		return (screen.mob() == null ? EntityType.PLAYER : screen.mob()).getDimensions();
	}

	private boolean canGrab() {
		if (screen.inFirstPerson() || screen.combo.elsewhere()) return false;
		if (aim.isOn() || screen.hinges.isMoving()) return true;
		if (screen.rows.picked() != null) return rowHit.isOn() || rowPath.isOn();
		return transformGizmo.getTargetTransform() == bone && screen.canEdit() && screen.preview().posed(screen.bone()) != null;
	}

	// ldlib has set the projection by the time the world draws
	@Override
	public void drawBackgroundAdditional(GUIContext context) {
		views.update();
		super.drawBackgroundAdditional(context);
	}

	@Override
	protected void renderAfterWorld(MultiBufferSource buffers, float partialTicks) {
		Pose shown = screen.pose();
		stands = ahead(shown.spot());
		if (ground.isGrid() && (views.isFlat() || !Backdrop.shows(scene.getRenderer().getEyePos()))) Grid.draw(buffers, scene.getCenter(), views.isFlat() ? scene.getCenter() : scene.getRenderer().getEyePos(), scene.getZoom());
		// posed before the real one, the bones are read from the last draw
		boolean elsewhere = screen.combo.elsewhere();
		Clip clip = elsewhere ? null : screen.clip();
		List<Vector3f> before = Views.onion && clip != null ? ghost(clip.neighbor(screen.time(), false)) : List.of();
		List<Vector3f> after = Views.onion && clip != null ? ghost(clip.neighbor(screen.time(), true)) : List.of();
		HitboxRow row = screen.rowPreview.hitbox();
		player.cut = row != null && row.blade() ? row : null;
		eye.look(scene.getRenderer().getEyePos(), scene.getRenderer().getLookAt());
		effects.seek(eye);
		effects.around(shown, () -> thrown.hands(() -> screen.drawPreview(shown, false, shown.stack(), buffers)));
		thrown.draw(buffers);
		dummy.draw(buffers, effects);
		if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch();
		effects.draw();
		Preview.Posed selected = screen.rows.picked() != null || elsewhere ? null : screen.preview().seen(screen.bone());
		if (!elsewhere) drawMoved(buffers);
		if (selected != null) {
			if (!ModelAnimator.ITEMS.contains(screen.bone())) Highlight.tint(Highlight.corners(selected), buffers);
			Highlight.outline(edges(screen.bone(), selected), buffers);
		}
		if (trail && screen.mob() == null) drawTrail(player.cut, buffers.getBuffer(TRAIL));
		if (aim.isOn() && !elsewhere) aim.drawKeys(buffers.getBuffer(RenderType.lines()));
		if (screen.hinges.isOn() && !elsewhere) drawPoint(buffers.getBuffer(RenderType.lines()));
		drawRows(shown, buffers);
		Highlight.ghost(before, 0x3F9BFF, buffers);
		Highlight.ghost(after, 0xFF8A2A, buffers);
		if (Views.bones) Highlight.bones(screen.preview(), shownBones(), screen.bone(), buffers);
		transformGizmo.setEnabled(canGrab());
		super.renderAfterWorld(buffers, partialTicks);
	}

	private List<Vector3f> ghost(float time) {
		if (Float.isNaN(time)) return List.of();
		Pose shown = screen.pose();
		Vec3 spot = screen.rowPreview.spot(shown.animation().id(), time);
		screen.preview().draw(screen.along.playing(time), shown.animation(), time, new Pose(shown.animation(), time, spot).stack(),
			layer -> new Corners(new ArrayList<>()));
		Set<String> doubles = screen.preview().doubles(), outer = screen.preview().outer();
		return shownBones().stream()
			.filter(name -> !ModelAnimator.ITEMS.contains(name) && !doubles.contains(name) && !outer.contains(name))
			.map(screen.preview()::posed).filter(Objects::nonNull)
			.flatMap(posed -> Highlight.corners(posed).stream()).toList();
	}

	private Matrix4f camera() {
		WorldSceneRenderer renderer = scene.getRenderer();
		return views.projection().lookAt(renderer.getEyePos(), renderer.getLookAt(), renderer.getWorldUp());
	}

	private boolean targetInView() {
		return isInView(dummy.way());
	}

	private boolean isInView(List<AABB> boxes) {
		FrustumIntersection view = new FrustumIntersection(camera());
		return boxes.stream().allMatch(box -> view.intersectAab(box.getMinPosition().toVector3f(), box.getMaxPosition().toVector3f())
			== FrustumIntersection.INSIDE);
	}

	private void drawMoved(MultiBufferSource buffers) {
		List<Vector3f> cubes = new ArrayList<>(), edges = new ArrayList<>();
		for (String name : screen.hinges.moved()) {
			Preview.Posed along = screen.preview().seen(name);
			if (along == null) continue;
			if (!ModelAnimator.ITEMS.contains(name)) cubes.addAll(Highlight.corners(along));
			edges.addAll(edges(name, along));
		}
		if (!edges.isEmpty()) Highlight.moved(cubes, edges, buffers);
	}

	private void drawPoint(VertexConsumer lines) {
		Vector3f at = screen.hinges.position();
		LevelRenderer.renderLineBox(new PoseStack(), lines, at.x - 0.04, at.y - 0.04, at.z - 0.04, at.x + 0.04, at.y + 0.04, at.z + 0.04,
			1, 0.8F, 0.3F, 1);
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
		bone.release();
		aim.release();
		screen.hinges.release();
	}

	static Vector3f ahead(Vec3 spot) {
		return new Vector3f((float) -spot.z, (float) spot.y, (float) spot.x);
	}

	private static void drawKey(Vec3 spot, boolean current, VertexConsumer lines) {
		Vector3f at = ahead(spot);
		LevelRenderer.renderLineBox(new PoseStack(), lines, at.x - 0.12, at.y - 0.12, at.z - 0.12, at.x + 0.12, at.y + 0.12, at.z + 0.12,
			1, current ? 0.8F : 1, current ? 0.3F : 1, 1);
	}

	private void drawRows(Pose shown, MultiBufferSource buffers) {
		Rows rows = screen.rowPreview.rows(shown.animation().id());
		Rows.Row picked = screen.rows.picked();
		if (rows == null || picked == null || !screen.preview().isPosed()) return;
		Rows.Spot spot = picked.spot();
		if (spot.kind() == Rows.Kind.MOVEMENT) drawWalk(rows, picked, buffers.getBuffer(RenderType.lines()));
		if (spot.kind() != Rows.Kind.HITBOXES) return;
		rows.hitboxes().forEach((at, other) -> {
			if (at.equals(spot) || !screen.rowPreview.canHit(other)) return;
			boolean out = other.hit().thrown() != null ? thrown.isOut(other) : RowPreview.isOut(other, screen.time());
			if (!out) return;
			if (other.blade()) drawOther(other.hit(), time -> RowPreview.isOut(other, time), buffers);
			else drawShape(other, rows, OTHER_FILL, OTHER_LINE, buffers);
		});
		if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(RenderType.lines());
		HitboxRow row = screen.rowPreview.hitbox();
		if (row == null) return;
		if (row.blade()) {
			drawBlade(row.hit(), time -> RowPreview.isOut(row, time), buffers);
			return;
		}
		boolean out = row.hit().thrown() != null ? thrown.flying() != null : RowPreview.isOut(row, screen.time());
		boolean faint = !out && row.hit().area().shape() == Move.Shape.SPHERE;
		drawShape(row, rows, out ? HITTING : WAITING, faint ? EDGE & 0x90FFFFFF : EDGE, buffers);
	}

	private void drawShape(HitboxRow row, Rows rows, int fill, int edge, MultiBufferSource buffers) {
		float from = row.hit().thrown() != null ? row.from() : screen.time();
		drawHit(row.hit(), row.progress(screen.time()), screen.rowPreview.walk(rows).at(from), fill, edge, buffers);
	}

	private void drawWalk(Rows rows, Rows.Row picked, VertexConsumer lines) {
		AnimationMovement row = rows.movement(picked.spot());
		if (row == null) return;
		Walk walk = screen.rowPreview.path(rows);
		float current = rows.keys().at(picked.spot(), screen.time());
		for (float key : picked.keys()) drawKey(walk.origin(row, key).add(rows.keys().way(picked.spot(), key)), key == current, lines);
		for (int i = 1; i < walk.spots().size(); i++) {
			float middle = (i - 0.5F) * walk.step();
			boolean moves = middle > row.from() && middle < row.to();
			line(lines, ahead(walk.spots().get(i - 1)), ahead(walk.spots().get(i)),
				moves ? EditorTheme.current().selected : 0xFF000000 | EditorTheme.current().trail);
		}
	}

	private void drawTrail(@Nullable HitboxRow cut, VertexConsumer quads) {
		boolean sameHand = cut != null && Hits.hand(player, cut.hit().hand()) == aim.hand();
		List<PreviewPlayer.Moment> swing = player.trail(aim.hand());
		for (int i = 1; i < swing.size(); i++) {
			PreviewPlayer.Moment from = swing.get(i - 1), to = swing.get(i);
			float middle = (from.time() + to.time()) / 2;
			if (sameHand && RowPreview.isOut(cut, middle)) continue;
			int color = EditorTheme.current().trail;
			quads.addVertex(scene(from.blade().hand())).setColor(color | 0x10000000);
			quads.addVertex(scene(from.blade().tip())).setColor(color | 0x80000000);
			quads.addVertex(scene(to.blade().tip())).setColor(color | 0x80000000);
			quads.addVertex(scene(to.blade().hand())).setColor(color | 0x10000000);
		}
	}

	private Vector3f scene(Vec3 fromEyes) {
		return fromEyes.add(0, player.getEyeHeight(), 0).toVector3f().add(stands);
	}

	private void drawOther(Move.Hit hit, Predicate<Float> out, MultiBufferSource buffers) {
		float reach = player.reach(hit), near = reach * hit.from(), far = reach * hit.to();
		sweep(buffers.getBuffer(TRAIL), swept(hit, out, reach), near, far, OTHER_FILL);
		if (out.test(screen.time())) drawNow(hit, near, far, OTHER_LINE, buffers);
	}

	private void drawBlade(Move.Hit hit, Predicate<Float> out, MultiBufferSource buffers) {
		float reach = player.reach(hit), near = reach * hit.from(), far = reach * hit.to();
		List<Blade> swept = swept(hit, out, reach);
		if (swept.isEmpty()) return;
		sweep(buffers.getBuffer(TRAIL), swept, near, far, HITTING);
		VertexConsumer lines = buffers.getBuffer(RenderType.lines());
		for (int i = 1; i < swept.size(); i++) line(lines, scene(swept.get(i - 1).reaching(far).tip()), scene(swept.get(i).reaching(far).tip()), EDGE);
		for (Blade side : List.of(swept.getFirst(), swept.getLast()))
			line(lines, scene(side.reaching(near).tip()), scene(side.reaching(far).tip()), EDGE);
		if (out.test(screen.time())) drawNow(hit, near, far, EDGE, buffers);
	}

	private void drawNow(Move.Hit hit, float near, float far, int color, MultiBufferSource buffers) {
		Blade now = blade(hit, screen.time());
		line(buffers.getBuffer(RenderType.lines()), scene(now.reaching(near).tip()), scene(now.reaching(far).tip()), color);
	}

	private Blade blade(Move.Hit hit, float time) {
		return swing(hit).min(Comparator.comparingDouble(moment -> Math.abs(moment.time() - time))).orElseThrow().blade();
	}

	private Stream<PreviewPlayer.Moment> swing(Move.Hit hit) {
		return player.trail(Hits.hand(player, hit.hand())).stream();
	}

	private List<Blade> swept(Move.Hit hit, Predicate<Float> out, float reach) {
		return Blade.swept(swing(hit).filter(moment -> out.test(moment.time())).map(PreviewPlayer.Moment::blade).toList(), reach);
	}

	private void sweep(VertexConsumer quads, List<Blade> swept, float near, float far, int color) {
		for (int i = 1; i < swept.size(); i++) {
			Blade from = swept.get(i - 1), to = swept.get(i);
			for (Blade corner : List.of(from.reaching(near), from.reaching(far), to.reaching(far), to.reaching(near)))
				quads.addVertex(scene(corner.tip())).setColor(color);
		}
	}

	private void drawHit(Move.Hit hit, float progress, Vec3 from, int fill, int edge, MultiBufferSource buffers) {
		Vec3 at = new Vec3(ahead(from));
		Move.Area area = hit.at(progress);
		Entity entity = screen.preview().entity();
		List<List<Vec3>> shape = hit.thrown() != null ? thrown.box(hit) : HitOutline.loops(area, entity.getEyeHeight(), entity.getBbHeight());
		List<List<Vec3>> loops = shape.stream().map(loop -> loop.stream().map(at::add).toList()).toList();
		if (hit.thrown() != null) {
			line(buffers.getBuffer(RenderType.lines()), thrown.eyes().add(at).toVector3f(), thrown.far(hit).add(at).toVector3f(), edge);
			// flush the path first, the box walls write depth
			if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(RenderType.lines());
		}
		if (area.shape() != Move.Shape.SPHERE) {
			VertexConsumer quads = buffers.getBuffer(RenderType.debugQuads());
			List<Vec3> low = loops.get(0), high = loops.get(1);
			for (int i = 0; i < low.size(); i++) {
				int next = (i + 1) % low.size();
				for (Vec3 corner : List.of(low.get(i), low.get(next), high.get(next), high.get(i))) quads.addVertex(corner.toVector3f()).setColor(fill);
			}
		}
		VertexConsumer lines = buffers.getBuffer(RenderType.lines());
		for (List<Vec3> loop : loops) {
			for (int i = 0; i < loop.size(); i++) line(lines, loop.get(i).toVector3f(), loop.get((i + 1) % loop.size()).toVector3f(), edge);
		}
		if (area.shape() == Move.Shape.BOX || hit.thrown() != null) {
			for (int i = 0; i < 4; i++) line(lines, loops.get(0).get(i).toVector3f(), loops.get(1).get(i).toVector3f(), edge);
		}
	}

	static void line(VertexConsumer lines, Vector3f from, Vector3f to, int color) {
		// a zero length line has no normal
		if (from.equals(to)) return;
		Vector3f along = new Vector3f(to).sub(from).normalize();
		lines.addVertex(from).setColor(color).setNormal(along.x, along.y, along.z);
		lines.addVertex(to).setColor(color).setNormal(along.x, along.y, along.z);
	}

	void zoomBack(boolean back) {
		if (!back) {
			if (!zoomedOut) zoom = scene.getZoom();
			return;
		}
		scene.setCenter(new Vector3f(0, centerY, 0)).setZoom(zoom);
		zoomedOut = false;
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
		centerY = high / 1.8F;
		zoom = 1 + 2.6F * Math.max(high, wide) / 1.8F;
		zoomBack(true);
	}

	void fitRows() {
		if (zoomedOut) zoomBack(true);
		List<AABB> far = new ArrayList<>(dummy.way());
		Rows rows = screen.rowPreview.rows();
		if (rows != null && !screen.rowPreview.walk(rows).starts().isEmpty()) {
			for (Vec3 spot : screen.rowPreview.walk(rows).spots()) far.add(size().makeBoundingBox(new Vec3(ahead(spot))));
		}
		if (far.isEmpty() || isInView(far)) return;
		AABB all = far.stream().reduce(size().makeBoundingBox(Vec3.ZERO), AABB::minmax);
		float across = (float) Math.max(all.getYsize(), Math.hypot(all.getXsize(), all.getZsize()));
		zoomBack(false);
		scene.setCenter(all.getCenter().toVector3f()).setZoom(Math.max(zoom, 1 + 2.6F * across / 1.8F));
		zoomedOut = true;
	}

	private List<String> shownBones() {
		return screen.preview().bones().stream().filter(name -> screen.mob() != null || !name.endsWith("_item") || player.holds(name)).toList();
	}

	void frame() {
		List<Vector3f> points = framedRow();
		Preview.Posed selected = screen.rows.picked() != null ? null : screen.preview().seen(screen.bone());
		if (selected != null) points = Highlight.corners(selected);
		if (points.isEmpty()) points = shownBones().stream().map(screen.preview()::seen).filter(Objects::nonNull)
			.flatMap(posed -> Highlight.corners(posed).stream()).toList();
		if (points.isEmpty()) return;
		Vector3f min = new Vector3f(points.getFirst()), max = new Vector3f(points.getFirst());
		for (Vector3f point : points) {
			min.min(point);
			max.max(point);
		}
		zoomedOut = false;
		scene.setCenter(new Vector3f(min).add(max).div(2)).setZoom(Math.max(0.6F, 1.6F * min.distance(max)));
	}

	// empty for rows that have no place in the world
	private List<Vector3f> framedRow() {
		Rows rows = screen.rowPreview.rows();
		Rows.Row picked = screen.rows.picked();
		List<Vector3f> points = new ArrayList<>();
		if (rows == null || picked == null) return points;
		HitboxRow row = screen.rowPreview.hitbox();
		if (row != null && row.blade()) {
			float reach = player.reach(row.hit());
			for (Blade blade : swept(row.hit(), time -> RowPreview.isOut(row, time), reach)) {
				points.add(scene(blade.reaching(reach * row.hit().from()).tip()));
				points.add(scene(blade.reaching(reach * row.hit().to()).tip()));
			}
		} else if (row != null) {
			Vector3f at = ahead(screen.rowPreview.walk(rows).at(row.hit().thrown() != null ? row.from() : screen.time()));
			Entity entity = screen.preview().entity();
			Move.Area area = row.hit().at(row.progress(screen.time()));
			List<List<Vec3>> loops = row.hit().thrown() != null ? thrown.box(row.hit())
				: HitOutline.loops(area, entity.getEyeHeight(), entity.getBbHeight());
			for (List<Vec3> loop : loops) for (Vec3 corner : loop) points.add(corner.toVector3f().add(at));
		} else if (rows.movement(picked.spot()) != null) {
			AnimationMovement movement = rows.movement(picked.spot());
			for (float time = movement.from(); time < movement.to() + 0.05F; time += 0.05F) {
				Vector3f at = ahead(screen.rowPreview.path(rows).at(Math.min(time, movement.to())));
				points.add(at);
				points.add(new Vector3f(at).add(0, size().height(), 0));
			}
		}
		return points;
	}

	void reset() {
		views.perspective();
		scene.setCameraYawAndPitch(125, 15);
		fit(size());
	}

	Button spaceButton() {
		Button button = Stage.iconButton(Stage.icon(() -> transformGizmo.getSpace() == TransformGizmo.Space.LOCAL ? "axes_local" : "axes_world",
			() -> false), e -> {
			boolean local = transformGizmo.getSpace() == TransformGizmo.Space.LOCAL;
			transformGizmo.setSpace(local ? TransformGizmo.Space.GLOBAL : TransformGizmo.Space.LOCAL);
			spaceTooltip((Button) e.currentElement);
		});
		spaceTooltip(button);
		return button;
	}

	private void spaceTooltip(Button button) {
		String space = transformGizmo.getSpace() == TransformGizmo.Space.LOCAL ? "local" : "world";
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.space." + space), Component.translatable("ucm.animator.space.tooltip")));
	}

	Button trailButton() {
		Button button = Stage.iconButton(Stage.icon(() -> "trail", () -> trail), e -> {
			trail = !trail;
			Themes.mark((Button) e.currentElement, trail);
		});
		Themes.mark(button, trail);
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.trail"), Component.translatable("ucm.animator.trail.tooltip")));
		return button;
	}

	@Override
	protected void onMouseDown(UIEvent event) {
		if (event.button == 0 && screen.inFirstPerson()) {
			screen.look(false);
			event.stopPropagation();
			return;
		}
		if (event.button == 0 && transformGizmo.getHoverHandle() != null) screen.editing();
		super.onMouseDown(event);
		if (event.button == 1) {
			menuAt = isCameraMoving ? new Vector2i((int) event.x, (int) event.y) : null;
			menuEye = new Vector3f(scene.getRenderer().getEyePos());
		}
		if (event.button != 0) return;
		onHandle = event.propagationStopped;
		pressed = null;
		if (!onHandle && event.target != scene) return;
		boolean picked = !onHandle && screen.rows.picked() == null && screen.preview().isPosed() && getMouseRay().map(this::pick).orElse(false);
		if (!picked) pressed = new Vector2i((int) event.x, (int) event.y);
	}

	@Override
	protected void onMouseUp(UIEvent event) {
		super.onMouseUp(event);
		// flying with wasd keeps the mouse still
		if (event.button == 1 && menuAt != null && menuAt.equals((int) event.x, (int) event.y) && menuEye.equals(scene.getRenderer().getEyePos()))
			views.menu(event);
		if (event.button != 0) return;
		if (pressed != null && pressed.equals((int) event.x, (int) event.y)) {
			boolean hit = screen.preview().isPosed() && getMouseRay().map(this::pick).orElse(false);
			// select("") clears the bone
			if (!hit && !onHandle && !screen.press.closing && screen.rows.picked() == null) screen.select("");
		}
		pressed = null;
	}

	@Override
	protected void onMouseDrag(UIEvent event) {
		if (isCameraMoving && event.target == this) {
			if (event.deltaX == 0 && event.deltaY == 0) return;
			views.perspective();
		}
		super.onMouseDrag(event);
	}

	@Override
	protected void onMouseWheel(UIEvent event) {
		if (isCameraMoving || event.target != scene) {
			super.onMouseWheel(event);
			return;
		}
		views.zoom((float) Math.signum(event.deltaY));
		event.stopPropagation();
	}

	private boolean pick(Ray ray) {
		Float key = aim.isOn() && !screen.combo.elsewhere() ? aim.key(ray) : null;
		if (key != null) {
			screen.scrub(key);
			return true;
		}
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
		return closest != null;
	}
}
