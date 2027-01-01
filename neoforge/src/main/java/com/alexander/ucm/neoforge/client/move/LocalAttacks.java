package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationSkip;
import com.alexander.ucm.anim.AnimationStop;
import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.anim.Pass;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.AttackBlockers;
import com.alexander.ucm.attack.Chain;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.mixin.KeyMappingAccessor;
import com.alexander.ucm.mixin.MultiPlayerGameModeAccessor;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.AnimationPlayPayload;
import com.alexander.ucm.neoforge.AnimationStopRowPayload;
import com.alexander.ucm.neoforge.AttackHoldPayload;
import com.alexander.ucm.neoforge.AttackStartPayload;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.PackKeys;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.compat.emotecraft.EmotecraftCompat;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.node.Effects;
import com.alexander.ucm.state.StateFile;
import com.alexander.ucm.state.States;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class LocalAttacks {
	private static final Map<ResourceLocation, Long> READY = new HashMap<>();
	private static final Chain CHAIN = new Since(Double.POSITIVE_INFINITY);
	private static final boolean EMOTECRAFT = ModList.get().isLoaded("emotecraft");
	@Nullable
	private static Run last;
	private static boolean running;
	private static boolean ended;
	private static long endedAt;
	// never restarts, the server wants each one higher than the last
	private static int sequence;
	// script starts received so far, the server numbers them -1, -2 and down
	private static int played;
	@Nullable
	private static Early early;
	private static int held;
	private static boolean holdUsed;
	private static boolean spent;
	// the attack the held button charges for
	@Nullable
	private static Attack charging;
	private static int slot;
	@Nullable
	private static Item item;
	private static boolean using;
	private static boolean useTaken;
	// continueAttack fires the attack event too, only startAttack counts
	private static boolean starting;
	private static boolean clicked;

	private static final class Run {
		private final Attack attack;
		private final int sequence;
		@Nullable
		private Playing playing;
		private double landed = Double.POSITIVE_INFINITY;
		private double jumped;

		private Run(Attack attack, int sequence) {
			this.attack = attack;
			this.sequence = sequence;
		}
	}

	private record Early(Move.Trigger input, int held, double opens) {
	}

	private record Since(double time) implements Chain {
		@Override
		@Nullable
		public Current current() {
			if (running) return new Current(last.attack.id(), true);
			return last != null && windows().stream().anyMatch(w -> LocalAttacks.open(w, time)) ? new Current(last.attack.id(), false) : null;
		}

		@Override
		public boolean open(String window) {
			return last != null && windows().stream().anyMatch(w -> w.name().equals(window) && LocalAttacks.open(w, time));
		}

		@Override
		public boolean coolingDown(ResourceLocation attack) {
			return READY.getOrDefault(attack, 0L) > now();
		}
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) return;
		clicked = false;
		// screens let go of every key, that's not a release
		boolean covered = mc.screen != null || mc.getOverlay() != null;
		if (covered) {
			// no release comes after this, others would keep seeing the charge
			if (held > 0) PacketDistributor.sendToServer(new AttackHoldPayload(false));
			held = 0;
		}
		if (mc.isPaused()) return;
		// vanilla sends the slot change later in the tick, a click right after it would use the old item
		((MultiPlayerGameModeAccessor) mc.gameMode).ucm$ensureHasSentCarriedItem();
		// an overlay leaves the button down
		boolean down = !covered && mc.options.keyAttack.isDown();
		int released = down ? 0 : held;
		held = down ? held + 1 : 0;
		// before any start, the server measures the hold itself
		if (held == 1 || released > 0) PacketDistributor.sendToServer(new AttackHoldPayload(down));
		// check first, a thrown row can empty the hand
		if (running) check(player);
		boolean free = free(player);
		Item inHand = player.getMainHandItem().getItem();
		boolean wasSpent = held != 1 && spent;
		if (held == 1) {
			holdUsed = false;
			// creative never reports isDestroying
			spent = !LocalMoves.swings(mc, () -> enemyNear(player, Move.Trigger.CLICK, 0) || enemyNear(player, Move.Trigger.HOLD, held));
			slot = player.getInventory().selected;
			item = inHand;
		}
		spent |= !free || AttackBlockers.ownsButton(player) || mc.gameMode.isDestroying() || slot != player.getInventory().selected || item != inHand;
		// the server can't tell, same as above
		if (held > 0 && spent && !wasSpent) PacketDistributor.sendToServer(new AttackHoldPayload(false));
		Attack charge = held > 0 && !holdUsed && !spent && player.isAlive() && !Hits.stunned(player)
			? ClientAttacks.attacks().charging(player, held, CHAIN) : null;
		if (charge != charging) charge(player, charge);
		boolean usePressed = mc.options.keyUse.isDown() && !using;
		using = mc.options.keyUse.isDown();
		if (!using) useTaken = false;
		if (!player.isAlive() || Hits.stunned(player) || !free) {
			dropKept();
			return;
		}
		if (early != null && seconds() >= early.opens) {
			Early kept = early;
			early = null;
			if (!player.isUsingItem() && press(player, kept.input, kept.held) && kept.input.equals(Move.Trigger.USE)) useTaken = using;
		}
		if (last != null && last.landed != Double.POSITIVE_INFINITY) {
			Chain since = new Since(Math.max(last.landed, last.jumped));
			last.landed = Double.POSITIVE_INFINITY;
			if (!player.isUsingItem()) press(player, Move.Trigger.HIT, 0, since);
		}
		if (CHAIN.current() != null && !player.isUsingItem() && (player.onGround() || player.isInLiquid())
			&& ClientAttacks.attacks().fits(player, Move.Trigger.LAND)) press(player, Move.Trigger.LAND, 0);
		for (int i = 0; i < LocalMoves.KEYS.length; i++) {
			Move.Trigger input = Move.Trigger.BUILT_IN.get(Move.Trigger.BUILT_IN.indexOf(Move.Trigger.KEY_1) + i);
			if (!ClientAttacks.attacks().fits(player, input) && stops(input) == null) continue;
			while (LocalMoves.KEYS[i].consumeClick()) {
				if (!player.isUsingItem()) pressed(player, input);
			}
		}
		for (Move.Trigger input : PackKeys.clicked()) {
			if (!player.isUsingItem()) pressed(player, input);
		}
		// handles() searches for enemies, only call it with a click waiting
		if (!player.isUsingItem() && ((KeyMappingAccessor) mc.options.keyAttack).ucm$getClickCount() > 0) {
			if (handles(mc)) {
				while (mc.options.keyAttack.consumeClick()) {
					clicked = true;
					pressed(player, Move.Trigger.CLICK);
				}
			} else if (!AttackBlockers.ownsButton(player) && stopped(player, Move.Trigger.CLICK)) {
				clicked = true;
			}
		}
		if (held > 0 && !holdUsed && !spent && swings(mc, Move.Trigger.HOLD, held)) holdUsed = press(player, Move.Trigger.HOLD, held);
		if (released > 0 && !spent) press(player, Move.Trigger.RELEASE, released);
		// if no attack starts vanilla gets the use, so a shield still comes up
		if (usePressed && pressed(player, Move.Trigger.USE)) useTaken = true;
	}

	private static boolean free(LocalPlayer player) {
		return !player.isSpectator() && !EmptyHands.has(player) && !States.prevents(player, StateFile.Prevents.ATTACK) && AttackBlockers.allows(player);
	}

	public static boolean handles(Minecraft mc) {
		return !AttackBlockers.ownsButton(mc.player) && free(mc.player) && swings(mc, Move.Trigger.CLICK, 0) && !ClientAttacks.attacks().leavesVanilla(mc.player, Move.Trigger.CLICK, 0, CHAIN);
	}

	public static void starting(boolean value) {
		starting = value;
	}

	// some mods call startAttack without a click, controller mods do
	public static void attackTriggered() {
		Minecraft mc = Minecraft.getInstance();
		if (!starting || clicked || mc.player.isUsingItem() || Hits.stunned(mc.player)) return;
		((MultiPlayerGameModeAccessor) mc.gameMode).ucm$ensureHasSentCarriedItem();
		pressed(mc.player, Move.Trigger.CLICK);
	}

	public static boolean blocksUse() {
		return useTaken;
	}

	public static boolean playing() {
		return running;
	}

	public static void interrupt() {
		if (running) replace(Minecraft.getInstance().player);
	}

	private static boolean swings(Minecraft mc, Move.Trigger input, int held) {
		return ClientAttacks.attacks().fits(mc.player, input) && LocalMoves.swings(mc, () -> enemyNear(mc.player, input, held));
	}

	private static boolean enemyNear(LocalPlayer player, Move.Trigger input, int held) {
		Attack next = ClientAttacks.attacks().pick(player, input, held, CHAIN);
		if (next == null) next = running ? last.attack : ClientAttacks.attacks().fitting(player, input).stream().findFirst().orElse(null);
		if (next == null || next.animation() == null) return false;
		Weapon weapon = ClientMoves.moves().weapon(player);
		for (HitboxRow row : ClientAnimations.guessedHitboxes(next.animation().animation())) {
			if (!Hits.targets(player, LocalMoves.near(player, weapon, row.hit()), e -> Hits.targetable(player, e) && row.canHit(player, e)).isEmpty()) return true;
		}
		return false;
	}

	private static boolean press(LocalPlayer player, Move.Trigger input, int held) {
		return press(player, input, held, CHAIN);
	}

	private static boolean press(LocalPlayer player, Move.Trigger input, int held, Chain chain) {
		if (start(player, input, held, chain)) return true;
		if (!input.equals(Move.Trigger.HOLD) && !input.equals(Move.Trigger.LAND)) keep(player, input, held);
		return false;
	}

	private static boolean pressed(LocalPlayer player, Move.Trigger input) {
		if (start(player, input, 0, CHAIN)) return true;
		if (stopped(player, input)) return start(player, input, 0, CHAIN);
		keep(player, input, 0);
		return false;
	}

	private static boolean stopped(LocalPlayer player, Move.Trigger input) {
		AnimationStop row = stops(input);
		if (row == null) return false;
		ResourceLocation animation = last.playing.animation().id();
		LocalRows.report(player, animation);
		stop(player);
		PacketDistributor.sendToServer(new AnimationStopRowPayload(animation, last.sequence, row.index()));
		return true;
	}

	@Nullable
	private static AnimationStop stops(Move.Trigger input) {
		if (!running) return null;
		Animation animation = last.playing.animation();
		double at = seconds();
		if (animation.loop() == Animation.Loop.LOOP) at %= animation.length();
		for (AnimationStop row : ClientAnimations.stops(animation.id())) {
			if (row.input().equals(input) && row.holds(at)) return row;
		}
		return null;
	}

	private static boolean start(LocalPlayer player, Move.Trigger input, int held, Chain chain) {
		Attack attack = ClientAttacks.attacks().pick(player, input, held, chain);
		if (attack == null || !PlatformHelper.getInstance().canStart(player, attack)) return false;
		replace(player);
		run(player, attack, ++sequence);
		PacketDistributor.sendToServer(new AttackStartPayload(attack.id(), sequence, held, played));
		return true;
	}

	private static void keep(LocalPlayer player, Move.Trigger input, int held) {
		if (!running || ClientAttacks.attacks().fitting(player, input).stream().noneMatch(attack -> keeps(player, attack, held))) return;
		double at = seconds();
		windows().stream().filter(AnimationWindow::early).mapToDouble(window -> opens(window, at)).filter(opens -> opens > at).min()
			.ifPresent(opens -> early = new Early(input, held, opens));
	}

	private static boolean keeps(LocalPlayer player, Attack attack, int held) {
		if (attack.input().equals(Move.Trigger.RELEASE)) return attack.canStart(player, held);
		return !attack.input().equals(Move.Trigger.HIT) || attack.after().stream().anyMatch(after -> after.attack().equals(last.attack.id()));
	}

	private static double opens(AnimationWindow window, double at) {
		Animation animation = last.playing.animation();
		if (animation.loop() != Animation.Loop.LOOP) return window.from();
		double round = Math.floor(at / animation.length()) * animation.length() + window.from();
		return round > at ? round : round + animation.length();
	}

	private static long now() {
		return Minecraft.getInstance().player.level().getGameTime();
	}

	// freezes don't count, the server knows nothing about them
	private static double seconds() {
		return Animator.seconds(last.playing, now());
	}

	private static List<AnimationWindow> windows() {
		return last.playing == null ? List.of() : ClientAnimations.windows(last.playing.animation().id());
	}

	private static boolean open(AnimationWindow window, double since) {
		if (!running && !ended) return false;
		Animation animation = last.playing.animation();
		if (!running && window.to() >= animation.length() && last.playing.endsPast(window.from()) && now() - endedAt <= window.linger()) return true;
		double at = seconds();
		for (Pass pass : last.playing.passes(Math.min(since, at), at)) {
			if (pass.to() >= window.from() && pass.from() <= window.to()) return true;
		}
		return false;
	}

	private static void charge(LocalPlayer player, @Nullable Attack attack) {
		stopCharging(player);
		charging = attack;
		if (attack == null) return;
		ResourceLocation id = attack.charging().animation();
		Animation animation = ClientAnimations.animation(id);
		if (animation == null) return;
		Map<String, Float> values = new HashMap<>(ClientAnimations.values(id));
		values.replace("held", (float) held);
		ClientAnimations.play(player.level(), AnimationPlayPayload.of(player, Playing.charging(animation, now(), attack.charging().firstPerson()).with(null, values)));
	}

	private static void stopCharging(LocalPlayer player) {
		if (charging == null) return;
		ClientAnimations.stop(now(), player.getId(), charging.charging().animation(), PlayerAttacks.FADE);
		charging = null;
	}

	private static void run(LocalPlayer player, Attack attack, int number) {
		stopCharging(player);
		last = new Run(attack, number);
		if (EMOTECRAFT) EmotecraftCompat.stop();
		player.resetAttackStrengthTicker();
		Attack.Play play = attack.animation();
		Animation animation = play == null ? null : ClientAnimations.animation(play.animation());
		if (animation != null) {
			double speed = play.swingTime() ? play.speed() * Effects.swingSpeed(player, play.hand(), animation) : play.speed();
			Playing playing = new Playing(play.loop() == null ? animation : animation.with(play.loop()), now(), (float) speed, play.fadeIn(), play.fadeOut(),
				play.firstPerson().animation(), play.firstPerson().model(), true, play.lean(), number)
				.lasting(play.duration()).with(null, ClientAnimations.values(animation.id()));
			ClientAnimations.play(player.level(), AnimationPlayPayload.of(player, playing));
			last.playing = playing(player);
			boolean seen = play.firstPerson().model() ? UCMClientConfig.FIRST_PERSON_MODEL.get() && FirstPerson.allowed(player) : play.firstPerson().animation() != null;
			if (!seen) LocalMoves.swingArm(player, play.hand());
		}
		running = last.playing != null;
		if (!running) coolDown();
	}

	@Nullable
	private static Playing playing(LocalPlayer player) {
		List<Playing> list = ClientAnimations.playing(player.getId(), now());
		if (list == null) return null;
		ResourceLocation animation = last.attack.animation().animation();
		for (Playing playing : list) {
			if (playing.move() && playing.number() == last.sequence && playing.animation().id().equals(animation)) return playing;
		}
		return null;
	}

	private static void check(LocalPlayer player) {
		Playing playing = playing(player);
		if (playing != null) last.playing = playing;
		Animation animation = last.playing.animation();
		if (!player.isAlive() || last.playing.stoppedAt() != Double.POSITIVE_INFINITY || !last.attack.fits(player)) {
			forget(player);
		} else if (now() >= last.playing.ends() || animation.loop() != Animation.Loop.LOOP && seconds() >= animation.length()) {
			// report before anything else starts, the server drops this attack then
			LocalRows.report(player, animation.id());
			if (animation.loop() == Animation.Loop.HOLD && now() < last.playing.ends())
				ClientAnimations.stop(now(), player.getId(), animation.id(), last.playing.fadeOut());
			close();
			ended = true;
			endedAt = now();
		} else if (playing == null) {
			forget(player);
		} else {
			LocalRows.release(player, playing);
		}
	}

	// the button it was started with, or the attack button
	static boolean holdsButton(Playing playing) {
		Minecraft mc = Minecraft.getInstance();
		// screens let go of every key
		if (mc.screen != null || mc.getOverlay() != null) return true;
		Options options = mc.options;
		Move.Trigger input = running && playing.move() && playing.number() == last.sequence ? last.attack.input() : null;
		if (input == null) return options.keyAttack.isDown();
		if (input.equals(Move.Trigger.USE)) return options.keyUse.isDown();
		int key = Move.Trigger.BUILT_IN.indexOf(input) - Move.Trigger.BUILT_IN.indexOf(Move.Trigger.KEY_1);
		if (key >= 0 && key < LocalMoves.KEYS.length) return LocalMoves.KEYS[key].isDown();
		return Move.Trigger.BUILT_IN.contains(input) ? options.keyAttack.isDown() : PackKeys.isDown(input);
	}

	static void jumped(Playing playing) {
		if (!running || !playing.move() || playing.number() != last.sequence || !playing.animation().id().equals(last.playing.animation().id())) return;
		last.playing = playing;
		last.jumped = seconds();
	}

	// forget it, or the server's cancel would restart the cooldown
	private static void forget(LocalPlayer player) {
		stop(player);
		last = null;
	}

	private static void replace(LocalPlayer player) {
		if (running) {
			LocalRows.report(player, last.playing.animation().id());
			stop(player);
		}
		ended = false;
	}

	private static void stop(LocalPlayer player) {
		stopAnimation(player);
		close();
	}

	private static void stopAnimation(LocalPlayer player) {
		if (last.playing.stoppedAt() == Double.POSITIVE_INFINITY) ClientAnimations.stop(now(), player.getId(), last.playing.animation().id(), PlayerAttacks.FADE);
	}

	private static void close() {
		running = false;
		early = null;
		coolDown();
	}

	private static void coolDown() {
		if (last.attack.cooldown() > 0) READY.put(last.attack.id(), now() + last.attack.cooldown());
	}

	public static void play(ResourceLocation id, int number) {
		LocalPlayer player = Minecraft.getInstance().player;
		played = -number;
		replace(player);
		Attack attack = ClientAttacks.attacks().attack(id);
		if (attack != null) run(player, attack, number);
	}

	public static void cancel(int number, int left) {
		if (last == null || last.sequence != number) return;
		EmptyHands.stopWaiting();
		if (running) stopAnimation(Minecraft.getInstance().player);
		READY.put(last.attack.id(), now() + left);
		running = false;
		early = null;
		last = null;
	}

	public static void landed(int number, double seconds) {
		if (last != null && last.sequence == number) last.landed = Math.min(last.landed, seconds);
	}

	public static boolean model() {
		return running && last.playing.model() || charging != null && charging.charging().firstPerson().model();
	}

	public static boolean landing() {
		return running && AnimationSkip.landing(ClientAnimations.skips(last.playing.animation().id()), last.playing, now() - PlayerAttacks.SLACK, now() + PlayerAttacks.SLACK);
	}

	static void stunned() {
		if (running) stop(Minecraft.getInstance().player);
		dropKept();
	}

	private static void dropKept() {
		early = null;
		if (last != null) last.landed = Double.POSITIVE_INFINITY;
	}

	public static void reset() {
		READY.clear();
		last = null;
		played = 0;
		running = false;
		ended = false;
		early = null;
		held = 0;
		holdUsed = false;
		spent = false;
		charging = null;
		using = false;
		useTaken = false;
	}

	private LocalAttacks() {
	}
}
