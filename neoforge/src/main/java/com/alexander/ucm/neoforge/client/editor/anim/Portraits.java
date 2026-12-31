package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.anim.Corners;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.ReportedException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

// the mobs on browser tiles
final class Portraits {
	// a little to the side so long mobs read
	private static final float FACING = 150;
	private static final int MADE_PER_FRAME = 2;

	// null for a mob that can't be made or drawn
	private final Map<Object, Model> drawn = new HashMap<>();
	private int making;

	record Model(LivingEntity entity, TileModels.Fit fit) {
	}

	void frame() {
		making = 0;
	}

	void clear() {
		drawn.clear();
	}

	UIElement of(@Nullable Object key, Supplier<Entity> entity) {
		return new Portrait(key, entity);
	}

	private final class Portrait extends UIElement {
		@Nullable
		private final Object key;
		private final Supplier<Entity> entity;

		private Portrait(@Nullable Object key, Supplier<Entity> entity) {
			this.key = key;
			this.entity = entity;
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			if (!drawn.containsKey(key)) {
				if (making == MADE_PER_FRAME) return;
				making++;
				drawn.put(key, entity.get() instanceof LivingEntity living ? measure(living) : null);
			}
			Model model = drawn.get(key);
			if (model == null) return;
			PoseStack pose = model.fit().centered(context.graphics, getContentX(), getContentY(), getContentWidth(), getContentHeight(), 4, 36);
			context.graphics.flush();
			context.enableScissor(getContentX(), getContentY(), getContentWidth(), getContentHeight());
			Lighting.setupForEntityInInventory();
			boolean fine = draw(model.entity(), pose, context.graphics.bufferSource());
			context.graphics.flush();
			Lighting.setupFor3DItems();
			context.disableScissor();
			if (!fine) drawn.put(key, null);
		}
	}

	// also a try on a throwaway buffer, a broken renderer leaves a half built vertex
	@Nullable
	static Model measure(LivingEntity entity) {
		PoseStack pose = new PoseStack();
		pose.scale(1, 1, -1);
		pose.mulPose(Axis.ZP.rotationDegrees(180));
		List<Vector3f> corners = new ArrayList<>();
		return draw(entity, pose, layer -> new Corners(corners)) && !corners.isEmpty() ? new Model(entity, TileModels.Fit.of(corners)) : null;
	}

	private static boolean draw(LivingEntity entity, PoseStack pose, MultiBufferSource buffers) {
		float body = entity.yBodyRot, head = entity.yHeadRot, yaw = entity.getYRot(), pitch = entity.getXRot();
		entity.yBodyRot = entity.yHeadRot = FACING;
		entity.setYRot(FACING);
		entity.setXRot(0);
		EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
		dispatcher.setRenderShadow(false);
		try {
			dispatcher.render(entity, 0, 0, 0, 0, 1, pose, buffers, LightTexture.FULL_BRIGHT);
			return true;
		} catch (ReportedException e) {
			Constants.LOGGER.warn("The animation editor can't draw a {}", EntityType.getKey(entity.getType()), e);
			return false;
		} finally {
			dispatcher.setRenderShadow(true);
			entity.yBodyRot = body;
			entity.yHeadRot = head;
			entity.setYRot(yaw);
			entity.setXRot(pitch);
		}
	}
}
