package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.HeldEffects;
import com.alexander.ucm.effect.PlayedEffect;
import com.alexander.ucm.move.Touch;
import com.alexander.ucm.neoforge.UCMAttachments;
import com.alexander.ucm.neoforge.client.anim.DraggedWeapon;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.state.States;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ClientEffects {
	// the editor's Play in World, waits for the screen to be gone
	@Nullable
	private static EffectFile preview;
	private static int previewIn;
	private static Map<ResourceLocation, EffectFile> effects = Map.of();
	private static Map<ResourceLocation, List<ResourceLocation>> states = Map.of();

	public static void load(Map<ResourceLocation, String> sent, Map<ResourceLocation, List<ResourceLocation>> sentStates) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		sent.forEach((file, text) -> files.put(file, JsonParser.parseString(text)));
		effects = EffectFile.load(files, ClientParticles.loaded(), ClientParticles.loaded().keySet(), null,
			file -> new Parser(file, new ArrayList<>()));
		states = sentStates;
		if (photon()) PhotonCompat.preload(effects.values());
		for (Entity entity : Minecraft.getInstance().level.entitiesForRendering()) {
			if (!entity.hasData(UCMAttachments.EFFECTS) && !entity.hasData(UCMAttachments.STATES)) continue;
			hold(entity, PlatformHelper.getInstance().heldEffects(entity), PlatformHelper.getInstance().states(entity));
		}
	}

	public static Map<ResourceLocation, EffectFile> loaded() {
		return effects;
	}

	public static void play(PlayedEffect played) {
		EffectFile file = effects.get(played.effect());
		if (file == null) return;
		Entity anchor = null;
		if (played.entity() != PlayedEffect.NO_ENTITY) {
			anchor = EffectStage.GAME.entity(played.entity());
			if (anchor == null) return;
		}
		Entity source = played.source() == PlayedEffect.NO_ENTITY ? null : EffectStage.GAME.entity(played.source());
		Vec3 at = anchor == null || played.weapon() != null ? played.at() : null;
		EffectStage.GAME.start(file, anchor, at, played.values(), source, played.weapon());
	}

	public static void preview(EffectFile file) {
		preview = file;
		previewIn = 10;
	}

	private static void playPreview(EffectFile file) {
		LocalPlayer player = Minecraft.getInstance().player;
		float hold = file.previewHold();
		if (hold == 0) {
			EffectStage.GAME.start(file, player, null, Map.of(), player, null);
			return;
		}
		RunningEffect effect = new RunningEffect(EffectStage.GAME, file, player, null, Map.of(), player, null, true, 0);
		effect.local = true;
		effect.stopAt = RunningEffect.ticks(hold);
		EffectStage.GAME.start(effect);
	}

	// held by this client alone until the returned one runs
	public static Runnable holdHere(ResourceLocation id, LivingEntity entity) {
		EffectFile file = effects.get(id);
		if (file == null) return () -> {};
		RunningEffect effect = new RunningEffect(EffectStage.GAME, file, entity, null, Map.of(), entity, null, true, 0);
		effect.local = true;
		EffectStage.GAME.start(effect);
		return effect::stop;
	}

	public static void touch(ResourceLocation id, LivingEntity holder, InteractionHand hand, Touch touch, Map<String, Float> row) {
		EffectFile file = effects.get(id);
		if (file == null) return;
		EffectStage.GAME.touch(file, holder, hand, touch, row);
	}

	public static void hold(Entity entity, HeldEffects own, States in) {
		Map<ResourceLocation, HeldEffects.Held> wanted = new HashMap<>();
		in.on().forEach((id, on) -> {
			for (ResourceLocation effect : states.getOrDefault(id, List.of())) wanted.put(effect, new HeldEffects.Held(Map.of(), on.start()));
		});
		// its own ones have values
		wanted.putAll(own.running());
		hold(entity, new HeldEffects(wanted));
	}

	// the state files the server loaded
	public static Set<ResourceLocation> states() {
		return states.keySet();
	}

	// makes what runs on the entity match what the server says
	public static void hold(Entity entity, HeldEffects wanted) {
		for (RunningEffect effect : EffectStage.GAME.running) {
			if (!effect.holds(entity)) continue;
			EffectFile file = effects.get(effect.file.id());
			HeldEffects.Held held = wanted.running().get(effect.file.id());
			// files can change in a reload
			if (held == null || file == null || !file.json().equals(effect.file.json())) effect.stop();
			else effect.life.pass(file, held.values());
		}
		Set<ResourceLocation> kept = held(entity);
		wanted.running().forEach((id, held) -> {
			EffectFile file = effects.get(id);
			if (file == null || kept.contains(id)) return;
			int age = (int) Math.max(0, entity.level().getGameTime() - held.start());
			RunningEffect effect = new RunningEffect(EffectStage.GAME, file, entity, null, held.values(), null, null, true, age);
			effect.joinLate();
			effect.tick();
			EffectStage.GAME.running.add(effect);
		});
	}

	public static Set<ResourceLocation> held(Entity entity) {
		Set<ResourceLocation> held = new HashSet<>();
		for (RunningEffect effect : EffectStage.GAME.running) {
			if (effect.holds(entity)) held.add(effect.file.id());
		}
		return held;
	}

	public static void tick() {
		Minecraft minecraft = Minecraft.getInstance();
		// the particle engine stops in a tick freeze, its queue would only grow
		if (minecraft.isPaused() || minecraft.level == null || !minecraft.level.tickRateManager().runsNormally()) return;
		if (preview != null && --previewIn <= 0) {
			playPreview(preview);
			preview = null;
		}
		DraggedWeapon.tick();
		ScreenEffects.tick();
		if (photon()) PhotonCompat.tick();
		EffectStage.GAME.tick();
	}

	public static void frameDrawn() {
		EffectStage.GAME.frameDrawn();
		if (photon()) PhotonCompat.frame();
		// last, effects it queues wait for the next frame
		BladeContacts.frame();
	}

	public static void clear() {
		EffectStage.GAME.clear();
		preview = null;
		BladeContacts.clear();
		DraggedWeapon.clear();
		ScreenEffects.clear();
		Afterimages.clear();
		PoseHold.clear();
		if (photon()) PhotonCompat.clear();
	}

	public static void reset() {
		clear();
		effects = Map.of();
		states = Map.of();
	}

	static boolean photon() {
		return ModList.get().isLoaded("photon");
	}

	private ClientEffects() {
	}
}
