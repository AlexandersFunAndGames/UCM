package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.neoforge.client.anim.Bone;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class PreviewPlayer extends RemotePlayer {
	static final List<String> BONES = List.of("head", "body", "right_arm", "right_item", "left_arm", "left_item", "right_leg", "left_leg");

	private final LocalPlayer self;
	private final Map<String, Posed> posed = new HashMap<>();
	private final FirstPerson.Hand rightItem = new FirstPerson.Hand(), leftItem = new FirstPerson.Hand();

	private final List<Blade> swing = new ArrayList<>();
	private Animation swung;
	private ItemStack swungItem = ItemStack.EMPTY;

	record Blade(float time, Vector3f handle, Vector3f tip) {
	}

	record Posed(Matrix4f parent, Vector3f restPosition, Vector3f restRotation, Vector3f restScale, Vector3f position, Vector3f rotation, Vector3f scale, Vector3f min, Vector3f max) {
		Matrix4f matrix() {
			return new Matrix4f(parent).translate(position.x / 16, position.y / 16, position.z / 16)
				.rotate(new Quaternionf().rotationZYX(rotation.z, rotation.y, rotation.x)).scale(scale);
		}
	}

	PreviewPlayer(LocalPlayer self) {
		super(self.clientLevel, self.getGameProfile());
		this.self = self;
	}

	Posed posed(String bone) {
		return posed.get(bone);
	}

	boolean isPosed() {
		return !posed.isEmpty();
	}

	void draw(Animation animation, float seconds, boolean firstPerson, PoseStack pose, MultiBufferSource buffers) {
		float ticks = seconds * 20;
		Animation held = new Animation(animation.id(), animation.length(), Animation.Loop.HOLD, animation.override(), animation.bones());
		Playing playing = new Playing(held, level().getGameTime(), 1, 0, 20, null, firstPerson, false);
		EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
		ClientAnimations.preview(held, getId(), playing, () -> {
			dispatcher.setRenderShadow(false);
			if (firstPerson) FirstPerson.drawing = this;
			try {
				dispatcher.render(this, 0, 0, 0, 0, ticks, pose, buffers, LightTexture.FULL_BRIGHT);
			} finally {
				FirstPerson.drawing = null;
				dispatcher.setRenderShadow(true);
			}
			if (firstPerson) return;
			PlayerModel<AbstractClientPlayer> model = ((PlayerRenderer) dispatcher.<AbstractClientPlayer>getRenderer(this)).getModel();
			if (animation != swung || !ItemStack.isSameItemSameComponents(getMainHandItem(), swungItem)) {
				swung = animation;
				swungItem = getMainHandItem().copy();
				swing(animation, model);
			}
			measure(animation, model, ticks);
		});
	}

	private void swing(Animation animation, PlayerModel<AbstractClientPlayer> model) {
		swing.clear();
		BakedModel item = Minecraft.getInstance().getItemRenderer().getModel(swungItem, level(), this, getId());
		if (swungItem.isEmpty() || swungItem.getItem() instanceof BlockItem) return;
		boolean right = getMainArm() == HumanoidArm.RIGHT;
		PoseStack held = new PoseStack();
		held.mulPose(Axis.XP.rotationDegrees(-90));
		held.mulPose(Axis.YP.rotationDegrees(180));
		item.applyTransform(right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND, held, !right);
		Matrix4f inHand = held.last().pose();
		int steps = Mth.clamp(Mth.ceil(animation.length() * 80), 1, 150);
		for (int i = 0; i <= steps; i++) {
			float time = animation.length() * i / steps;
			measure(animation, model, time * 20);
			Matrix4f matrix = posed.get(right ? "right_item" : "left_item").matrix().mul(inHand);
			swing.add(new Blade(time, matrix.transformPosition(new Vector3f(-0.2F, -0.2F, 0)), matrix.transformPosition(new Vector3f(0.5F, 0.5F, 0))));
		}
	}

	List<Blade> swing() {
		return swing;
	}

	private void measure(Animation animation, PlayerModel<AbstractClientPlayer> model, float ticks) {
		model.setupAnim(this, 0, 0, tickCount + ticks, 0, 0);
		Map<String, ModelPart> parts = Map.of("head", model.head, "body", model.body, "right_arm", model.rightArm, "left_arm", model.leftArm, "right_leg", model.rightLeg, "left_leg", model.leftLeg);
		Map<String, Vector3f[]> rest = new HashMap<>();
		parts.forEach((name, part) -> {
			if (animation.override()) {
				var initial = part.getInitialPose();
				rest.put(name, new Vector3f[] {new Vector3f(initial.x, initial.y, initial.z), new Vector3f(initial.xRot, initial.yRot, initial.zRot), new Vector3f()});
			} else {
				rest.put(name, new Vector3f[] {position(part), rotation(part), scale(part).sub(1, 1, 1)});
			}
		});
		Matrix4f root = new Matrix4f().rotateY(Mth.PI).scale(-0.9375F, -0.9375F, 0.9375F).translate(0, -1.501F, 0);
		List<Bone> touched = ModelAnimator.apply(model, this, ticks);
		parts.forEach((name, part) -> {
			Vector3f[] from = rest.get(name);
			ModelPart.Cube cube = part.getRandomCube(RandomSource.create(0));
			posed.put(name, new Posed(root, from[0], from[1], from[2], position(part), rotation(part), scale(part),
				new Vector3f(cube.minX, cube.minY, cube.minZ), new Vector3f(cube.maxX, cube.maxY, cube.maxZ)));
		});
		ModelAnimator.restore(touched);
		ModelAnimator.hands(this, ticks, Map.of("right_item", rightItem, "left_item", leftItem), Playing::animation);
		boolean slim = getSkin().model() == PlayerSkin.Model.SLIM;
		item("right_item", "right_arm", rightItem, -1, slim ? 0.5F : 0);
		item("left_item", "left_arm", leftItem, 1, slim ? -0.5F : 0);
	}

	private void item(String name, String arm, FirstPerson.Hand hand, float x, float slim) {
		Posed holder = posed.get(arm);
		Matrix4f grip = new Matrix4f(holder.parent).translate((holder.position.x + slim) / 16, holder.position.y / 16, holder.position.z / 16)
			.rotate(new Quaternionf().rotationZYX(holder.rotation.z, holder.rotation.y, holder.rotation.x)).scale(holder.scale).translate(x / 16, 0.625F, -0.125F);
		posed.put(name, new Posed(grip, new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f(hand.position), new Vector3f(hand.rotation), new Vector3f(hand.scale),
			new Vector3f(-1, -3, -14), new Vector3f(1, 3, 0)));
	}

	private static Vector3f position(ModelPart part) {
		return new Vector3f(part.x, part.y, part.z);
	}

	private static Vector3f rotation(ModelPart part) {
		return new Vector3f(part.xRot, part.yRot, part.zRot);
	}

	private static Vector3f scale(ModelPart part) {
		return new Vector3f(part.xScale, part.yScale, part.zScale);
	}

	@Override
	public ItemStack getItemBySlot(EquipmentSlot slot) {
		return self == null ? ItemStack.EMPTY : self.getItemBySlot(slot);
	}

	@Override
	public HumanoidArm getMainArm() {
		return self == null ? HumanoidArm.RIGHT : self.getMainArm();
	}

	@Override
	public boolean isModelPartShown(PlayerModelPart part) {
		return part != PlayerModelPart.CAPE && self.isModelPartShown(part);
	}

	@Override
	public boolean isInvisibleTo(Player player) {
		return true;
	}
}
