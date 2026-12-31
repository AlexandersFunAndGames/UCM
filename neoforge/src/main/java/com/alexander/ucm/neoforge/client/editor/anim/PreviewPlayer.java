package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import com.alexander.ucm.neoforge.client.anim.Bone;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.Corners;
import com.alexander.ucm.neoforge.client.anim.DrawnBone;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.alexander.ucm.neoforge.client.anim.ModelPartBones;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.google.common.primitives.Floats;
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
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class PreviewPlayer extends RemotePlayer implements Preview {
	private static final List<String> BONES = List.of("head", "body", "right_arm", "right_item", "left_arm", "left_item", "right_leg", "left_leg");
	private static final Map<String, String> PARENTS = Map.of("right_item", "right_arm", "left_item", "left_arm");

	private static final List<EquipmentSlot> HANDS = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND);

	private final LocalPlayer self;
	private final Map<String, Posed> posed = new HashMap<>();
	private final FirstPerson.Hand rightItem = new FirstPerson.Hand(), leftItem = new FirstPerson.Hand();

	private final Drafts drafts;
	private final Map<InteractionHand, Swing> swings = new EnumMap<>(InteractionHand.class);
	private final Map<EquipmentSlot, ItemStack> armedWith = new EnumMap<>(EquipmentSlot.class);
	private Animation drawn;
	boolean threw;
	@Nullable
	HitboxRow cut;
	// for the picker tiles, which only draw and hold their own items
	boolean bare;
	@Nullable
	ItemStack main, off;

	record Moment(float time, Blade blade) {
	}

	private record Swing(Animation animation, Map<String, Float> values, Map<String, Float> tests, ItemStack item, @Nullable HitboxRow cut, List<Moment> path, List<Moment> keys) {
	}

	PreviewPlayer(LocalPlayer self, Drafts drafts) {
		super(self.clientLevel, self.getGameProfile());
		this.self = self;
		this.drafts = drafts;
		// starts random, and lerping with our huge partial tick blows it up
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
	public Map<String, String> parents() {
		return PARENTS;
	}

	@Override
	public boolean isPosed() {
		return !posed.isEmpty();
	}

	void stand() {
		draw(List.of(), AnimationScreen.NOTHING, 0, new PoseStack(), layer -> new Corners(new ArrayList<>()));
	}

	@Override
	public Entity entity() {
		return this;
	}

	@Override
	public void draw(List<Animation> along, Animation animation, float seconds, PoseStack pose, MultiBufferSource buffers) {
		draw(along, animation, seconds, false, pose, buffers);
	}

	void draw(List<Animation> along, Animation animation, float seconds, boolean firstPerson, PoseStack pose, MultiBufferSource buffers) {
		// time goes in as the partial tick, this player never ticks
		draw(along, List.of(playing(animation.hold(), firstPerson)), animation, seconds * 20, firstPerson, pose, buffers);
	}

	// animation is the one the gizmos and trails are on, the last of own
	void draw(List<Animation> along, List<Playing> own, Animation animation, float ticks, boolean firstPerson, PoseStack pose, MultiBufferSource buffers) {
		List<Playing> playing = new ArrayList<>(along.stream().map(other -> playing(other, firstPerson)).toList());
		playing.addAll(own);
		List<Playing> under = playing.subList(0, playing.size() - 1);
		EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
		ClientAnimations.preview(getId(), playing, drafts.tests, () -> {
			dispatcher.setRenderShadow(false);
			if (firstPerson) FirstPerson.drawing = this;
			try {
				dispatcher.render(this, 0, 0, 0, 0, ticks, pose, buffers, LightTexture.FULL_BRIGHT);
			} finally {
				FirstPerson.drawing = null;
				dispatcher.setRenderShadow(true);
			}
			if (firstPerson || bare) return;
			PlayerModel<AbstractClientPlayer> model = ((PlayerRenderer) dispatcher.<AbstractClientPlayer>getRenderer(this)).getModel();
			drawn = animation;
			measure(animation, under, model, ticks, pose.last().pose().mul(BladeSampler.ROOT, new Matrix4f()));
		});
	}

	private Playing playing(Animation animation, boolean firstPerson) {
		return new Playing(animation, level().getGameTime(), 1, 0, 20, null, firstPerson, false, true, 0).with(null, drafts.values(animation.id()));
	}

	List<Moment> trail(InteractionHand hand) {
		return drawn == null ? List.of() : sampled(hand).path;
	}

	List<Moment> keys(InteractionHand hand) {
		return drawn == null ? List.of() : sampled(hand).keys;
	}

	private Swing sampled(InteractionHand hand) {
		ItemStack item = getItemInHand(hand);
		Swing last = swings.get(hand);
		Map<String, Float> values = drafts.values(drawn.id());
		if (last != null && last.animation == drawn && last.values.equals(values) && last.tests.equals(drafts.tests)
			&& last.cut == cut && ItemStack.isSameItemSameComponents(item, last.item)) return last;
		Stream<Float> times = steps(0, drawn.length());
		if (cut != null) times = Stream.concat(times, steps(cut.from(), cut.to())).distinct().sorted();
		List<Moment> path = moments(hand, times.toList());
		String side = right(hand) ? "right" : "left";
		List<Float> keyTimes = Stream.of(side + "_arm", side + "_item").flatMap(this::turns).distinct().sorted().toList();
		Swing swing = new Swing(drawn, values, Map.copyOf(drafts.tests), item.copy(), cut, path, moments(hand, keyTimes));
		swings.put(hand, swing);
		return swing;
	}

	private static Stream<Float> steps(float from, float to) {
		int steps = Mth.clamp(Mth.ceil((to - from) * 80), 1, 150);
		return IntStream.rangeClosed(0, steps).mapToObj(i -> from + (to - from) * i / steps);
	}

	boolean right(InteractionHand hand) {
		return (hand == InteractionHand.MAIN_HAND) == (getMainArm() == HumanoidArm.RIGHT);
	}

	private Stream<Float> turns(String bone) {
		Animation.Bone tracks = drawn.bones().get(bone);
		return tracks == null || tracks.rotation() == null ? Stream.empty() : Floats.asList(tracks.rotation().times()).stream();
	}

	private List<Moment> moments(InteractionHand hand, List<Float> times) {
		List<Blade> blades = new ArrayList<>();
		ClientAnimations.testing(drafts.tests, () -> blades.addAll(BladeSampler.sample(this, hand, drawn, drafts.values(drawn.id()), times)));
		return IntStream.range(0, times.size()).mapToObj(i -> new Moment(times.get(i), blades.get(i))).toList();
	}

	// rendering restores the model, pose it again to read bones
	private void measure(Animation animation, List<Playing> along, PlayerModel<AbstractClientPlayer> model, float ticks, Matrix4f root) {
		model.setupAnim(this, 0, 0, tickCount + ticks, 0, 0);
		Map<String, ModelPart> parts = Map.of("head", model.head, "body", model.body,
			"right_arm", model.rightArm, "left_arm", model.leftArm,
			"right_leg", model.rightLeg, "left_leg", model.leftLeg);
		Map<String, FirstPerson.Hand> hands = Map.of("right_item", rightItem, "left_item", leftItem);
		Map<String, MobPose.Values> vanilla = values(parts);
		Map<String, MobPose.Values> under = new HashMap<>();
		double now = level().getGameTime() + (double) ticks;
		List<Bone> moved = ModelAnimator.pose(model, this, along, now, ticks, new ArrayList<>());
		under.putAll(values(parts));
		ModelAnimator.restore(moved);
		ModelAnimator.poseHands(this, along, now, ticks, hands, Playing::animation);
		hands.forEach((name, hand) -> under.put(name, values(hand)));
		List<Bone> touched = ModelAnimator.apply(model, this, ticks);
		Map<String, ModelPart> outer = Map.of("head", model.hat, "body", model.jacket,
			"right_arm", model.rightSleeve, "left_arm", model.leftSleeve,
			"right_leg", model.rightPants, "left_leg", model.leftPants);
		parts.forEach((name, part) -> {
			ModelPart.Cube cube = part.getRandomCube(RandomSource.create(0));
			ModelPart seen = outer.get(name).visible ? outer.get(name) : part;
			DrawnBone bone = (DrawnBone) ModelPartBones.bone(part);
			posed.put(name, Posed.of(animation, name, new MobPose.Part(root, bone.initial(), vanilla.get(name), under.get(name), bone.now(),
				new Vector3f(cube.minX, cube.minY, cube.minZ), new Vector3f(cube.maxX, cube.maxY, cube.maxZ), () -> seen.visible ? ModelPartBones.faces(seen) : List.of())));
		});
		ModelAnimator.restore(touched);
		ModelAnimator.hands(this, ticks, hands, Playing::animation);
		item(animation, "right_item", "right_arm", under.get("right_item"), -1);
		item(animation, "left_item", "left_arm", under.get("left_item"), 1);
	}

	private static Map<String, MobPose.Values> values(Map<String, ModelPart> parts) {
		Map<String, MobPose.Values> values = new HashMap<>();
		parts.forEach((name, part) -> values.put(name, ((DrawnBone) ModelPartBones.bone(part)).now()));
		return values;
	}

	private static MobPose.Values values(FirstPerson.Hand hand) {
		return new MobPose.Values(new Vector3f(hand.position), new Vector3f(hand.rotation), new Vector3f(hand.scale));
	}

	private void item(Animation animation, String name, String arm, MobPose.Values under, float x) {
		Posed holder = posed.get(arm);
		Matrix4f grip = new Matrix4f(holder.parent()).translate((holder.position().x + slim(arm)) / 16, holder.position().y / 16, holder.position().z / 16)
			.rotate(new Quaternionf().rotationZYX(holder.rotation().z, holder.rotation().y, holder.rotation().x)).scale(holder.scale()).translate(x / 16, 0.625F, -0.125F);
		MobPose.Values rest = new MobPose.Values(new Vector3f(), new Vector3f(), new Vector3f(1));
		posed.put(name, Posed.of(animation, name, new MobPose.Part(grip, rest, rest, under, values(name.equals("right_item") ? rightItem : leftItem),
			new Vector3f(-1, -3, -14), new Vector3f(1, 3, 0), () -> BladeSampler.corners(this, held(name), name.equals("right_item")))));
	}

	float slim(String arm) {
		if (getSkin().model() != PlayerSkin.Model.SLIM) return 0;
		return arm.equals("right_arm") ? 0.5F : -0.5F;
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
		// the super constructor calls this before self is set
		if (self == null) return ItemStack.EMPTY;
		if (slot == EquipmentSlot.OFFHAND) return off == null ? HeldItem.off() : off;
		if (slot != EquipmentSlot.MAINHAND) return WornArmor.player(slot, self.getItemBySlot(slot));
		if (threw) return ItemStack.EMPTY;
		return main == null ? HeldItem.player() : main;
	}

	public Moves moves() {
		return ClientMoves.moves();
	}

	float reach(Move.Hit hit) {
		return Hits.reach(armed(), moves().weapon(this), hit);
	}

	PreviewPlayer armed() {
		// assignAllValues skips attributes self never used, clear old modifiers first
		armedWith.forEach(this::disarm);
		getAttributes().assignAllValues(self.getAttributes());
		for (EquipmentSlot slot : HANDS) {
			disarm(slot, self.getItemBySlot(slot));
			armedWith.put(slot, getItemBySlot(slot).copy());
		}
		armedWith.forEach((slot, stack) -> stack.forEachModifier(slot, (attribute, modifier) -> {
			if (getAttribute(attribute) != null) getAttribute(attribute).addOrUpdateTransientModifier(modifier);
		}));
		return this;
	}

	private void disarm(EquipmentSlot slot, ItemStack stack) {
		stack.forEachModifier(slot, (attribute, modifier) -> {
			if (getAttribute(attribute) != null) getAttribute(attribute).removeModifier(modifier);
		});
	}

	@Override
	public HumanoidArm getMainArm() {
		return self == null ? HumanoidArm.RIGHT : self.getMainArm();
	}

	@Override
	public boolean isModelPartShown(PlayerModelPart part) {
		// citadel draws its patreon follower with the cape
		return part != PlayerModelPart.CAPE && self.isModelPartShown(part);
	}

	// shares the profile, so a spectating user would only get a head
	@Override
	public boolean isSpectator() {
		return false;
	}

	@Override
	public boolean isInvisibleTo(Player player) {
		return true;
	}
}
