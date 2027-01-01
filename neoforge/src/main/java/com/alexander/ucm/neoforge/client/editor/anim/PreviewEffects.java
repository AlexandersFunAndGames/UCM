package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Walk;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.ClientEffects;
import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.neoforge.client.EntityGlows;
import com.alexander.ucm.neoforge.client.PostEffects;
import com.alexander.ucm.neoforge.client.anim.Corners;
import com.alexander.ucm.neoforge.client.anim.SeeThrough;
import com.alexander.ucm.script.compile.Parser;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.client.Camera;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

// plays what the effect rows start in a stage of its own, which follows the preview time
final class PreviewEffects {
	// ticks a seek goes back, and the most a slow frame just ticks on
	private static final int BACK = 100, SKIP = 20;
	// nanoseconds a rebuild should take, when two in a row take twice that the next ones start later
	private static final long BUDGET = 5_000_000;
	private static final float START = -1.0E-4F;

	private final AnimationScreen screen;
	private final Ground ground;
	private final TargetPreview dummy;
	@Nullable
	private Fight fight;
	// one per act of the run, a combo has several
	private List<PreviewContacts> contacts = List.of();
	@Nullable
	private PreviewStage stage;
	private int done;
	// in ticks, the last time shown and the last one the trails took a sample of
	private float clock, laid;
	// the first tick that still has its sounds and freezes to come
	private int loud;
	private int back = BACK, slow;
	private boolean off;
	private Map<ResourceLocation, EffectFile> files;

	PreviewEffects(AnimationScreen screen, Ground ground, TargetPreview dummy) {
		this.screen = screen;
		this.ground = ground;
		this.dummy = dummy;
	}

	// after an edit, the next frame starts over
	void reset() {
		stage = null;
	}

	// it starts or goes on playing from this tick
	void play(int from) {
		reset();
		loud = from;
		back = BACK;
		slow = 0;
	}

	// the end of a run still sounds before it starts over
	void again() {
		if (stage != null) {
			List<Act> acts = screen.rowPreview.acts();
			Entity entity = screen.preview().entity();
			Vec3 stood = entity.position();
			loud = Math.max(loud, acts.getLast().end() - SKIP);
			while (done < acts.getLast().end()) step(acts, entity, ++done, false);
			entity.moveTo(stood);
		}
		screen.playback.frozen = 0;
		play(0);
	}

	// before anything draws, the second view in a frame only brings its own camera
	void seek(Camera eye) {
		Entity entity = screen.preview().entity();
		List<Act> acts = UCMClientConfig.PREVIEW_EFFECTS.get() && entity != null ? screen.rowPreview.acts() : List.of();
		if (acts.isEmpty()) {
			stage = null;
			off = true;
			return;
		}
		float now = screen.rowPreview.tick();
		int target = (int) (now + 0.001F);
		boolean fresh = stage == null || files != ClientEffects.loaded() || fight != dummy.played() || contacts.size() != acts.size()
			|| now < clock || target - done > SKIP;
		// after a jump back the ticks ahead count again
		if (now < clock) loud = Math.min(loud, target + 1);
		if (off) loud = Math.max(loud, target);
		off = false;
		if (fresh) {
			files = ClientEffects.loaded();
			fight = dummy.played();
			contacts = acts.stream().map(act -> act.rows() == null ? null : new PreviewContacts(act.rows())).toList();
			stage = new PreviewStage(ground.level(), screen.playback, entity, dummy.mobs(), screen.player);
			done = Math.max(0, target - back) - 1;
			laid = Float.NaN;
		}
		clock = now;
		stage.eye = eye;
		// a long way behind would play all at once
		if (screen.playback.audible()) loud = Math.max(loud, target - SKIP);
		Vec3 stood = entity.position();
		stage.partial = 0;
		int steps = target - done;
		long began = System.nanoTime();
		while (done < target) step(acts, entity, ++done, done < target);
		// a few ticks say little about a long run
		if (fresh && steps > SKIP) {
			long took = System.nanoTime() - began;
			slow = took > 2 * BUDGET ? slow + 1 : 0;
			if (slow > 1) back = (int) Math.clamp(BUDGET * steps / took, SKIP, BACK);
		}
		if (screen.playback.audible()) loud = Math.max(loud, target + 1);
		stage.partial = Math.max(0, now - target);
		entity.moveTo(stood);
	}

	private void step(List<Act> acts, Entity entity, int tick, boolean pose) {
		int current = 0;
		while (current + 1 < acts.size() && acts.get(current + 1).start() <= tick) current++;
		Act act = acts.get(current);
		float seconds = act.walk().reached(act.played(Math.min(tick, act.end())));
		entity.moveTo(new Vec3(ThirdPersonView.ahead(act.spot(tick))));
		if (fight != null) {
			for (int i = 0; i < dummy.mobs().size(); i++) dummy.mobs().get(i).moveTo(fight.spot(i, tick));
		}
		stage.live = screen.playback.audible() && tick >= loud;
		stage.tick();
		for (Act each : acts) events(each, entity, tick);
		if (fight != null) {
			for (Fight.Blow blow : fight.blows) {
				if (blow.tick() == tick) hit(entity, blow);
			}
		}
		if (contacts.get(current) != null && entity instanceof PreviewPlayer player) {
			touch(contacts.get(current), player, act.animation(), Math.min(seconds, act.animation().length()), tick);
		}
		// the shown tick gets drawn by the real frame
		if (pose) {
			pose(entity, act, tick, seconds);
			stage.trails.lay();
			stage.frameDrawn();
		}
	}

