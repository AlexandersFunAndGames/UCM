package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.EditorClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.function.Predicate;

public final class GuideToast {
	private static final int WATCH = 100;

	@Nullable
	private static TutorialToast toast;
	private static int watched;
	private static boolean taken;
	private static int left;

	public static void tick() {
		if (toast == null && !Guide.isRunning()) return;
		Minecraft mc = Minecraft.getInstance();
		GuideStep step = Guide.outside();
		boolean editing = EditorClient.listener != null && (mc.screen == EditorClient.listener || left > 0);
		boolean over = left > 0 ? --left == 0 : step == null;
		if (over || editing || !Guide.isRunning()) hide();
		if (step == null || mc.screen != null || mc.player == null || mc.isPaused()) return;

		boolean hit = step.needs() == GuideStep.Need.HIT;
		if (toast == null || left > 0 || taken != Guide.isTaken()) {
			watched = 0;
			taken = Guide.isTaken();
			boolean zombie = !Guide.knowsMob() || Guide.mob() == EntityType.ZOMBIE;
			show(new TutorialToast(TutorialToast.Icons.MOUSE, Component.translatable(step.lang(zombie ? "toast" : "toast.other")), Component.translatable(taken ? "ucm.tutorial.toast.peaceful" : step.lang("toast.text")), !hit));
		}
		if (!isNear(mc.player, mob -> !hit || wasHit(mob, mc.player))) return;
		if (!hit) {
			toast.updateProgress(++watched / (float) WATCH);
			if (watched < WATCH) return;
		}
		Guide.skip();
		if (EditorClient.listener != null) {
			hide();
			return;
		}
		show(new TutorialToast(TutorialToast.Icons.RECIPE_BOOK, Component.translatable("ucm.tutorial.toast.back"), Component.translatable("ucm.tutorial.toast.back.text"), false));
		left = 300;
	}

	private static boolean isNear(Player player, Predicate<Entity> test) {
		return !player.level().getEntities(player, player.getBoundingBox().inflate(16), mob -> Guide.isWatched(mob.getType()) && mob.closerThan(player, 16) && test.test(mob)).isEmpty();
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
		left = 0;
	}

	private GuideToast() {
	}
}
