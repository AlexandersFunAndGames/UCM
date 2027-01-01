package com.alexander.ucm.neoforge.compat.irons_artifice;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.GeckoJson;
import com.alexander.ucm.mixin.geckolib.SingletonAnimatableInstanceCacheAccessor;
import com.alexander.ucm.move.GunLooks;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.google.gson.JsonObject;
import io.redspace.irons_artifice.api.GunAnimations;
import io.redspace.irons_artifice.client.ClientHelper;
import io.redspace.irons_artifice.client.HeldItemRenderContext;
import io.redspace.irons_artifice.item.GunItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animation.keyframe.BoneAnimation;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.model.GeoModel;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

// only load this class when irons_artifice is installed
public final class GunModels {
	// Artifice's own names have no colon
	private static final String IDLE = "idle:";
	// a space, so no animation id can be the same
	private static final String RELOAD = "ucm reload";
	private static final int BLEND = 4;
	private static final Map<Key, Optional<Animation>> BAKED = new HashMap<>();
	private static final Map<ResourceLocation, RawAnimation> IDLES = new HashMap<>();
	private static final Set<ResourceLocation> BROKEN = new HashSet<>();

	private record Key(ResourceLocation file, String name) {
	}

	public record Play(String name, double speed, double stretch) {
	}

	@Nullable
	private static GunLooks looks(ItemStack stack, @Nullable LivingEntity holder) {
		Weapon weapon = ClientMoves.moves().weapon(stack, holder == null ? ItemStack.EMPTY : holder.getOffhandItem());
		return weapon == null ? null : weapon.gun();
	}

	@Nullable
	public static Play play(GunItem gun, long instance, ItemStack stack, String name, double speed, LivingEntity holder) {
		// only an animation a script plays may loop
		if (name.indexOf(':') >= 0) return trigger(gun, instance, name, ResourceLocation.parse(name), speed, 1, Animation.LoopType.DEFAULT);
		GunLooks looks = looks(stack, holder);
		GunLooks.Look look = looks == null ? null : looks.look(moment(stack, name));
		if (look == null || look.animation() == null) return null;
		boolean reload = name.equals(GunAnimations.RELOAD);
		var ours = ClientAnimations.animation(look.animation());
		// skips and offsets are seconds into Artifice's reload
		double stretch = reload && ours != null ? ours.length() * 20 / gun.getGun().reloadTimeTicks() : 1;
		return trigger(gun, instance, reload ? RELOAD : look.animation().toString(), look.animation(), speed * look.speed() * stretch, stretch, Animation.LoopType.PLAY_ONCE);
	}

	@Nullable
	private static Play trigger(GunItem gun, long instance, String name, ResourceLocation id, double speed, double stretch, Animation.LoopType loop) {
		var ours = ClientAnimations.animation(id);
		if (ours == null || !(ours.length() > 0)) return null;
		AnimationController<?> controller = gun.getAnimatableInstanceCache().getManagerForId(instance).getAnimationControllers().get(GunAnimations.CONTROLLER_ACTIONS);
		controller.triggerableAnim(name, RawAnimation.begin().then(id.toString(), loop));
		return new Play(name, speed, stretch);
	}

	public static boolean reloads(GunItem gun, long instance) {
		return gun.getAnimatableInstanceCache().getManagerForId(instance).getAnimationControllers().get(GunAnimations.CONTROLLER_ACTIONS)
			instanceof GunItem.OffsetableAnimationController<?> controller && controller.isTriggeredAnimation(RELOAD);
	}

	private static GunLooks.Moment moment(ItemStack stack, String name) {
		int rounds = GunItem.getMagazine(stack).count();
		return switch (name) {
			case GunAnimations.EQUIP -> GunLooks.Moment.DRAW;
			case GunAnimations.RELOAD -> rounds == 0 ? GunLooks.Moment.RELOAD_EMPTY : GunLooks.Moment.RELOAD;
			// the shot itself isn't taken off here yet
			default -> rounds <= 1 ? GunLooks.Moment.LAST_SHOT : GunLooks.Moment.FIRE;
		};
	}

	public static void dryFire(Player player) {
		ItemStack stack = player.getMainHandItem();
		GunLooks looks = looks(stack, player);
		GunLooks.Look look = looks == null ? null : looks.look(GunLooks.Moment.DRY_FIRE);
		if (look == null || look.animation() == null || !(stack.getItem() instanceof GunItem gun)) return;
		long instance = GeoItem.getId(stack);
		Play play = trigger(gun, instance, look.animation().toString(), look.animation(), look.speed(), 1, Animation.LoopType.PLAY_ONCE);
		if (play != null) ClientHelper.playClientGunAnimation(gun, instance, play.name(), play.speed(), 0, 0, 0);
	}

