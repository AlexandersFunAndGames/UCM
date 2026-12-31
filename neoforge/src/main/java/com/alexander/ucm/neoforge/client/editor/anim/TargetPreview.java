package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Dummy;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Target;
import com.alexander.ucm.editor.anim.Walk;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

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
	private final BooleanSupplier inView;
	final Selector<Who> all = new Dropdown<>();
	final NumberRow distance;
	@Nullable
	private Mob mob;
	@Nullable
	private Vec3 stands;
	private final Map<Rows.Spot, Float> touches = new HashMap<>();
	@Nullable
	private Tried tried;

	private record Tried(Walk walk, Animation animation, Entity you, EntityDimensions size, Mob mob, float away, ItemStack main, ItemStack off) {
		// compare walk by identity, equal steps can have other hitboxes
		private boolean same(Tried other) {
			return walk == other.walk && animation == other.animation && you == other.you && size.equals(other.size) && mob == other.mob && away == other.away
				&& ItemStack.isSameItemSameComponents(main, other.main) && ItemStack.isSameItemSameComponents(off, other.off);
		}
	}

	TargetPreview(AnimationScreen screen, PreviewPlayer player, ThrownPreview thrown, BooleanSupplier inView) {
		this.screen = screen;
		this.player = player;
		this.thrown = thrown;
		this.inView = inView;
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
		Target.Thrown path = thrown.path();
		if (path != null) thrown.turns = path.turns();
		tryRows();
	}

	private void tryRows() {
		boolean stood = stands != null;
		stands = null;
		Rows rows = mob != null && screen.rowPreview.isOnHitbox() ? screen.rowPreview.rows() : null;
		Entity you = screen.preview().entity();
		if (rows == null || you == null) {
			tried = null;
			return;
		}
		EntityDimensions size = you.getDimensions(you.getPose());
		stands = new Vec3(0, 0, (size.width() + size().width()) / 2 + away);
		Animation animation = screen.pose(false).animation();
		Tried current = new Tried(screen.rowPreview.walk(rows), animation, you, size, mob, away, player.getMainHandItem().copy(), player.getOffhandItem().copy());
		if (tried == null || !current.same(tried)) touch(rows, animation, new Dummy(screen.rowPreview.walk(rows), size, size(), stands.z));
		tried = current;
		HitboxRow row = screen.rowPreview.hitbox();
		if (row != null && row.hit().thrown() != null && row.hit().thrown().pierce() == 1) {
			float at = touches.get(screen.rows.picked().spot()) * 20;
			if (at < thrown.turns) thrown.turns = at;
		}
		if (!stood && !inView.getAsBoolean()) screen.fit();
	}

	private void touch(Rows rows, Animation animation, Dummy dummy) {
		touches.clear();
		rows.hitboxes().forEach((spot, row) -> {
			if (!screen.rowPreview.canHit(row)) return;
			if (row.hit().thrown() != null && player.getMainHandItem().isEmpty()) {
				touches.put(spot, Float.NaN);
				return;
			}
			touches.put(spot, dummy.touched(row, row.blade() ? player.reach(row.hit()) : 0,
				tick -> Hits.scaled(player, BladeSampler.tick(player, Hits.hand(player, row.hit().hand()), animation, rows.defaults(), tick))));
		});
	}

	@Nullable
	Component touched(Rows.Spot spot) {
		Float at = stands == null ? null : touches.get(spot);
		if (at == null) return null;
		return at.isNaN() ? Component.translatable("ucm.animator.rows.misses") : Component.translatable("ucm.animator.rows.hits", Clip.text(at));
	}

	private EntityDimensions size() {
		return mob.getDimensions(mob.getPose());
	}

	List<AABB> way() {
		return stands == null ? List.of() : List.of(size().makeBoundingBox(stands));
	}

	void draw(MultiBufferSource buffers) {
		if (stands == null) return;
		mob.hurtTime = isRed(screen.time() * 20) ? 10 : 0;
		EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
		dispatcher.setRenderShadow(false);
		dispatcher.render(mob, stands.x, stands.y, stands.z, 0, 1, new PoseStack(), buffers, LightTexture.FULL_BRIGHT);
		dispatcher.setRenderShadow(true);
	}

	private boolean isRed(float tick) {
		for (float at : touches.values()) {
			if (tick >= at * 20 && tick < at * 20 + 10) return true;
		}
		return false;
	}
}
