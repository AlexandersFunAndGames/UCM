package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Target;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

final class TargetPreview {
	private static Who who = Who.ZOMBIE;
	private static float away = 1.2F;

	private enum Who {
		ZOMBIE(EntityType.ZOMBIE), BABY_ZOMBIE(EntityType.ZOMBIE), SPIDER(EntityType.SPIDER), ENDERMAN(EntityType.ENDERMAN), NONE(null);

		@Nullable
		private final EntityType<? extends Mob> type;

		Who(@Nullable EntityType<? extends Mob> type) {
			this.type = type;
		}
	}

	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private final ThrownPreview thrown;
	final Selector<Who> all = new Selector<>();
	final NumberRow distance;
	@Nullable
	private Mob mob;
	@Nullable
	private Target target;
	private int over;

	TargetPreview(AnimationScreen screen, PreviewPlayer player, ThrownPreview thrown, BooleanSupplier inView) {
		this.screen = screen;
		this.player = player;
		this.thrown = thrown;
		all.setCandidates(List.of(Who.values())).setSelected(who, false);
		all.setCandidateUIProvider(w -> new Label().setText("ucm.animator.target." + (w == null ? who : w).name().toLowerCase(Locale.ROOT)));
		all.setOnValueChanged(picked -> {
			who = picked;
			become();
			screen.refreshValues();
		});
		all.style(s -> s.tooltips(Component.translatable("ucm.animator.target.tooltip")));
		distance = new NumberRow(Component.translatable("ucm.animator.target.distance"), TargetPanel.nameWidth(), 0.5F, 16, (value, typed) -> {
			boolean seen = inView.getAsBoolean();
			away = value;
			screen.refreshValues();
			if (seen && !inView.getAsBoolean()) screen.fit();
		});
		distance.style(s -> s.tooltips(Component.translatable("ucm.animator.target.distance.tooltip")));
		become();
	}

	private void become() {
		mob = who.type == null ? null : who.type.create(player.level());
		if (mob == null) return;
		mob.setBaby(who == Who.BABY_ZOMBIE);
		mob.setYBodyRot(180);
		mob.setYHeadRot(180);
		mob.yBodyRotO = mob.yHeadRotO = 180;
	}

	void refresh() {
		distance.setDisplay(mob != null);
		distance.show(away, 0.5F, 16, 0.1F, true);
		target = null;
		Target.Thrown path = thrown.path();
		if (path != null) thrown.turns = path.turns();
		if (mob == null || !screen.onAttack() || screen.attack() == null || screen.bands().isEmpty()) return;
		Move move = screen.attack().move();
		Target.Run run = screen.whole() ? Target.Run.whole(move, screen.flight(), screen.attackSpeed()) : standing(move);
		target = Target.of(run, player.getDimensions(player.getPose()), size(), away, this::swing, player::reach, player::damage, path);
		thrown.turns = target.turns();
		over = run.starts()[run.starts().length - 1];
	}

	private EntityDimensions size() {
		return mob.getDimensions(mob.getPose());
	}

	private Target.Run standing(Move move) {
		List<Band> bands = screen.bands();
		int[] starts = IntStream.rangeClosed(0, bands.size()).map(i -> Math.round(20 * (i == bands.size() ? bands.getLast().to() : bands.get(i).from()))).toArray();
		return new Target.Run(move, bands.getFirst().phase(), starts, move.durations(screen.attackSpeed()), Collections.nCopies(starts[bands.size()] + 1, Vec3.ZERO));
	}

	private List<Blade> swing(Move.Hit hit, int phase, int tick) {
		return Hits.scaled(player, BladeSampler.tick(player, Hits.hand(player, hit.hand()), screen.drafts.shown(screen.phase(phase).animation()), tick));
	}

	@Nullable
	Component missed() {
		if (target == null || screen.bands().stream().noneMatch(Band::hit)) return null;
		if (target.taken().isEmpty()) return Component.translatable("ucm.animator.target.missed");
		return target.taken().getFirst().at() > over ? Component.translatable("ucm.animator.target.late") : null;
	}

	List<AABB> way() {
		return target == null ? List.of() : target.spots().stream().map(size()::makeBoundingBox).toList();
	}

	double far() {
		return way().stream().mapToDouble(box -> box.maxZ).max().orElse(0);
	}

	void draw(MultiBufferSource buffers) {
		if (target == null) return;
		float tick = screen.time() * 20;
		Vec3 at = target.spot(tick);
		mob.hurtTime = target.red(tick) ? 10 : 0;
		EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
		dispatcher.setRenderShadow(false);
		dispatcher.render(mob, at.x, at.y, at.z, 0, 1, new PoseStack(), buffers, LightTexture.FULL_BRIGHT);
		dispatcher.setRenderShadow(true);
	}

	@Nullable
	MutableComponent note() {
		Target.Taken hit = target == null ? null : target.hit(screen.time() * 20);
		if (hit == null) return null;
		String dealt = Clip.text(Math.round(hit.damage() * 10) / 10F);
		return hit.hitstun() > 0 ? Component.translatable("ucm.animator.target.hit.stunned", dealt, hit.hitstun()) : Component.translatable("ucm.animator.target.hit", dealt);
	}

	Vec3 head() {
		return target.spot(screen.time() * 20).add(0, mob.getBbHeight(), 0);
	}
}