	// what the rows of this act start in this tick, a landing's jump splits it
	private void events(Act act, Entity entity, int tick) {
		if (act.rows() == null || tick < act.start() || tick > act.end()) return;
		// on its own the preview starts over instead of looping
		Animation.Loop loop = screen.combo.active() && act.animation().loop() == Animation.Loop.LOOP ? Animation.Loop.LOOP : Animation.Loop.ONCE;
		float from = tick == act.start() ? START : act.played(tick - 1);
		for (Walk.Span part : act.walk().between(from, act.played(Math.min(tick, act.end())))) {
			for (Rows.Effect row : act.rows().effects(loop, part.from(), part.to())) {
				EffectFile file = shown(row.effect());
				if (file != null) stage.start(file, entity, null, row.values(), null, null);
			}
		}
	}

	private void hit(Entity attacker, Fight.Blow blow) {
		stage.freeze(blow.freeze());
		EffectFile file = shown(blow.effect());
		if (file == null) return;
		Map<String, Float> values = new HashMap<>(blow.told().values());
		values.keySet().retainAll(file.values().defaults().keySet());
		stage.start(file, blow.mob(), blow.told().at(), values, attacker, blow.weapon());
	}

	private void touch(PreviewContacts watched, PreviewPlayer player, Animation animation, float seconds, int tick) {
		watched.tick(player, animation, seconds, tick, ground.level(), (row, touch) -> {
			EffectFile file = shown(row.effect());
			if (file != null) stage.touch(file, player, Hits.hand(player, row.hand()), touch, row.values());
		});
	}

	// without the layers the preview has no place for
	@Nullable
	private static EffectFile shown(@Nullable ResourceLocation effect) {
		EffectFile file = effect == null ? null : ClientEffects.loaded().get(effect);
		return file == null ? null
			: new EffectFile(file.file(), file.json(), file.layers().stream().filter(layer -> gameOnly(layer) == null).toList(), file.values());
	}

	// the rest would go on the real screen or player, or needs the level's own passes
	@Nullable
	private static String gameOnly(EffectFile.Layer layer) {
		return switch (layer) {
			case EffectFile.PhotonFx photon -> "photon";
			case EffectFile.Custom custom -> "addon";
			case EffectFile.EntityLook look when look.look() == EffectFile.EntityLook.Look.OUTLINE -> "outline";
			case EffectFile.EntityLook look when look.look() == EffectFile.EntityLook.Look.AFTERIMAGE -> "afterimage";
			default -> null;
		};
	}

	// seen with your own eyes
	@Nullable
	private static String firstPersonOnly(EffectFile.Layer layer) {
		return switch (layer) {
			case EffectFile.Camera camera -> "camera";
			case EffectFile.Screen screen when screen.look().post() -> "shader";
			default -> null;
		};
	}

	// the line a row gets for what its effects do that the preview leaves out
	@Nullable
	static Component unseen(Rows rows, Rows.Spot spot, boolean player) {
		Set<String> effects = new LinkedHashSet<>(), game = new LinkedHashSet<>(), eyes = new LinkedHashSet<>();
		effectNames(rows.get(spot, "effect"), effects);
		effectNames(rows.actions(spot), effects);
		for (String name : effects) {
			ResourceLocation id = Parser.id(name, rows.animation().getNamespace());
			EffectFile file = id == null ? null : ClientEffects.loaded().get(id);
			if (file == null) continue;
			for (EffectFile.Layer layer : file.layers()) {
				if (gameOnly(layer) != null) game.add(gameOnly(layer));
				// a mob has no first person view
				if (firstPersonOnly(layer) != null) (player ? eyes : game).add(firstPersonOnly(layer));
			}
		}
		if (game.isEmpty()) return eyes.isEmpty() ? null : line("first_person_only", eyes);
		return eyes.isEmpty() ? line("game_only", game) : Component.empty().append(line("first_person_only", eyes)).append("\n").append(line("game_only", game));
	}

	private static Component line(String where, Set<String> parts) {
		return Component.translatable("ucm.animator.rows." + where,
			ComponentUtils.formatList(parts, part -> Component.translatable("ucm.animator.rows.game_only." + part)));
	}

