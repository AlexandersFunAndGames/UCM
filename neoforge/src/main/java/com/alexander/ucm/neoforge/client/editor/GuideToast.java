package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.ClientAttacks;
import com.alexander.ucm.neoforge.EditorClient;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

public final class GuideToast {
	@Nullable
	private static TutorialToast toast;
	private static int watched;
	private static int flash;
	private static final Int2IntOpenHashMap hits = new Int2IntOpenHashMap();
	@Nullable
	private static LivingEntity target;
	private static int wait;
	private static boolean taken;
	private static volatile boolean calm;
	private static int swing;
	private static int left;

	public static void tick() {
		if (toast == null && !Guide.isRunning()) return;
		Minecraft mc = Minecraft.getInstance();
		GuideStep step = Guide.outside();
		boolean editing = EditorClient.listener != null && (mc.screen == EditorClient.listener || left > 0);
		boolean over = left > 0 ? --left == 0 : step == null;
		if (over || editing || !Guide.isRunning()) hide();
		if (mc.screen != null) target = null;
		if (step == null || mc.screen != null || mc.player == null || mc.isPaused()) return;

		int enough = switch (step.needs()) {
			case HIT -> 1;
			case HITS -> 3;
			case DODGED -> 8;
			case CLOSE -> 300;
			case SWINGS -> 3;
			default -> 100;
		};
		if (toast == null || left > 0 || taken != Guide.isTaken()) {
			watched = 0;
			flash = 0;
			hits.clear();
			calm = false;
			swing = 0;
			taken = Guide.isTaken();
			boolean zombie = !step.needs().hasMob() || !Guide.knowsMob() || Guide.mob() == EntityType.ZOMBIE;
			show(new TutorialToast(TutorialToast.Icons.MOUSE, Component.translatable(step.lang(zombie ? "toast" : "toast.other")), Component.translatable(taken ? "ucm.tutorial.toast.peaceful" : step.lang("toast.text")), enough > 1));
		}
		boolean dodged = dodged();
		boolean seen = switch (step.needs()) {
			case HIT, HITS, DODGED -> gotHit(mc.player) || dodged;
			case CLOSE -> !near(mc.player, 5).isEmpty();
			case CALM -> meetsCalm(mc);
			case SWINGS -> swung(mc.player);
			default -> !near(mc.player, 16).isEmpty();
		};
		if (!seen) return;
		watched = switch (step.needs()) {
			case HITS -> hits.values().intStream().max().orElse(0);
			case DODGED -> dodged ? enough : watched + 1;
			default -> watched + 1;
		};
		toast.updateProgress(watched / (float) enough);
		if (watched < enough) return;
		Guide.skip();
		if (EditorClient.listener != null) {
			hide();
			return;
		}
		show(new TutorialToast(TutorialToast.Icons.RECIPE_BOOK, Component.translatable("ucm.tutorial.toast.back"), Component.translatable("ucm.tutorial.toast.back.text"), false));
		left = 300;
	}

	private static boolean swung(Player player) {
		List<Playing> list = ClientAnimations.playing(player.getId(), player.level().getGameTime());
		if (list == null) return false;
		for (Playing playing : list) {
			if (!playing.move() || playing.number() <= swing || ClientAttacks.attacks().attacks().values().stream()
				.noneMatch(attack -> attack.animation() != null && attack.animation().animation().equals(playing.animation().id()))) continue;
			swing = playing.number();
			return true;
		}
		return false;
	}

	private static List<Entity> near(Player player, int distance) {
		return player.level().getEntities(player, player.getBoundingBox().inflate(distance), mob -> Guide.isWatched(mob.getType()) && mob.closerThan(player, distance));
	}

	private static boolean meetsCalm(Minecraft mc) {
		List<Entity> near = mc.gameMode.getPlayerMode().isSurvival() ? near(mc.player, 5) : List.of();
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null) return !near.isEmpty();
		List<Integer> ids = near.stream().map(Entity::getId).toList();
		ResourceKey<Level> world = mc.level.dimension();
		server.execute(() -> calm = ids.stream().anyMatch(id -> server.getLevel(world).getEntity(id) instanceof Mob mob && isCalm(mob)));
		return calm;
	}

	private static boolean isCalm(Mob mob) {
		AiEdit.Originals originals = AiEdit.originals(mob);
		return originals != null && mob.getTarget() == null && originals.removed().stream().anyMatch(saved -> saved.goal() instanceof NearestAttackableTargetGoal<?>);
	}

	private static boolean gotHit(Player player) {
		int before = flash;
		List<LivingEntity> red = near(player, 16).stream().filter(mob -> wasHit(mob, player)).map(LivingEntity.class::cast).toList();
		flash = red.stream().mapToInt(mob -> mob.hurtTime).max().orElse(0);
		if (flash <= before) return false;
		red.stream().filter(mob -> mob.hurtTime == flash).forEach(mob -> hits.addTo(mob.getId(), 1));
		return true;
	}

	public static void attacked(Entity mob) {
		GuideStep step = Guide.outside();
		if (toast == null || step == null || !step.needs().hits() || target != null || !(mob instanceof LivingEntity living) || living.hurtTime > 0 || !Guide.isWatched(mob.getType())) return;
		target = living;
		Minecraft mc = Minecraft.getInstance();
		wait = 4 + mc.getConnection().getPlayerInfo(mc.player.getUUID()).getLatency() / 50;
	}

	private static boolean dodged() {
		if (target == null) return false;
		boolean landed = target.hurtTime > 0 || !target.isAlive();
		if (!landed && --wait > 0) return false;
		if (!landed) hits.addTo(target.getId(), 1);
		target = null;
		return !landed;
	}

	private static boolean wasHit(Entity mob, Player player) {
		return mob instanceof LivingEntity living && living.getLastDamageSource() != null && living.getLastDamageSource().getEntity() == player;
	}

	private static void show(TutorialToast next) {
		hide();
		toast = next;
		Minecraft.getInstance().getToasts().addToast(next);
	}

	private static void hide() {
		if (toast != null) toast.hide();
		toast = null;
		target = null;
		left = 0;
	}

	private GuideToast() {
	}
}
