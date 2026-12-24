package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.editor.anim.HitOutline;
import com.alexander.ucm.editor.anim.Flight;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Walk;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.lowdragmc.lowdraglib2.client.scene.WorldSceneRenderer;
import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.SceneEditor;
import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.sceneobject.utils.TransformGizmo;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.math.ITransform;
import com.lowdragmc.lowdraglib2.math.Ray;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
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
import java.util.function.Predicate;
import java.util.stream.Stream;

final class ThirdPersonView extends SceneEditor {
	private static final int HITTING = 0x58F0642A, WAITING = 0x28F0642A, EDGE = 0xFFFF8A50, OTHER_FILL = 0x14C8C8C8, OTHER_LINE = 0x90C8C8C8;
	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private final ITransform bone, hit;
	private final PathHandle path;
	private final RowHitHandle rowHit;
	private final RowPathHandle rowPath;
	private final ThrownPreview thrown;
	final Aim aim;
	final TargetPreview dummy;
	final Ground ground;
	private boolean trail = true;
	private float zoom = 3.6F, middle = 1;
	private boolean wide;
	float barEnd;
	@Nullable
	private Vector2i grabbed;
	private final Map<String, Shape> shapes = new HashMap<>();

	private Vector3f stands = new Vector3f();

	private record Shape(List<Vector3f> faces, List<Vector3f> edges) {
	}

	ThirdPersonView(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
		bone = new BoneHandle(screen);
		hit = new HitHandle(screen, player);
		path = new PathHandle(screen);
		rowHit = new RowHitHandle(screen);
		rowPath = new RowPathHandle(screen);
		thrown = new ThrownPreview(screen, player);
		aim = new Aim(screen, player);
		dummy = new TargetPreview(screen, player, thrown, this::targetInView);
		topBar.setDisplay(false);
		gizmoBar.setDisplay(false);
		ground = new Ground(screen, scene);
		scene.setCenter(new Vector3f(0, 1, 0)).setZoom(zoom).setCameraYawAndPitch(125, 15);
		setTransformGizmoTarget(bone);
		transformGizmo.setMode(TransformGizmo.Mode.ROTATE);
		addEventListener(UIEvents.DRAG_END, e -> {
			transformGizmo.onMouseRelease(null);
			isCameraMoving = false;
		});
	}