	// the row's own and the ones in its blocks
	private static void effectNames(@Nullable JsonElement json, Set<String> names) {
		if (json instanceof JsonPrimitive p && p.isString()) {
			names.add(p.getAsString());
		} else if (json instanceof JsonArray list) {
			list.forEach(each -> effectNames(each, names));
		} else if (json instanceof JsonObject object) {
			object.entrySet().forEach(entry -> {
				if (entry.getKey().equals("effect") || !(entry.getValue() instanceof JsonPrimitive)) effectNames(entry.getValue(), names);
			});
		}
	}

	// bones and blades are only known from a draw, this one goes nowhere
	private void pose(Entity entity, Act act, int tick, float seconds) {
		if (!stage.anchors.wanted(entity)) return;
		Animation animation = act.animation();
		Pose pose = new Pose(animation, Math.min(seconds, animation.length()), act.spot(tick));
		beginAnchors();
		pose(entity, nowhere -> {
			if (screen.combo.shows()) screen.combo.draw(tick / 20F, screen.player, screen.along.playing(tick / 20F), false, pose.stack(), nowhere);
			else screen.preview().draw(screen.along.playing(pose.seconds()), animation, pose.seconds(), pose.stack(), nowhere);
		});
	}

	private void pose(Entity entity, Consumer<MultiBufferSource> draw) {
		EffectStage before = stage.startPosing();
		try {
			stage.anchors.begin(entity);
			draw.accept(layer -> new Corners(new ArrayList<>()));
		} finally {
			stage.anchors.end();
			EffectStage.stopDrawing(before);
		}
	}

	// the scene's view already has the eye in it
	private void beginAnchors() {
		stage.anchors.beginFrame(RenderSystem.getProjectionMatrix(), RenderSystem.getModelViewMatrix(), Vec3.ZERO);
	}

	// around the draw of the one the effects are on
	void around(Pose shown, Runnable draw) {
		if (stage == null) {
			draw.run();
			return;
		}
		Entity entity = screen.preview().entity();
		Vec3 stood = entity.position();
		stage.flashes.frame();
		beginAnchors();
		around(entity, new Vec3(ThirdPersonView.ahead(shown.spot())), draw);
		entity.moveTo(stood);
	}

	// first person bones don't count as being in the world, the third person ones are in the same place
	void throughEyes(Pose shown, Runnable draw) {
		if (stage == null) {
			draw.run();
			return;
		}
		Entity entity = screen.preview().entity();
		Vec3 stood = entity.position(), at = new Vec3(ThirdPersonView.ahead(shown.spot()));
		stage.flashes.frame();
		// the other view may have found them already
		if (clock != laid) {
			beginAnchors();
			entity.moveTo(at);
			if (stage.anchors.wanted(entity)) pose(entity, nowhere -> screen.drawPreview(shown, false, shown.stack(), nowhere));
		}
		around(entity, at, draw);
		entity.moveTo(stood);
	}

	// the targets go through here too
	void around(Entity entity, Vec3 at, Runnable draw) {
		if (stage == null) {
			draw.run();
			return;
		}
		EffectStage before = stage.startDrawing();
		try {
			entity.moveTo(at);
			stage.anchors.begin(entity);
			draw.run();
		} finally {
			stage.anchors.end();
			EffectStage.stopDrawing(before);
		}
	}

	// after the entities are on screen
	void draw() {
		if (stage == null) return;
		EntityGlows.flush();
		// a paused trail would pile up samples of the same moment
		if (clock != laid) stage.trails.lay();
		laid = clock;
		stage.frameDrawn();
		EffectStage before = stage.startPosing();
		Matrix4fStack view = RenderSystem.getModelViewStack();
		view.pushMatrix();
		try {
			Vec3 eye = stage.camera().getPosition();
			PoseStack around = new PoseStack();
			around.translate(eye.x, eye.y, eye.z);
			stage.particles.render(around, stage.camera(), stage.partial, type -> true);
			view.translate((float) eye.x, (float) eye.y, (float) eye.z);
			RenderSystem.applyModelViewMatrix();
			stage.trails.draw(eye);
			stage.drawCracks(eye);
			stage.world.draw(RenderLevelStageEvent.Stage.AFTER_PARTICLES, eye);
			// a shader pack leaves all but the debris for this one
			if (SeeThrough.shaders()) stage.world.draw(RenderLevelStageEvent.Stage.AFTER_LEVEL, eye);
			stage.texts.draw(new PoseStack(), stage.camera());
		} finally {
			view.popMatrix();
			RenderSystem.applyModelViewMatrix();
			EffectStage.stopDrawing(before);
		}
	}

	Vector3f kick() {
		return stage == null ? new Vector3f() : stage.kicks.turn(stage.now());
	}

	double fov(double fov) {
		return stage == null ? fov : stage.kicks.fov(fov, stage.now());
	}

	void shaders(RenderTarget screen, int x, int y, int width, int height) {
		if (stage != null) PostEffects.view(stage, screen, x, y, width, height);
	}

	// over the first person view, from the corner the pose is at
	void screens(GuiGraphics graphics, int width, int height) {
		if (stage != null) stage.screens.over(graphics, width, height);
	}
}
