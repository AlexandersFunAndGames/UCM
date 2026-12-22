package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.move.ThrownWeapon;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class ThrownWeaponRenderer extends EntityRenderer<ThrownWeapon> {
	public ThrownWeaponRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public Vec3 getRenderOffset(ThrownWeapon weapon, float partialTick) {
		if (!(weapon.level().getEntity(weapon.ownerId()) instanceof Player owner)) return Vec3.ZERO;
		return fromHand(weapon.getViewVector(1), weapon.getUpVector(1), owner.getMainArm(), weapon.flown(partialTick)).scale(owner.getScale());
	}

	public static Vec3 fromHand(Vec3 look, Vec3 up, HumanoidArm arm, double flown) {
		double gone = Math.min(flown / 4, 1);
		Vec3 side = look.cross(up).scale(arm == HumanoidArm.RIGHT ? 0.35 : -0.35);
		return look.scale(0.4).add(side).subtract(up.scale(0.3)).scale(1 - gone * gone);
	}

	@Override
	public void render(ThrownWeapon weapon, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
		if (weapon.tickCount < 2 && entityRenderDispatcher.camera.getEntity().distanceToSqr(weapon) < 12.25) return;
		pose.pushPose();
		pose.translate(0, weapon.getBbHeight() / 2, 0);
		pose.mulPose(Axis.YP.rotationDegrees(-weapon.getYRot()));
		draw(weapon.item(), weapon.level(), weapon.tilt(), weapon.spin() * (weapon.tickCount + partialTick), pose, buffers, light);
		pose.popPose();
		super.render(weapon, yaw, partialTick, pose, buffers, light);
	}

	public static void draw(ItemStack stack, Level level, float tilt, float turned, PoseStack pose, MultiBufferSource buffers, int light) {
		ItemRenderer items = Minecraft.getInstance().getItemRenderer();
		BakedModel model = items.getModel(stack, level, null, 0);
		Vector3f size = model.getTransforms().getTransform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND).scale;
		pose.mulPose(Axis.ZP.rotationDegrees(tilt));
		pose.mulPose(Axis.YP.rotationDegrees(turned));
		pose.mulPose(Axis.XP.rotationDegrees(90));
		pose.scale(size.x, size.y, size.z);
		items.render(stack, ItemDisplayContext.NONE, false, pose, buffers, light, OverlayTexture.NO_OVERLAY, model);
	}

	@Override
	public ResourceLocation getTextureLocation(ThrownWeapon weapon) {
		return TextureAtlas.LOCATION_BLOCKS;
	}
}