	void target(Kind kind, Tab tab) {
		ITransform target = tab == Tab.HIT ? hit : screen.whole() ? path : aim.isOn() ? aim : screen.hinges.isMoving() ? screen.hinges : row();
		if (transformGizmo.getTargetTransform() != target) setTransformGizmoTarget(target);
		transformGizmo.setMode(target != bone ? TransformGizmo.Mode.TRANSLATE : switch (kind) {
			case ROTATION -> TransformGizmo.Mode.ROTATE;
			case POSITION -> TransformGizmo.Mode.TRANSLATE;
			case SCALE -> TransformGizmo.Mode.SCALE;
		});
		if (!screen.onAttack() && !canGrab()) transformGizmo.setEnabled(false);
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
			for (Vec3 spot : rows.walk().spots()) {
				Vec3 at = new Vec3(ahead(spot));
				walked = walked.minmax(new AABB(at, at));
			}
		}
		return walked.inflate(0.3);
	}

	private List<AABB> room(List<AABB> way) {
		EntityDimensions size = size();
		List<Vec3> spots = screen.whole() ? screen.flight().spots() : List.of(Vec3.ZERO);
		List<AABB> room = new ArrayList<>(spots.stream().map(spot -> size.makeBoundingBox(new Vec3(ahead(spot)))).toList());
		if (!way.isEmpty()) room.add(room.getFirst().minmax(way.getFirst()));
		room.addAll(way);
		return room;
	}

	private EntityDimensions size() {
		return (screen.mob() == null ? EntityType.PLAYER : screen.mob()).getDimensions();
	}

	private boolean canGrab() {
		if (screen.inFirstPerson()) return false;
		if (screen.onAttack()) return screen.hitKeys().canShape() && !screen.onBlade();
		if (aim.isOn() || screen.hinges.isMoving()) return true;
		if (screen.rows.picked() != null) return rowHit.isOn() || rowPath.isOn();
		return transformGizmo.getTargetTransform() == bone && screen.canEdit() && screen.preview().posed(screen.bone()) != null;
	}

	@Override
	protected void renderAfterWorld(MultiBufferSource buffers, float partialTicks) {
		Pose shown = screen.pose(false);
		stands = ahead(shown.spot());
		HitboxRow row = screen.rowPreview.hitbox();
		player.cut = row != null && row.blade() ? row : null;
		if (screen.whole()) {
			drawMove(shown, buffers);
			transformGizmo.setEnabled(!screen.inFirstPerson());
			super.renderAfterWorld(buffers, partialTicks);
			return;
		}
		thrown.hands(() -> screen.preview().draw(shown.animation(), shown.seconds(), shown.stack(), buffers));
		thrown.draw(buffers);
		dummy.draw(buffers);
		if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch();
		Preview.Posed selected = screen.onAttack() || screen.rows.picked() != null ? null : screen.preview().seen(screen.bone());
		if (!screen.onAttack()) drawMoved(buffers);
		if (selected != null) {
			if (!ModelAnimator.ITEMS.contains(screen.bone())) Highlight.tint(Highlight.corners(selected), buffers);
			Highlight.outline(edges(screen.bone(), selected), buffers);
		}
		if (trail && screen.mob() == null) drawTrail(player.cut, buffers.getBuffer(RenderType.debugQuads()));
		if (aim.isOn()) aim.drawKeys(buffers.getBuffer(RenderType.lines()));
		if (screen.hinges.isOn()) drawPoint(buffers.getBuffer(RenderType.lines()));
		if (screen.onBlade()) drawBlade(buffers);
		else if (screen.shownHit() != null) drawHits(buffers);
		else drawRows(shown, buffers);
		transformGizmo.setEnabled(canGrab());
		super.renderAfterWorld(buffers, partialTicks);
	}

	@Override
	protected void drawChildren(GUIContext context) {
		super.drawChildren(context);
		if (dummy.note() == null) return;
		Component note = Timeline.text(dummy.note());
		Font font = context.mc.font;
		Vector2f at = onScreen(dummy.head());
		int wide = font.width(note), left = (int) getPositionX() + 3, top = (int) Math.max(getPositionY(), barEnd) + 3;
		int right = (int) (getPositionX() + getSizeWidth()) - wide - 3, bottom = (int) (getPositionY() + getSizeHeight()) - 22;
		int x = Math.max(left, Math.min(right, Math.round(at.x) - wide / 2)), y = Math.max(top, Math.min(bottom, Math.round(at.y) - 12));
		context.graphics.fill(x - 1, y - 1, x + wide, y + 8, 0x80000000);
		context.graphics.drawString(font, note, x, y, 0xFFFFFFFF, false);
	}

	private Vector2f onScreen(Vec3 spot) {
		Vector3f at = camera().transformProject(spot.toVector3f());
		return new Vector2f(scene.getContentX() + (at.x + 1) / 2 * scene.getContentWidth(), scene.getContentY() + (1 - at.y) / 2 * scene.getContentHeight());
	}

	private Matrix4f camera() {
		WorldSceneRenderer renderer = scene.getRenderer();
		return new Matrix4f().setPerspective((float) Math.toRadians(renderer.getFov()), scene.getContentWidth() / scene.getContentHeight(), 0.1F, 1000).lookAt(renderer.getEyePos(), renderer.getLookAt(), renderer.getWorldUp());
	}

	private boolean targetInView() {
		return isInView(dummy.way());
	}

	private boolean isInView(List<AABB> boxes) {
		FrustumIntersection view = new FrustumIntersection(camera());
		return boxes.stream().allMatch(box -> view.intersectAab(box.getMinPosition().toVector3f(), box.getMaxPosition().toVector3f()) == FrustumIntersection.INSIDE);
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
		LevelRenderer.renderLineBox(new PoseStack(), lines, at.x - 0.04, at.y - 0.04, at.z - 0.04, at.x + 0.04, at.y + 0.04, at.z + 0.04, 1, 0.8F, 0.3F, 1);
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
		aim.release();
		screen.hinges.release();
	}

	static Vector3f ahead(Vec3 spot) {
		return new Vector3f((float) -spot.z, (float) spot.y, (float) spot.x);
	}

	private void drawMove(Pose shown, MultiBufferSource buffers) {
		thrown.hands(() -> player.draw(shown.animation(), shown.seconds(), shown.stack(), buffers));
		thrown.draw(buffers);
		dummy.draw(buffers);
		if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch();
		for (Band band : screen.bands()) {
			if (!band.hit() || !band.at(screen.time())) continue;
			float progress = band.progress(screen.time());
			for (Move.Hit hit : screen.attack().move().phases().get(band.phase()).hits()) {
				if (hit.thrown() != null || !hit.active(progress, progress)) continue;
				if (hit.area().shape() != Move.Shape.BLADE) {
					drawHit(hit, progress, shown.spot(), HITTING, EDGE, buffers);
					continue;
				}
				Blade now = blade(hit, shown.seconds());
				float reach = player.reach(hit);
				line(buffers.getBuffer(RenderType.lines()), scene(now.reaching(reach * hit.from()).tip()), scene(now.reaching(reach * hit.to()).tip()), EDGE);
			}
		}
		ThrownPreview.Throw flying = thrown.flying();
		if (flying != null) drawHit(flying.hit(), 0, flying.spot(), HITTING, EDGE, buffers);
		VertexConsumer lines = buffers.getBuffer(RenderType.lines());
		Flight flight = screen.flight();
		for (Band band : screen.bands()) {
			if (band.phase() < 0) continue;
			Vec3 start = flight.spots().get(flight.starts()[band.phase()]);
			for (Move.Spot key : screen.attack().spots(band.phase())) {
				if (band.time(key.at()) > band.to() + 0.0005F) continue;
				boolean current = band.phase() == screen.movePhase() && key.equals(screen.moveKeys().current());
				drawKey(start.add(key.to()), current, lines);
			}
		}
		for (int i = 1; i < flight.spots().size(); i++) {
			boolean picked = flight.phase(i - 1) == screen.movePhase();
			line(lines, ahead(flight.spots().get(i - 1)), ahead(flight.spots().get(i)), picked ? EditorTheme.current().selected : 0xFF000000 | EditorTheme.current().trail);
		}
	}

	private static void drawKey(Vec3 spot, boolean current, VertexConsumer lines) {
		Vector3f at = ahead(spot);
		LevelRenderer.renderLineBox(new PoseStack(), lines, at.x - 0.12, at.y - 0.12, at.z - 0.12, at.x + 0.12, at.y + 0.12, at.z + 0.12, 1, current ? 0.8F : 1, current ? 0.3F : 1, 1);
	}

	private void drawRows(Pose shown, MultiBufferSource buffers) {
		Rows rows = screen.rowPreview.rows(shown.animation().id());
		Rows.Row picked = screen.rows.picked();
		if (rows == null || picked == null || !screen.preview().isPosed()) return;
		Rows.Spot spot = picked.spot();
		if (spot.kind() == Rows.Kind.MOVEMENT) drawWalk(rows, picked, buffers.getBuffer(RenderType.lines()));
		if (spot.kind() != Rows.Kind.HITBOXES) return;
		rows.hitboxes().forEach((at, other) -> {
			if (at.equals(spot) || !screen.rowPreview.canHit(other) || !(other.hit().thrown() != null ? thrown.isOut(other) : RowPreview.isOut(other, screen.time()))) return;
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
		drawHit(row.hit(), row.progress(screen.time()), rows.walk().at(from), fill, edge, buffers);
	}

	private void drawWalk(Rows rows, Rows.Row picked, VertexConsumer lines) {
		AnimationMovement row = rows.movement(picked.spot());
		if (row == null) return;
		Walk walk = rows.walk();
		float current = rows.keys().at(picked.spot(), screen.time());
		for (float key : picked.keys()) drawKey(walk.starts().get(row).add(rows.keys().way(picked.spot(), key)), key == current, lines);
		for (int i = 1; i < walk.spots().size(); i++) {
			float middle = (i - 0.5F) / 20;
			boolean moves = middle > row.from() && middle < row.to();
			line(lines, ahead(walk.spots().get(i - 1)), ahead(walk.spots().get(i)), moves ? EditorTheme.current().selected : 0xFF000000 | EditorTheme.current().trail);
		}
	}

	private void drawTrail(@Nullable HitboxRow cut, VertexConsumer quads) {
		boolean sameHand = cut != null && Hits.hand(player, cut.hit().hand()) == aim.hand();
		List<PreviewPlayer.Moment> swing = player.trail(aim.hand());
		for (int i = 1; i < swing.size(); i++) {
			PreviewPlayer.Moment from = swing.get(i - 1), to = swing.get(i);
			float middle = (from.time() + to.time()) / 2;
			if (screen.bladeHits(screen.shownHit(), middle) || sameHand && RowPreview.isOut(cut, middle)) continue;
			boolean hit = screen.bands().stream().anyMatch(band -> band.hit() && band.at(middle));
			int color = hit ? 0xF0642A : EditorTheme.current().trail, alpha = hit ? 0xC0000000 : 0x80000000;
			quads.addVertex(scene(from.blade().hand())).setColor(color | 0x10000000);
			quads.addVertex(scene(from.blade().tip())).setColor(color | alpha);
			quads.addVertex(scene(to.blade().tip())).setColor(color | alpha);
			quads.addVertex(scene(to.blade().hand())).setColor(color | 0x10000000);
		}
	}

	private Vector3f scene(Vec3 fromEyes) {
		return fromEyes.add(0, player.getEyeHeight(), 0).toVector3f().add(stands);
	}

	private void drawBlade(MultiBufferSource buffers) {
		if (!player.isPosed()) return;
		List<Move.Hit> all = screen.attack().move().phases().get(screen.hitPhase()).hits();
		for (int i = 0; i < all.size(); i++) {
			Move.Hit other = all.get(i);
			if (i != screen.hitKeys().box() && other.area().shape() == Move.Shape.BLADE) drawOther(other, time -> screen.bladeHits(other, time), buffers);
		}
		Move.Hit hit = screen.shownHit();
		drawBlade(hit, time -> screen.bladeHits(hit, time), buffers);
	}

	private void drawOther(Move.Hit hit, Predicate<Float> out, MultiBufferSource buffers) {
		float reach = player.reach(hit), near = reach * hit.from(), far = reach * hit.to();
		sweep(buffers.getBuffer(RenderType.debugQuads()), swept(hit, out, reach), near, far, OTHER_FILL);
		if (out.test(screen.time())) drawNow(hit, near, far, OTHER_LINE, buffers);
	}

	private void drawBlade(Move.Hit hit, Predicate<Float> out, MultiBufferSource buffers) {
		float reach = player.reach(hit), near = reach * hit.from(), far = reach * hit.to();
		List<Blade> swept = swept(hit, out, reach);
		if (swept.isEmpty()) return;
		sweep(buffers.getBuffer(RenderType.debugQuads()), swept, near, far, HITTING);
		VertexConsumer lines = buffers.getBuffer(RenderType.lines());
		for (int i = 1; i < swept.size(); i++) line(lines, scene(swept.get(i - 1).reaching(far).tip()), scene(swept.get(i).reaching(far).tip()), EDGE);
		for (Blade side : List.of(swept.getFirst(), swept.getLast())) line(lines, scene(side.reaching(near).tip()), scene(side.reaching(far).tip()), EDGE);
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
			for (Blade corner : List.of(from.reaching(near), from.reaching(far), to.reaching(far), to.reaching(near))) quads.addVertex(scene(corner.tip())).setColor(color);
		}
	}

	private void drawHits(MultiBufferSource buffers) {
		float progress = screen.hitKeys().time();
		List<Move.Hit> all = screen.attack().move().phases().get(screen.hitPhase()).hits();
		for (int i = 0; i < all.size(); i++) {
			Move.Hit other = all.get(i);
			if (i != screen.hitKeys().box() && other.area().shape() != Move.Shape.BLADE && other.active(progress, progress)) drawHit(other, progress, Vec3.ZERO, OTHER_FILL, OTHER_LINE, buffers);
		}
		if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(RenderType.lines());
		Band band = screen.hitBand();
		float now = band == null ? -1 : band.progress(screen.time());
		boolean hitting = screen.shownHit().thrown() != null ? thrown.flying() != null : band != null && band.at(screen.time()) && screen.shownHit().active(now, now);
		drawHit(screen.shownHit(), progress, Vec3.ZERO, hitting ? HITTING : WAITING, EDGE, buffers);
	}

	private void drawHit(Move.Hit hit, float progress, Vec3 from, int fill, int edge, MultiBufferSource buffers) {
		Vec3 at = new Vec3(ahead(from));
		Move.Area area = hit.at(progress);
		Entity who = screen.preview().entity();
		List<List<Vec3>> loops = (hit.thrown() != null ? thrown.box(hit) : HitOutline.loops(area, who.getEyeHeight(), who.getBbHeight())).stream().map(loop -> loop.stream().map(at::add).toList()).toList();
		if (hit.thrown() != null) {
			line(buffers.getBuffer(RenderType.lines()), thrown.eyes().add(at).toVector3f(), thrown.far(hit).add(at).toVector3f(), edge);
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
		if (from.equals(to)) return;
		Vector3f along = new Vector3f(to).sub(from).normalize();
		lines.addVertex(from).setColor(color).setNormal(along.x, along.y, along.z);
		lines.addVertex(to).setColor(color).setNormal(along.x, along.y, along.z);
	}

	void zoomBack(boolean back) {
		if (!back) {
			if (!wide) zoom = scene.camZoom();
			return;
		}
		scene.setCenter(new Vector3f(0, middle, 0)).setZoom(zoom);
		wide = false;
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
		ThrownPreview.Throw toss = thrown.thrown();
		if (toss != null) far.z = Math.max(far.z, (float) toss.spot().x + toss.hit().area().range());
		far.z = Math.max(far.z, (float) dummy.far() - 2);
		float high = (float) flight.peak();
		scene.setCenter(new Vector3f(far.x / 2, 1 + high / 2, far.z / 2)).setZoom(4 + 1.1F * Math.max(high, far.length()));
	}

	void fitRows() {
		if (wide) zoomBack(true);
		List<AABB> far = new ArrayList<>(dummy.way());
		Rows rows = screen.rowPreview.rows();
		if (rows != null && !rows.walk().starts().isEmpty()) far.add(size().makeBoundingBox(new Vec3(ahead(rows.walk().spots().getLast()))));
		if (far.isEmpty() || isInView(far)) return;
		AABB all = far.stream().reduce(size().makeBoundingBox(Vec3.ZERO), AABB::minmax);
		float across = (float) Math.max(all.getYsize(), Math.hypot(all.getXsize(), all.getZsize()));
		zoomBack(false);
		scene.setCenter(all.getCenter().toVector3f()).setZoom(Math.max(zoom, 1 + 2.6F * across / 1.8F));
		wide = true;
	}

	void fit(@Nullable Move.Hit hit) {
		if (hit == null) return;
		double reach = screen.onBlade() ? player.reach(hit) : hit.path(0, 1).stream().mapToDouble(area -> area.reach() + area.offset().length()).max().orElseThrow();
		scene.setZoom(Math.max(scene.camZoom(), 2 + 1.2F * (float) Math.max(reach, dummy.far())));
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
		if (event.button == 0 && transformGizmo.getHoverHandle() != null) screen.play(false);
		super.onMouseDown(event);
		boolean onRow = event.target == scene && screen.rows.picked() != null;
		if (event.button == 0) grabbed = (event.propagationStopped || onRow) && !screen.onAttack() ? new Vector2i((int) event.x, (int) event.y) : null;
		if (event.propagationStopped || onRow || event.button != 0 || event.target != scene || screen.whole() || !screen.preview().isPosed()) return;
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
		Float key = aim.isOn() ? aim.key(ray) : null;
		if (key != null) {
			screen.scrub(key);
			return;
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
	}
}
