package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.AnimationSkip;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Target;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ReportedException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

final class TargetPreview {
	private static final int MOST = 8;
	// so several don't stand inside each other
	private static final float BETWEEN = 0.3F;
	@Nullable
	static Pick picked = new Pick(EntityType.ZOMBIE, false);
	private static float away = 1.2F;
	private static int count = 1;

	record Pick(EntityType<?> type, boolean baby) {
		Component name() {
			return baby ? Component.translatable("ucm.animator.target.baby", type.getDescription()) : type.getDescription();
		}
	}

	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private final ThrownPreview thrown;
	private final BooleanSupplier inView;
	private final TestLevel level;
	final NumberRow distance, number;
	private List<LivingEntity> mobs = List.of();
	private List<Vec3> stands = List.of();
	private boolean fitted;
	@Nullable
	private Fight fight;
	@Nullable
	private Tried tried;

	private record Tried(List<Act> acts, Entity you, EntityDimensions size, List<LivingEntity> mobs, List<Vec3> stands, ItemStack main, ItemStack off) {
		// walks by identity, equal steps can have other hitboxes
		private boolean same(Tried other) {
			return acts.size() == other.acts.size() && IntStream.range(0, acts.size()).allMatch(i -> same(acts.get(i), other.acts.get(i)))
				&& you == other.you && size.equals(other.size) && mobs == other.mobs && stands.equals(other.stands)
				&& ItemStack.isSameItemSameComponents(main, other.main) && ItemStack.isSameItemSameComponents(off, other.off);
		}

		private static boolean same(Act act, Act other) {
			return act.path() == other.path() && act.walk().spots().size() == other.walk().spots().size() && act.animation() == other.animation()
				&& act.speed() == other.speed() && act.start() == other.start() && act.end() == other.end();
		}
	}

	TargetPreview(AnimationScreen screen, PreviewPlayer player, ThrownPreview thrown, BooleanSupplier inView) {
		this.screen = screen;
		this.player = player;
		this.thrown = thrown;
		this.inView = inView;
		level = new TestLevel(player.registryAccess());
		distance = new NumberRow(Component.translatable("ucm.animator.target.distance"), TargetPanel.nameWidth(), 0.5F, 16, (value, typed) -> {
			boolean seen = inView.getAsBoolean();
			away = value;
			moved(seen);
		});
		distance.style(s -> s.tooltips(Component.translatable("ucm.animator.target.distance.tooltip")));
		number = new NumberRow(Component.translatable("ucm.animator.target.count"), TargetPanel.nameWidth(), 1, MOST, (value, typed) -> {
			if (Math.round(value) == count) return;
			boolean seen = inView.getAsBoolean();
			count = Math.round(value);
			become();
			moved(seen);
		});
		number.style(s -> s.tooltips(Component.translatable("ucm.animator.target.count.tooltip")));
		become();
	}

	private void moved(boolean seen) {
		screen.refreshValues();
		if (seen && !inView.getAsBoolean()) screen.fit();
	}

	void pick(@Nullable Pick next) {
		picked = next;
		become();
		screen.refreshValues();
		if (next != null && mobs.isEmpty()) screen.say(Component.translatable("ucm.animator.mob.missing", next.type().getDescription()));
	}

	@Nullable
	static LivingEntity create(Pick pick, Level level) {
		if (!(PreviewMob.create(pick.type(), level) instanceof LivingEntity living)) return null;
		if (pick.baby() && living instanceof Mob mob) mob.setBaby(true);
		living.setYRot(180);
		living.yRotO = living.yBodyRot = living.yBodyRotO = living.yHeadRot = living.yHeadRotO = 180;
		return living;
	}

	private void become() {
		List<LivingEntity> made = new ArrayList<>();
		for (int i = 0; picked != null && i < count; i++) {
			LivingEntity mob = create(picked, level);
			if (mob != null) made.add(mob);
		}
		// one that can't be drawn would break the buffers of everything else
		mobs = made.isEmpty() || Portraits.measure(made.getFirst()) == null ? List.of() : made;
		stands = List.of();
		fight = null;
		tried = null;
	}

	void refresh() {
		distance.setDisplay(!mobs.isEmpty());
		distance.show(away, 0.5F, 16, 0.1F, true);
		number.setDisplay(!mobs.isEmpty());
		number.show(count, 1, MOST, 1, true);
		Target.Thrown path = thrown.path();
		if (path != null) thrown.turns = path.turns();
		fight();
	}

	private List<Act> acts() {
		return screen.rowPreview.acts().stream().filter(act -> act.rows() != null).toList();
	}

