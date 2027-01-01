package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationContact;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Touch;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.anim.AnchorPoints;
import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// every client finds its own touches, from the blades it draws
final class BladeContacts {
	private static final int PER_SECOND = 6;
	private static final Map<Key, Watch> watches = new HashMap<>();
	// when the touch effects of the last second played, by entity
	private static final Int2ObjectMap<ArrayDeque<Double>> played = new Int2ObjectOpenHashMap<>();

	private record Key(int entity, ResourceLocation animation, int number, int row) {
	}

	// after the entities drew
	static void frame() {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null || minecraft.isPaused()) return;
		if (!UCMClientConfig.BLADE_CONTACT.get() || !ClientAnimations.anyContacts()) {
			watches.values().forEach(Watch::stop);
			clear();
			return;
		}
		double now = level.getGameTime() + (double) minecraft.getTimer().getGameTimeDeltaPartialTick(false);
		Set<Key> seen = new HashSet<>();
		for (int id : ClientAnimations.entities()) {
			if (!(level.getEntity(id) instanceof LivingEntity entity) || entity.isSpectator()) continue;
			List<Playing> list = ClientAnimations.playing(id, now);
			if (list == null) continue;
			// a hitstop in a touch effect swaps the entries while this runs
			for (int n = 0; n < list.size(); n++) {
				Playing playing = list.get(n);
				List<AnimationContact> rows = ClientAnimations.contacts(playing.animation().id());
				for (int i = 0; i < rows.size(); i++) {
					Key key = new Key(id, playing.animation().id(), playing.number(), i);
					seen.add(key);
					watches.computeIfAbsent(key, k -> new Watch()).check(entity, playing, rows.get(i), now);
				}
			}
		}
		watches.entrySet().removeIf(entry -> {
			if (seen.contains(entry.getKey())) return false;
			entry.getValue().stop();
			return true;
		});
		played.values().removeIf(times -> times.getLast() <= now - 20);
	}

	static void clear() {
		watches.clear();
		played.clear();
	}

	private static boolean underCap(int entity, double now) {
		ArrayDeque<Double> times = played.computeIfAbsent(entity, id -> new ArrayDeque<>());
		while (!times.isEmpty() && times.getFirst() <= now - 20) times.removeFirst();
		if (times.size() >= PER_SECOND) return false;
		times.add(now);
		return true;
	}

	private static final class Watch {
		@Nullable
		private AnchorPoints.Spot base, tip;
		@Nullable
		private Blade last;
		private double lastAt, playedAt;
		private Vec3 playedPoint = Vec3.ZERO;
		private boolean inside, sampled, clear;

		private void check(LivingEntity entity, Playing playing, AnimationContact row, double now) {
			Minecraft minecraft = Minecraft.getInstance();
			InteractionHand hand = entity instanceof Player player ? Hits.hand(player, row.hand()) : row.hand();
			// the item drawn in first person sits at the camera and says nothing about the world
			boolean firstPerson = entity == minecraft.player && entity == minecraft.getCameraEntity() && minecraft.options.getCameraType().isFirstPerson();
			// asked for early, the frame that opens the window needs them captured
			if (!firstPerson && base == null) {
				base = EffectStage.GAME.anchors.follow(entity, hand, EffectFile.Anchor.Point.BLADE_BASE, EffectFile.Edge.MIDDLE);
				tip = EffectStage.GAME.anchors.follow(entity, hand, EffectFile.Anchor.Point.BLADE_TIP, EffectFile.Edge.MIDDLE);
			}
			float seconds = playing.seconds(now);
			Animation animation = playing.animation();
			// seconds stops at the length, a held pose would stay live for good
			boolean held = animation.loop() == Animation.Loop.HOLD && (playing.shown(now) - playing.start()) / 20 * playing.speed() > animation.length();
			if (playing.over(now) || held || seconds > row.to()) {
				last = null;
				inside = false;
				return;
			}
			if (PoseHold.held(entity)) {
				lastAt = now;
				return;
			}

			Blade blade = null;
			if (firstPerson) blade = sampled(minecraft.player, playing, hand, seconds, now);
			else if (base.drawn() && tip.drawn()) blade = new Blade(base.world(), tip.world());
			if (blade == null) {
				last = null;
				return;
			}
			// no sweep across a teleport or a change of view
			if (last != null && (sampled != firstPerson || last.tip().distanceToSqr(blade.tip()) > 16)) last = null;
			Blade before = last == null ? blade : last;
			double since = last == null ? 0 : (now - lastAt) / 20;
			boolean skip = last != null && clear;
			last = blade;
			lastAt = now;
			sampled = firstPerson;
			// kept up before the window too, the move into it gets swept
			if (seconds < row.from()) {
				inside = false;
				clear = false;
				return;
			}
			CollisionContext context = CollisionContext.of(entity);
			Touch touch = Touch.of(before, blade, since, skip,
				pos -> entity.level().getBlockState(pos).getCollisionShape(entity.level(), pos, context));
			clear = touch == null;
			if (touch == null) {
				inside = false;
				return;
			}

			boolean again = row.every() > 0 && now - playedAt >= row.every() * 20 && touch.at().distanceTo(playedPoint) >= 0.1;
			if (inside && !again) return;
			inside = true;
			playedAt = now;
			playedPoint = touch.at();
			if (underCap(entity.getId(), now)) ClientEffects.touch(row.effect(), entity, hand, touch, row.values());
		}

		// the blade the hit test uses, stretched to the reach when the animation has a blade hitbox
		private static Blade sampled(LocalPlayer player, Playing playing, InteractionHand hand, float seconds, double now) {
			float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
			Blade blade = Hits.scaled(player, BladeSampler.sample(player, hand, playing.animation(), playing.values(now), List.of(seconds))).getFirst();
			for (HitboxRow row : ClientAnimations.hitboxes(playing)) {
				if (!row.blade() || Hits.hand(player, row.hit().hand()) != hand) continue;
				blade = blade.reaching(Hits.reach(player, ClientMoves.moves().weapon(player), row.hit()));
				break;
			}
			return blade.facing(player.getEyePosition(partial), playing.tilt(player.getViewXRot(partial)), player.getViewYRot(partial));
		}

		private void stop() {
			if (base == null) return;
			base.stop();
			tip.stop();
		}
	}

	private BladeContacts() {
	}
}