	// false leaves it to Artifice
	public static boolean idle(AnimationState<GunItem> state) {
		AnimationController<GunItem> controller = state.getController();
		ItemStack stack = state.getData(DataTickets.ITEMSTACK);
		LivingEntity holder = HeldItemRenderContext.holder();
		// the hotbar icon shares its animations with the held gun
		if (holder == null && controller.getCurrentRawAnimation() != null) return true;
		ResourceLocation id = stack == null ? null : idle(stack, holder);
		controller.transitionLength(id == null ? 0 : BLEND);
		if (id == null) return false;
		state.setAnimation(IDLES.computeIfAbsent(id, GunModels::held));
		return true;
	}

	// one that ends would drop the gun out of the hands
	private static RawAnimation held(ResourceLocation id) {
		boolean repeats = ClientAnimations.animation(id).loop() == com.alexander.ucm.anim.Animation.Loop.LOOP;
		return RawAnimation.begin().then(IDLE + id, repeats ? Animation.LoopType.LOOP : Animation.LoopType.HOLD_ON_LAST_FRAME);
	}

	@Nullable
	private static ResourceLocation idle(ItemStack stack, @Nullable LivingEntity holder) {
		GunLooks looks = looks(stack, holder);
		if (looks == null) return null;
		ResourceLocation id = null;
		if (holder != null && holder.isSprinting()) id = idle(looks, GunLooks.Moment.SPRINT);
		if (id == null && holder != null && holder.onGround() && holder.walkAnimation.speed() > 0.1F) id = idle(looks, GunLooks.Moment.WALK);
		if (id == null && GunItem.getMagazine(stack).count() == 0) id = idle(looks, GunLooks.Moment.IDLE_EMPTY);
		return id == null ? idle(looks, GunLooks.Moment.IDLE) : id;
	}

	@Nullable
	private static ResourceLocation idle(GunLooks looks, GunLooks.Moment moment) {
		GunLooks.Look look = looks.look(moment);
		ResourceLocation id = look == null ? null : look.animation();
		return id == null || BROKEN.contains(id) || ClientAnimations.animation(id) == null ? null : id;
	}

	@Nullable
	public static <T extends GeoAnimatable> Animation animation(GeoModel<T> model, T gun, String name) {
		if (name.indexOf(':') < 0) return null;
		Key key = new Key(model.getAnimationResource(gun), name);
		return BAKED.computeIfAbsent(key, k -> Optional.ofNullable(bake(key))).orElse(null);
	}

	@Nullable
	private static Animation bake(Key key) {
		boolean idle = key.name.startsWith(IDLE);
		ResourceLocation id = ResourceLocation.parse(idle ? key.name.substring(IDLE.length()) : key.name);
		JsonObject json = ClientAnimations.json(id);
		if (json == null) return null;
		JsonObject list = new JsonObject();
		list.add(key.name, GeckoJson.toGecko(json));
		Animation ours;
		// geckolib throws on molang it can't read
		try {
			ours = KeyFramesAdapter.GEO_GSON.fromJson(list, BakedAnimations.class).getAnimation(key.name);
		} catch (RuntimeException e) {
			Constants.LOGGER.warn("GeckoLib couldn't read {} for a gun", id, e);
			BROKEN.add(id);
			return null;
		}
		BakedAnimations file = GeckoLibCache.getBakedAnimations().get(key.file);
		Animation rest = file == null ? null : file.getAnimation(GunAnimations.IDLE);
		if (!idle || ours == null || rest == null) return ours;
		// the arms and hammer only hold still because the gun's own idle puts them there
		List<BoneAnimation> bones = new ArrayList<>(List.of(ours.boneAnimations()));
		Arrays.stream(rest.boneAnimations()).filter(bone -> bones.stream().noneMatch(own -> own.boneName().equals(bone.boneName()))).toList().forEach(bones::add);
		return new Animation(ours.name(), ours.length(), ours.loopType(), bones.toArray(BoneAnimation[]::new), ours.keyFrames());
	}

	// controllers hold on to what they play
	public static void reset() {
		BAKED.clear();
		IDLES.clear();
		BROKEN.clear();
		BuiltInRegistries.ITEM.stream().filter(GunItem.class::isInstance).map(GunItem.class::cast).forEach(gun -> {
			if (!(gun.getAnimatableInstanceCache() instanceof SingletonAnimatableInstanceCacheAccessor cache)) return;
			cache.ucm$getManagers().values().forEach(manager -> {
				AnimationController<?> idle = manager.getAnimationControllers().get(GunAnimations.CONTROLLER_IDLE);
				if (idle != null) idle.forceAnimationReset();
			});
		});
	}

	private GunModels() {
	}
}