	private void fight() {
		stands = List.of();
		Entity attacker = screen.preview().entity();
		List<Act> acts = acts();
		if (mobs.isEmpty() || attacker == null || acts.stream().allMatch(act -> act.rows().hitboxes().isEmpty())) {
			fight = null;
			tried = null;
			fitted = false;
			screen.rowPreview.forgetHits();
			return;
		}
		EntityDimensions size = attacker.getDimensions(attacker.getPose());
		float wide = mobs.getFirst().getBbWidth();
		stands = IntStream.range(0, mobs.size())
			.mapToObj(i -> new Vec3((i - (mobs.size() - 1) / 2F) * (wide + BETWEEN), 0, (size.width() + wide) / 2 + away)).toList();
		Tried current = new Tried(acts, attacker, size, mobs, stands, player.getMainHandItem().copy(), player.getOffhandItem().copy());
		if (tried == null || !current.same(tried)) {
			// the attacker on screen is in the real world. players can't be made here, a zombie is as wide
			LivingEntity you = PreviewMob.create(attacker.getType(), level) instanceof LivingEntity living ? living : EntityType.ZOMBIE.create(level);
			Map<LivingEntity, Vec3> places = new LinkedHashMap<>();
			for (int i = 0; i < mobs.size(); i++) places.put(mobs.get(i), stands.get(i));
			screen.rowPreview.forgetHits();
			// a hit that skips changes everything after it
			int hit = -1;
			do fight = new Fight(acts = acts(), player, you, size, screen.mob() == null, places);
			while (RowPreview.skips && (hit = skips(acts, hit)) >= 0);
			tried = new Tried(acts, attacker, size, mobs, stands, current.main, current.off);
		}
		turn();
		if (!screen.rowPreview.isOnHitbox()) fitted = false;
		else if (!fitted) {
			fitted = true;
			if (!inView.getAsBoolean()) screen.fit();
		}
	}

	// one at a time and in order, a skip uses up its hit
	private int skips(List<Act> acts, int after) {
		List<Act> steps = screen.rowPreview.acts();
		Act hits = null;
		int first = -1, index = 0;
		for (Act act : acts) {
			for (AnimationSkip row : act.rows().skips()) {
				if (row.when() != AnimationSkip.When.HIT || screen.rowPreview.hit(steps.indexOf(act), row.index()) != null) continue;
				int hit = fight.hit(act, row, after);
				if (hit < 0 || first >= 0 && hit >= first) continue;
				first = hit;
				hits = act;
				index = row.index();
			}
		}
		if (hits != null) screen.rowPreview.hit(steps.indexOf(hits), index, Fight.skips(hits, first));
		return first;
	}

	private void turn() {
		HitboxRow row = screen.rowPreview.hitbox();
		Act open = screen.rowPreview.open();
		if (row == null || row.hit().thrown() == null || open == null) return;
		Float at = fight.turned(open, screen.rows.picked().spot());
		if (at != null) thrown.turns = open.walk().reached(open.played(at)) * 20;
	}

	@Nullable
	Component touched(Rows.Spot spot) {
		if (fight == null) return null;
		Act open = screen.rowPreview.open();
		HitboxRow row = open == null || open.rows() == null ? null : open.rows().hitbox(spot);
		if (row == null || !screen.rowPreview.canHit(row)) return null;
		Float at = fight.touched(open, spot);
		return at == null ? Component.translatable("ucm.animator.rows.misses") : Component.translatable("ucm.animator.rows.hits", Clip.text(at));
	}

	List<AABB> way() {
		return IntStream.range(0, stands.size()).mapToObj(i -> mobs.get(i).getDimensions(mobs.get(i).getPose()).makeBoundingBox(stands.get(i))).toList();
	}

	@Nullable
	Fight played() {
		return fight;
	}

	List<LivingEntity> mobs() {
		return mobs;
	}

	void draw(MultiBufferSource buffers, @Nullable PreviewEffects effects) {
		if (fight == null) return;
		float tick = screen.rowPreview.tick();
		EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
		dispatcher.setRenderShadow(false);
		try {
			for (int i = 0; i < mobs.size(); i++) {
				LivingEntity mob = mobs.get(i);
				mob.hurtTime = fight.isRed(i, tick) ? 10 : 0;
				Vec3 at = fight.spot(i, tick);
				Runnable draw = () -> dispatcher.render(mob, at.x, at.y, at.z, 0, 1, new PoseStack(), buffers, LightTexture.FULL_BRIGHT);
				if (effects == null) draw.run();
				else effects.around(mob, at, draw);
			}
		} catch (ReportedException e) {
			Constants.LOGGER.warn("The animation editor can't draw a {}", EntityType.getKey(mobs.getFirst().getType()), e);
			mobs = List.of();
			stands = List.of();
			fight = null;
		} finally {
			dispatcher.setRenderShadow(true);
		}
	}
}
