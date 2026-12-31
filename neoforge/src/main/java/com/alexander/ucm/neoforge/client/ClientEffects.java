package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.EffectLife;
import com.alexander.ucm.effect.HeldEffects;
import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.effect.PlayedEffect;
import com.alexander.ucm.move.Touch;
import com.alexander.ucm.neoforge.UCMAttachments;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.anim.AnchorPoints;
import com.alexander.ucm.neoforge.client.anim.DraggedWeapon;
import com.alexander.ucm.script.CustomParticle;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.state.States;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class ClientEffects {
	private static final List<Running> running = new ArrayList<>();
	private static final List<Waiting> waiting = new ArrayList<>();
	// what addon layers of one shots left to clean up
	private static final int MOST_ONE_SHOTS = 256;
	private static final List<Runnable> oneShots = new ArrayList<>();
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
			anchor = Minecraft.getInstance().level.getEntity(played.entity());
			if (anchor == null) return;
		}
		Entity source = played.source() == PlayedEffect.NO_ENTITY ? null : Minecraft.getInstance().level.getEntity(played.source());
		Vec3 at = anchor == null || played.weapon() != null ? played.at() : null;
		start(file, anchor, at, played.values(), source, played.weapon());
	}

	// at is the contact point, only null when there's an anchor to use instead
	static void start(EffectFile file, @Nullable Entity anchor, @Nullable Vec3 at, Map<String, Float> values, @Nullable Entity source,
			@Nullable ResourceLocation weapon) {
		Running effect = new Running(file, anchor, at, values, source, weapon, false, 0);
		if (effect.tick()) running.add(effect);
	}

	public static void preview(EffectFile file) {
		preview = file;
		previewIn = 10;
	}

	private static void playPreview(EffectFile file) {
		LocalPlayer player = Minecraft.getInstance().player;
		float hold = file.previewHold();
		if (hold == 0) {
			start(file, player, null, Map.of(), player, null);
			return;
		}
		Running effect = new Running(file, player, null, Map.of(), player, null, true, 0);
		effect.local = true;
		effect.stopAt = Running.ticks(hold);
		if (effect.tick()) running.add(effect);
	}

	// held by this client alone until the returned one runs
	public static Runnable holdHere(ResourceLocation id, LivingEntity entity) {
		EffectFile file = effects.get(id);
		if (file == null) return () -> {};
		Running effect = new Running(file, entity, null, Map.of(), entity, null, true, 0);
		effect.local = true;
		if (effect.tick()) running.add(effect);
		return effect::stop;
	}

	public static void touch(ResourceLocation id, LivingEntity holder, InteractionHand hand, Touch touch, Map<String, Float> row) {
		EffectFile file = effects.get(id);
		if (file == null) return;
		Vec3 dir = touch.dir(), normal = touch.normal();
		Map<String, Float> values = new HashMap<>(Map.of("speed", touch.speed(),
			"dir_x", (float) dir.x, "dir_y", (float) dir.y, "dir_z", (float) dir.z,
			"normal_x", (float) normal.x, "normal_y", (float) normal.y, "normal_z", (float) normal.z));
		values.keySet().retainAll(file.values().defaults().keySet());
		values.putAll(row);
		Running effect = new Running(file, null, touch.at(), values, holder, Materials.of(holder.getItemInHand(hand)), false, 0);
		effect.touched = holder.level().getBlockState(touch.pos());
		effect.touchedAt = touch.pos();
		if (effect.tick()) running.add(effect);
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
		for (Running effect : running) {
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
			Running effect = new Running(file, entity, null, held.values(), null, null, true, age);
			effect.joinLate();
			effect.tick();
			running.add(effect);
		});
	}

	public static Set<ResourceLocation> held(Entity entity) {
		Set<ResourceLocation> held = new HashSet<>();
		for (Running effect : running) {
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
		Trails.tick();
		ScreenEffects.tick();
		EntityLooks.tick();
		WorldEffects.tick();
		TextEffects.tick();
		if (photon()) PhotonCompat.tick();
		running.removeIf(effect -> !effect.tick());
	}

	// ticks come before the frame that knows where the anchors are
	public static void frameDrawn() {
		waiting.removeIf(next -> {
			boolean drawn = next.spot.drawn();
			if (drawn) next.then.accept(next.spot.world());
			else if (next.stays.getAsBoolean()) return false;
			next.spot.stop();
			return true;
		});
		WorldEffects.frameDrawn();
		if (photon()) PhotonCompat.frame();
		// last, effects it queues wait for the next frame
		BladeContacts.frame();
	}

	public static void clear() {
		running.forEach(Running::release);
		running.clear();
		oneShots.forEach(Runnable::run);
		oneShots.clear();
		preview = null;
		waiting.clear();
		BladeContacts.clear();
		DraggedWeapon.clear();
		Trails.clear();
		ScreenEffects.clear();
		EntityLooks.clear();
		WorldEffects.clear();
		TextEffects.clear();
		AnchorPoints.clear();
		PoseHold.clear();
		HitFlash.clear();
		if (photon()) PhotonCompat.clear();
	}

	public static void reset() {
		clear();
		effects = Map.of();
		states = Map.of();
	}

	private static boolean photon() {
		return ModList.get().isLoaded("photon");
	}

	private record Waiting(AnchorPoints.Spot spot, Consumer<Vec3> then, BooleanSupplier stays) {
	}

	private record Ribboned(EffectFile.Trail layer, Trails.Laying laying) {
	}

	private static final class Running {
		private final EffectFile file;
		@Nullable
		private final Entity anchor;
		@Nullable
		private final Vec3 at;
		@Nullable
		private final Entity source;
		@Nullable
		private final ResourceLocation weapon;
		private final EffectLife life;
		private final boolean held;
		private final int fadeOut;
		private final List<LayerSound> loops = new ArrayList<>();
		private final List<Ribboned> trails = new ArrayList<>();
		private final List<FadedLayer<?>> faded = new ArrayList<>();
		// releases the photon fx and addon layers of a held effect
		private final List<Runnable> releases = new ArrayList<>();
		private int age;
		private int stoppedAt = -1;
		// the server knows nothing of it
		private boolean local;
		// only for a held preview
		private int stopAt;
		// only for a blade touch
		@Nullable
		private BlockState touched;
		@Nullable
		private BlockPos touchedAt;

		private Running(EffectFile file, @Nullable Entity anchor, @Nullable Vec3 at, Map<String, Float> values, @Nullable Entity source,
				@Nullable ResourceLocation weapon, boolean held, int age) {
			this.file = file;
			this.anchor = anchor;
			this.at = at;
			this.source = source;
			this.weapon = weapon;
			this.held = held;
			this.age = age;
			life = new EffectLife(file, values, Minecraft.getInstance().level.random);
			int longest = 0;
			for (EffectFile.Layer layer : file.layers()) {
				if (layer instanceof EffectFile.Sound sound) longest = Math.max(longest, ticks(sound.fadeOut()));
				if (layer instanceof EffectFile.Trail trail) longest = Math.max(longest, fadeTicks(trail));
				if (layer instanceof EffectFile.Fading fading) longest = Math.max(longest, Mth.ceil(fading.fadeOut() * 20) + 1);
			}
			fadeOut = longest;
		}

		private static int ticks(float seconds) {
			return Math.round(seconds * 20);
		}

		private static int fadeTicks(EffectFile.Trail trail) {
			return Mth.ceil(trail.out() * 20) + 1;
		}

		private boolean holds(Entity entity) {
			return held && !local && stoppedAt < 0 && anchor == entity;
		}

		// it stays around until its sounds, trails and fading layers are done
		private void stop() {
			if (stoppedAt < 0) stoppedAt = age;
			trails.forEach(trail -> trail.laying.stop());
			// one shot layers end on their own, just not after a respawn
			if (held || anchor instanceof LocalPlayer) faded.forEach(FadedLayer::stop);
			release();
		}

		// stop can come more than once
		private void release() {
			releases.forEach(Runnable::run);
			releases.clear();
		}

		// loops, trails, fading, photon and addon layers that began before this player saw the entity
		private void joinLate() {
			life.age(age);
			for (EffectFile.Layer layer : file.layers()) {
				if (layer instanceof EffectFile.Sound sound && sound.loop() && ticks(sound.time()) < age && wanted(sound)) play(sound);
				if (layer instanceof EffectFile.Trail trail && ticks(trail.time()) < age && wanted(trail)) lay(trail);
				if (layer instanceof EffectFile.PhotonFx photon && ticks(photon.time()) < age && wanted(photon)) playFx(photon);
				if (layer instanceof EffectFile.Custom custom && ticks(custom.time()) < age && wanted(custom)) playCustom(custom);
				if (layer instanceof EffectFile.Fading fading && ticks(fading.time()) < age && wanted(fading)
						&& (fading.length() == 0 || age < ticks(fading.time() + fading.fadeIn() + fading.length() + fading.fadeOut()))) {
					show(fading, age - ticks(fading.time()));
				}
			}
		}

		// false once there is nothing left to do
		private boolean tick() {
			if (anchor != null && anchor.isRemoved()) {
				stop();
				if (!held) return false;
			}
			if (stopAt > 0 && age >= stopAt) stop();
			life.age(age);
			trails.forEach(trail -> trail.laying.alpha(life.get(trail.layer.alpha())));
			faded.forEach(next -> next.read(life));
			if (stoppedAt >= 0) {
				age++;
				return age - stoppedAt < fadeOut;
			}
			if (age % 20 == 0) restartLoops();
			boolean more = held;
			for (EffectFile.Layer layer : file.layers()) {
				int start = ticks(layer.time()), last = start, every = 0;
				if (layer instanceof EffectFile.Particles particles && particles.every() > 0) {
					every = ticks(particles.every());
					if (particles.until() > 0) last = Math.max(start, ticks(particles.until()));
					else if (held) last = Integer.MAX_VALUE;
				}
				if (layer instanceof EffectFile.Fading fading) last = start + ticks(fading.fadeIn() + fading.length() + fading.fadeOut());
				more |= last > age;
				boolean again = every > 0 && age > start && age <= last && (age - start) % every == 0;
				if (age != start && !again || !wanted(layer)) continue;
				switch (layer) {
					case EffectFile.Sound sound -> play(sound);
					case EffectFile.Particles particles -> startPoint(particles.anchor(), particles.hand(), from -> spawn(particles, from), () -> false);
					case EffectFile.Trail trail -> lay(trail);
					case EffectFile.Hitstop hitstop -> HitFeel.hitstop(hitstop, anchor, source, life.get(hitstop.length()));
					case EffectFile.Flash flash -> HitFeel.flash(flash, anchor, source, life.get(flash.strength()));
					case EffectFile.Camera camera -> HitFeel.camera(camera, anchor, position(), source, life.get(camera.shake()),
						life.get(camera.punch()), life.get(camera.fov()));
					case EffectFile.Fading fading -> show(fading, 0);
					case EffectFile.PhotonFx photon -> playFx(photon);
					case EffectFile.Custom custom -> playCustom(custom);
					case EffectFile.Text text -> write(text);
				}
			}
			for (Ribboned trail : trails) more |= !trail.laying.gone();
			age++;
			return more;
		}

		private void write(EffectFile.Text layer) {
			if (layer.seenBy() != null && !HitFeel.who(layer.seenBy(), anchor, source).contains(Minecraft.getInstance().player)) return;
			startPoint(layer.anchor(), layer.hand(), from -> TextEffects.show(layer, from, life), () -> false);
		}

		// screen layers only go on your own view, entity looks on whoever everyone looks at
		private void show(EffectFile.Fading layer, int since) {
			switch (layer) {
				case EffectFile.Screen screen -> {
					if (HitFeel.who(screen.who(), anchor, source).contains(Minecraft.getInstance().player)) {
						faded.add(ScreenEffects.show(file.id(), screen, held, since, life));
					}
				}
				case EffectFile.EntityLook look -> {
					for (Entity entity : HitFeel.who(look.who(), anchor, source)) faded.add(EntityLooks.show(entity, look, held, since, life));
				}
				case EffectFile.World world -> showWorld(world, since);
			}
		}

		private void showWorld(EffectFile.World layer, int since) {
			// a beam follows its ends and waits for them itself
			if (layer.look() == EffectFile.World.Look.BEAM) {
				place(layer, since, layer.anchor() == EffectFile.Anchor.Point.CONTACT && at != null ? at : position());
				return;
			}
			int began = age;
			// held rings, cracks and decals wait until their spot is drawn
			boolean waits = held && layer.look() != EffectFile.World.Look.DEBRIS;
			startPoint(layer.anchor(), layer.hand(), from -> place(layer, since + Math.max(0, age - began - 1), from),
				() -> waits && stoppedAt < 0);
		}

		// a bone or blade is only known once the frame drew it
		private void startPoint(EffectFile.Anchor point, InteractionHand hand, Consumer<Vec3> then, BooleanSupplier stays) {
			if (point == EffectFile.Anchor.Point.CONTACT) then.accept(at == null ? position() : at);
			else if (anchor == null || point == EffectFile.Anchor.Point.ENTITY) then.accept(position());
			else waiting.add(new Waiting(AnchorPoints.follow(anchor, hand, point, EffectFile.Edge.MIDDLE), then, stays));
		}

		private void place(EffectFile.World layer, int since, Vec3 from) {
			// stopped before its spot was drawn, nothing would stop this one anymore
			if (held && stoppedAt >= 0) return;
			Vec3 contact = at == null ? position() : at;
			WorldEffects.Shown next = WorldEffects.show(layer, from, contact, held, since, life, anchor, source);
			if (next != null) faded.add(next);
		}

		private void lay(EffectFile.Trail layer) {
			// length 0 lasts as long as a held effect, a one shot lays nothing then
			// a touch has no anchor, its trail goes on the holder
			Entity on = touched != null ? source : anchor;
			if (on == null || layer.length() == 0 && !held) return;
			double left = layer.length() == 0 ? Double.POSITIVE_INFINITY : (layer.time() + layer.length()) * 20 - age;
			if (left <= 0) return;
			Trails.Laying laying = Trails.lay(on, layer, at, left);
			laying.alpha(life.get(layer.alpha()));
			trails.add(new Ribboned(layer, laying));
		}

		private void playFx(EffectFile.PhotonFx layer) {
			if (!photon() || !UCMClientConfig.PHOTON_EFFECTS.get()) return;
			int left = layer.length() == 0 ? 0 : ticks(layer.time()) + ticks(layer.length()) - age;
			if (layer.length() > 0 && left <= 0) return;
			Vec3 fixed = anchor == null ? at : null;
			if (layer.anchor() == EffectFile.Anchor.Point.CONTACT) fixed = at == null ? position() : at;
			// like trails, a touch has its blade on the holder
			Runnable release = PhotonCompat.start(layer, anchor, touched != null ? source : anchor, fixed, life.get(layer.offset()),
				life.get(layer.scale()), life.get(layer.speed()), life.direction(), left, held);
			// a one shot lets its fx play on
			if (held) releases.add(release);
		}

		private void playCustom(EffectFile.Custom layer) {
			Runnable stop = LayerPlayers.play(layer, life, anchor, position(), source, held, (age - ticks(layer.time())) / 20F);
			// like photon, a one shot's plays on
			if (stop == null) return;
			(held ? releases : oneShots).add(stop);
			if (oneShots.size() > MOST_ONE_SHOTS) oneShots.removeFirst().run();
		}

		private boolean wanted(EffectFile.Layer layer) {
			EffectFile.Filter filter = layer.filter();
			if (filter.empty()) return true;
			ResourceLocation material = anchor == null ? null : Materials.of(anchor.getType());
			if (touched != null) material = Materials.of(touched);
			ResourceLocation used = weapon;
			if (used == null && anchor instanceof LivingEntity living) used = Materials.of(living.getMainHandItem());
			return filter.plays(material, used);
		}

		// a sound reload or a muted slider drops them, and isActive stays true for a muted one
		private void restartLoops() {
			Minecraft minecraft = Minecraft.getInstance();
			SoundManager sounds = minecraft.getSoundManager();
			for (int i = 0; i < loops.size(); i++) {
				LayerSound loop = loops.get(i);
				if (minecraft.options.getSoundSourceVolume(SoundSource.MASTER) <= 0 || minecraft.options.getSoundSourceVolume(loop.getSource()) <= 0) {
					loop.muted = true;
					continue;
				}
				if (!loop.muted && sounds.isActive(loop)) continue;
				loop.end();
				LayerSound again = new LayerSound(loop.layer, SoundEvent.createVariableRangeEvent(loop.getLocation()), loop.getSource(),
					life.get(loop.layer.volume()), pitch(loop.layer, loop.detune), loop.detune);
				loops.set(i, again);
				sounds.play(again);
			}
		}

		private Vec3 position() {
			return anchor == null ? at : anchor.position();
		}

		private void play(EffectFile.Sound layer) {
			ClientLevel level = Minecraft.getInstance().level;
			RandomSource random = level.random;
			SoundEvent sound = SoundEvent.createVariableRangeEvent(pick(layer.sounds(), random));
			float volume = life.get(layer.volume());
			float detune = (random.nextFloat() * 2 - 1) * layer.pitchSpread(), pitch = pitch(layer, detune);
			SoundSource source = layer.source();
			if (source == null) source = anchor == null ? SoundSource.NEUTRAL : anchor.getSoundSource();
			if (layer.fadeIn() > 0 || held && (layer.loop() || layer.fadeOut() > 0)) {
				LayerSound playing = new LayerSound(layer, sound, source, volume, pitch, detune);
				if (playing.isLooping()) loops.add(playing);
				Minecraft.getInstance().getSoundManager().play(playing);
			} else if (layer.follow() && anchor != null) {
				level.playLocalSound(anchor, sound, source, volume, pitch);
			} else {
				Vec3 pos = position();
				level.playLocalSound(pos.x, pos.y, pos.z, sound, source, volume, pitch, false);
			}
		}

		private float pitch(EffectFile.Sound layer, float detune) {
			return Mth.clamp(life.get(layer.pitch()) + detune, 0.5F, 2);
		}

		private static ResourceLocation pick(List<EffectFile.Choice> choices, RandomSource random) {
			int left = random.nextInt(choices.stream().mapToInt(EffectFile.Choice::weight).sum());
			for (EffectFile.Choice choice : choices) {
				left -= choice.weight();
				if (left < 0) return choice.sound();
			}
			throw new IllegalStateException("no sound to pick");
		}

		private void spawn(EffectFile.Particles layer, Vec3 from) {
			// nothing to take the texture from
			if (layer.block() && touched == null) return;
			int count = (int) life.get(layer.count());
			Vec3 offset = life.get(layer.offset()), spread = life.get(layer.spread()), motion = life.get(layer.motion());
			if (layer.custom()) {
				Map<String, Float> values = new LinkedHashMap<>();
				layer.values().forEach((name, value) -> values.put(name, life.get(value)));
				boolean follow = layer.follow() && anchor != null && layer.anchor() == EffectFile.Anchor.Point.ENTITY;
				ClientParticles.spawn(new CustomParticle(layer.particle(), follow ? offset : from.add(offset), count, spread, motion,
					follow ? anchor.getId() : CustomParticle.NO_FOLLOW, false, values));
				return;
			}
			ClientLevel level = Minecraft.getInstance().level;
			RandomSource random = level.random;
			ParticleOptions type = options(layer);
			Vec3 pos = from.add(offset), speed = motion.scale(1.0 / 20);
			for (int i = 0; i < count; i++) {
				level.addParticle(type, pos.x + random.nextGaussian() * spread.x, pos.y + random.nextGaussian() * spread.y,
					pos.z + random.nextGaussian() * spread.z, speed.x, speed.y, speed.z);
			}
		}

		@SuppressWarnings("unchecked")
		private ParticleOptions options(EffectFile.Particles layer) {
			ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.get(layer.particle());
			if (!layer.block()) return (SimpleParticleType) type;
			return new BlockParticleOption((ParticleType<BlockParticleOption>) type, touched).setPos(touchedAt);
		}

		// a sound that loops or fades
		private final class LayerSound extends AbstractTickableSoundInstance {
			private final EffectFile.Sound layer;
			private final float detune;
			private float full;
			private int played;
			private boolean muted;

			private LayerSound(EffectFile.Sound layer, SoundEvent sound, SoundSource source, float full, float pitch, float detune) {
				super(sound, source, SoundInstance.createUnseededRandom());
				this.layer = layer;
				this.detune = detune;
				this.full = full;
				this.pitch = pitch;
				looping = held && layer.loop();
				played = age - ticks(layer.time());
				volume = full * fade();
				moveTo(position());
			}

			private void end() {
				stop();
			}

			private void moveTo(Vec3 pos) {
				x = pos.x;
				y = pos.y;
				z = pos.z;
			}

			private float fade() {
				float fade = layer.fadeIn() > 0 ? Math.min(1, played / 20F / layer.fadeIn()) : 1;
				if (stoppedAt >= 0 && layer.fadeOut() > 0) fade *= Math.max(0, 1 - (age - stoppedAt) / 20F / layer.fadeOut());
				return fade;
			}

			@Override
			public void tick() {
				if (stoppedAt >= 0 && (looping || layer.fadeOut() > 0) && age - stoppedAt >= ticks(layer.fadeOut())) {
					stop();
					return;
				}
				played++;
				if (looping) {
					full = life.get(layer.volume());
					pitch = pitch(layer, detune);
				}
				volume = full * fade();
				if (layer.follow() && anchor != null) moveTo(anchor.position());
			}

			@Override
			public boolean canStartSilent() {
				return true;
			}

			@Override
			public boolean canPlaySound() {
				return !layer.follow() || anchor == null || !anchor.isSilent();
			}
		}
	}

	private ClientEffects() {
	}
}
