package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import com.alexander.ucm.neoforge.client.anim.Bone;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.Corners;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.alexander.ucm.neoforge.client.anim.ModelPartBones;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

final class PreviewPlayer extends RemotePlayer implements Preview {
	private static final List<String> BONES = List.of("head", "body", "right_arm", "right_item", "left_arm", "left_item", "right_leg", "left_leg");

	private final LocalPlayer self;
	private final Map<String, Posed> posed = new HashMap<>();
	private final FirstPerson.Hand rightItem = new FirstPerson.Hand(), leftItem = new FirstPerson.Hand();

	private List<Moment> swing = List.of();
	private Animation drawn, swung;
	private ItemStack swungItem = ItemStack.EMPTY, armedWith = ItemStack.EMPTY;

	record Moment(float time, Blade blade) {
	}

	PreviewPlayer(LocalPlayer self) {
		super(self.clientLevel, self.getGameProfile());
		this.self = self;
		yHeadRot = 0;
	}

	@Override
	public List<String> bones() {
		return BONES;
	}

	@Override
	public Posed posed(String bone) {
		return posed.get(bone);
	}

	@Override
	public boolean isPosed() {
		return !posed.isEmpty();
	}

	@Override
	public void draw(Animation animation, float seconds, PoseStack pose, MultiBufferSource buffers) {
		draw(animation, seconds, false, pose, buffers);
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
			drawn = animation;
			measure(animation, model, ticks);
		});
	}

	List<Moment> swing() {
		if (drawn != null && (drawn != swung || !ItemStack.isSameItemSameComponents(getMainHandItem(), swungItem))) {
			swung = drawn;
			swungItem = getMainHandItem().copy();
			float length = drawn.length();
			int steps = Mth.clamp(Mth.ceil(length * 80), 1, 150);
			List<Blade> blades = BladeSampler.sample(this, drawn, 0, length, steps);
			swing = IntStream.rangeClosed(0, steps).mapToObj(i -> new Moment(length * i / steps, blades.get(i))).toList();
		}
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
		List<Bone> touched = ModelAnimator.apply(model, this, ticks);
		Map<String, ModelPart> outer = Map.of("head", model.hat, "body", model.jacket, "right_arm", model.rightSleeve, "left_arm", model.leftSleeve, "right_leg", model.rightPants, "left_leg", model.leftPants);
		parts.forEach((name, part) -> {
			Vector3f[] from = rest.get(name);
			ModelPart.Cube cube = part.getRandomCube(RandomSource.create(0));
			ModelPart seen = outer.get(name).visible ? outer.get(name) : part;
			posed.put(name, new Posed(BladeSampler.ROOT, from[0], from[1], from[2], position(part), rotation(part), scale(part),
				new Vector3f(cube.minX, cube.minY, cube.minZ), new Vector3f(cube.maxX, cube.maxY, cube.maxZ), () -> seen.visible ? ModelPartBones.faces(seen) : List.of()));
		});
		ModelAnimator.restore(touched);
		ModelAnimator.hands(this, ticks, Map.of("right_item", rightItem, "left_item", leftItem), Playing::animation);
		boolean slim = getSkin().model() == PlayerSkin.Model.SLIM;
		item("right_item", "right_arm", rightItem, -1, slim ? 0.5F : 0);
		item("left_item", "left_arm", leftItem, 1, slim ? -0.5F : 0);
	}

	private void item(String name, String arm, FirstPerson.Hand hand, float x, float slim) {
		Posed holder = posed.get(arm);
		Matrix4f grip = new Matrix4f(holder.parent()).translate((holder.position().x + slim) / 16, holder.position().y / 16, holder.position().z / 16)
			.rotate(new Quaternionf().rotationZYX(holder.rotation().z, holder.rotation().y, holder.rotation().x)).scale(holder.scale()).translate(x / 16, 0.625F, -0.125F);
		posed.put(name, new Posed(grip, new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f(hand.position), new Vector3f(hand.rotation), new Vector3f(hand.scale),
			new Vector3f(-1, -3, -14), new Vector3f(1, 3, 0), () -> around(name, x)));
	}

	private List<Vector3f> around(String name, float x) {
		List<Vector3f> drawn = new ArrayList<>();
		ItemStack held = held(name);
		if (held.isEmpty()) return drawn;
		boolean right = name.equals("right_item");
		ItemDisplayContext hand = right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
		ItemRenderer renderer = Minecraft.getInstance().getItemRenderer();
		BakedModel model = renderer.getModel(held, level(), this, getId());
		PoseStack turned = new PoseStack(), back = new PoseStack();
		model.applyTransform(hand, turned, !right);
		back.mulPose(turned.last().pose().invert());
		renderer.render(held, hand, !right, back, layer -> new Corners(drawn), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
		Matrix4f grip = new Matrix4f().scale(16).translate(-x / 16, -0.625F, 0.125F).mul(BladeSampler.inHand(this, held, right));
		drawn.forEach(grip::transformPosition);
		return drawn;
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

	boolean holds(String item) {
		return !held(item).isEmpty();
	}

	private ItemStack held(String item) {
		HumanoidArm side = item.startsWith("right") ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
		return getMainArm() == side ? getMainHandItem() : getOffhandItem();
	}

	@Override
	public ItemStack getItemBySlot(EquipmentSlot slot) {
		if (self == null) return ItemStack.EMPTY;
		return slot == EquipmentSlot.MAINHAND ? HeldItem.player() : self.getItemBySlot(slot);
	}

	PreviewPlayer armed() {
		disarm(armedWith);
		getAttributes().assignAllValues(self.getAttributes());
		disarm(self.getMainHandItem());
		armedWith = getMainHandItem().copy();
		armedWith.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
			if (getAttribute(attribute) != null) getAttribute(attribute).addOrUpdateTransientModifier(modifier);
		});
		return this;
	}

	private void disarm(ItemStack stack) {
		stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
			if (getAttribute(attribute) != null) getAttribute(attribute).removeModifier(modifier);
		});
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
