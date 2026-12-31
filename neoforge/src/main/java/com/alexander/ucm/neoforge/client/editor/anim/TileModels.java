package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.neoforge.client.anim.Corners;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// the animations playing in the picker tiles, on models of their own so the 3D view isn't touched
final class TileModels {
	// new mobs and built in animations are slow the first time
	private static final int MADE_PER_FRAME = 2;

	private final AnimationScreen screen;
	private final Drafts drafts;
	private final Map<EntityType<?>, PreviewMob> mobs = new HashMap<>();
	private final Set<ResourceLocation> loaded = new HashSet<>();
	private final Map<EntityType<?>, Fit> fits = new HashMap<>();
	@Nullable
	private PreviewPlayer player;
	private int making;

	// bounds on screen of a model drawn at 0 0 with scale 1
	record Fit(float left, float top, float right, float bottom) {
		static Fit of(List<Vector3f> corners) {
			Vector3f min = new Vector3f(Float.MAX_VALUE), max = new Vector3f(-Float.MAX_VALUE);
			for (Vector3f corner : corners) {
				min.min(corner);
				max.max(corner);
			}
			return new Fit(min.x, min.y, max.x, max.y);
		}

		// the biggest scale that leaves the margin, up to most so tiny mobs stay tiny
		PoseStack centered(GuiGraphics graphics, float x, float y, float width, float height, int margin, float most) {
			float scale = Math.min(most, Math.min((width - margin * 2) / (right - left), (height - margin * 2) / (bottom - top)));
			return at(graphics, x + (width - (left + right) * scale) / 2, y + (height - (top + bottom) * scale) / 2, scale);
		}
	}

	static PoseStack at(GuiGraphics graphics, float x, float y, float scale) {
		PoseStack pose = new PoseStack();
		pose.mulPose(graphics.pose().last().pose());
		pose.translate(x, y, 100);
		pose.scale(scale, scale, -scale);
		pose.mulPose(Axis.ZP.rotationDegrees(180));
		return pose;
	}

	TileModels(AnimationScreen screen, Drafts drafts) {
		this.screen = screen;
		this.drafts = drafts;
	}

	// the items are only for the player
	UIElement picture(ResourceLocation id, @Nullable EntityType<?> mob, ItemStack main, ItemStack off, float speed) {
		return new Picture(id, mob, main, off, speed);
	}

	void frame() {
		making = 0;
	}

	void clear() {
		mobs.clear();
		loaded.clear();
		fits.clear();
		player = null;
	}

	@Nullable
	private Preview model(@Nullable EntityType<?> mob) {
		if (mob == null) {
			if (player == null) {
				player = new PreviewPlayer(Minecraft.getInstance().player, drafts);
				player.bare = true;
			}
			return player;
		}
		PreviewMob made = mobs.get(mob);
		if (made == null) {
			if (making == MADE_PER_FRAME) return null;
			making++;
			made = new PreviewMob(mob, screen.player.level(), drafts);
			made.bare = true;
			mobs.put(mob, made);
		}
		return made.problem() == null ? made : null;
	}

	@Nullable
	private Animation loaded(ResourceLocation id) {
		if (!loaded.contains(id)) {
			if (making == MADE_PER_FRAME) return null;
			if (drafts.original(id) != null) making++;
			loaded.add(id);
		}
		Animation shown = drafts.shown(id);
		if (shown == null && drafts.canOpen(id)) return drafts.posed(drafts.clip(id).animation());
		return shown;
	}

	// three quarter view, facing a bit to the side
	private static void turn(PoseStack pose) {
		pose.mulPose(Axis.YP.rotationDegrees(-150));
	}

	private static Fit measure(Preview model) {
		PoseStack pose = new PoseStack();
		pose.scale(1, 1, -1);
		pose.mulPose(Axis.ZP.rotationDegrees(180));
		turn(pose);
		List<Vector3f> corners = new ArrayList<>();
		model.draw(List.of(), AnimationScreen.NOTHING, 0, pose, layer -> new Corners(corners));
		return Fit.of(corners);
	}

	private final class Picture extends UIElement {
		private final ResourceLocation id;
		@Nullable
		private final EntityType<?> mob;
		private final ItemStack main, off;
		private final float speed;

		private Picture(ResourceLocation id, @Nullable EntityType<?> mob, ItemStack main, ItemStack off, float speed) {
			this.id = id;
			this.mob = mob;
			this.main = main;
			this.off = off;
			this.speed = speed;
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			Preview model = model(mob);
			Animation animation = model == null ? null : loaded(id);
			if (animation == null) return;
			if (model instanceof PreviewPlayer holder) {
				holder.main = main;
				holder.off = off;
			}
			float x = getContentX(), y = getContentY(), width = getContentWidth(), height = getContentHeight();
			PoseStack pose;
			if (mob == null) {
				// room above the head and beside it for the weapon
				pose = at(context.graphics, x + width / 2, y + height - 6, 30);
			} else {
				Fit fit = fits.computeIfAbsent(mob, m -> measure(model));
				pose = fit.centered(context.graphics, x, y, width, height, 10, 30);
			}
			turn(pose);
			float seconds = (float) (Util.getMillis() / 1000.0 * speed % Math.max(0.05F, animation.length()));
			context.graphics.flush();
			context.enableScissor(x, y, width, height);
			Lighting.setupForEntityInInventory();
			model.draw(List.of(), animation, seconds, pose, context.graphics.bufferSource());
			context.graphics.flush();
			// or the model covers the buttons drawn on top of it
			RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
			Lighting.setupFor3DItems();
			context.disableScissor();
		}
	}
}
