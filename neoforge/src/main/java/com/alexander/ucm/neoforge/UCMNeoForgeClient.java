package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.ThrownWeapon;
import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.neoforge.client.Afterimages;
import com.alexander.ucm.neoforge.client.ClientEffects;
import com.alexander.ucm.neoforge.client.ClientParticles;
import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.neoforge.client.EntityOverlays;
import com.alexander.ucm.neoforge.client.PostEffects;
import com.alexander.ucm.neoforge.client.ScreenEffects;
import com.alexander.ucm.neoforge.client.Trails;
import com.alexander.ucm.neoforge.client.WorldEffects;
import com.alexander.ucm.neoforge.client.PackKeys;
import com.alexander.ucm.neoforge.client.WorldAssets;
import com.alexander.ucm.neoforge.client.anim.AnchorPoints;
import com.alexander.ucm.neoforge.client.anim.DraggedWeapon;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.EmfCompat;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.alexander.ucm.neoforge.client.anim.ModelExport;
import com.alexander.ucm.neoforge.client.anim.PunchyCompat;
import com.alexander.ucm.neoforge.client.anim.RecordedCopies;
import com.alexander.ucm.neoforge.client.anim.SeeThrough;
import com.alexander.ucm.neoforge.client.editor.EditorWindow;
import com.alexander.ucm.neoforge.client.editor.GuideToast;
import com.alexander.ucm.neoforge.client.move.CameraRows;
import com.alexander.ucm.neoforge.client.move.ClientAttacks;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.alexander.ucm.neoforge.client.move.EmptyHands;
import com.alexander.ucm.neoforge.client.move.HitFeedback;
import com.alexander.ucm.neoforge.client.move.LocalAttacks;
import com.alexander.ucm.neoforge.client.move.LocalLock;
import com.alexander.ucm.neoforge.client.move.LocalMoves;
import com.alexander.ucm.neoforge.client.move.LocalRows;
import com.alexander.ucm.neoforge.client.move.MoveTooltip;
import com.alexander.ucm.neoforge.client.move.ThrownWeaponRenderer;
import com.alexander.ucm.neoforge.compat.combat_roll.CombatRollCompat;
import com.alexander.ucm.neoforge.api.AttackBlocker;
import com.alexander.ucm.neoforge.compat.irons_artifice.GunModels;
import com.alexander.ucm.neoforge.compat.parcool.ParCoolCompat;
import com.alexander.ucm.neoforge.compat.spells.Spells;
import com.alexander.ucm.neoforge.compat.playeranimator.PlayerAnimatorCompat;
import com.alexander.ucm.state.StateFile;
import com.alexander.ucm.state.States;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4fStack;

import java.util.Set;

@Mod(value = Constants.MOD_ID, dist = Dist.CLIENT)
public class UCMNeoForgeClient {
	// the mod writes these itself, so the config screen leaves them out
	private static final Set<String> REMEMBERED = Set.of("editor_window_bounds", "preview_window_bounds");

	public UCMNeoForgeClient(IEventBus modEventBus, ModContainer container) {
		container.registerConfig(ModConfig.Type.CLIENT, UCMClientConfig.SPEC);
		container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new ConfigurationScreen(mod, parent,
			(context, key, element) -> REMEMBERED.contains(key) ? null : element));
		modEventBus.addListener(RegisterKeyMappingsEvent.class, event -> {
			for (KeyMapping key : LocalMoves.KEYS) event.register(key);
			event.register(LocalLock.KEY);
			event.register(MoveTooltip.KEY);
			event.register(EditorClient.EDITOR_KEY);
			event.register(EditorClient.ANIMATIONS_KEY);
			EditorKeys.ALL.forEach(event::register);
		});
		modEventBus.addListener(EntityRenderersEvent.AddLayers.class, event -> {
			ModelAnimator.forget();
			AnchorPoints.forgetMissing();
			RecordedCopies.remeasure();
			if (ModList.get().isLoaded("irons_artifice")) GunModels.reset();
		});
		modEventBus.addListener(EntityRenderersEvent.RegisterRenderers.class, event -> event.registerEntityRenderer(UCMEntities.THROWN_WEAPON, ThrownWeaponRenderer::new));
		modEventBus.addListener(SeeThrough::register);
		modEventBus.addListener(Trails::register);
		modEventBus.addListener(WorldAssets::register);
		modEventBus.addListener(PostEffects::reload);
		modEventBus.addListener(EntityOverlays::reload);
		modEventBus.addListener(WorldEffects::reload);
		modEventBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ScreenEffects.ID, ScreenEffects::draw));
		if (ModList.get().isLoaded("combat_roll")) CombatRollCompat.register();
		if (ModList.get().isLoaded("parcool")) ParCoolCompat.register();
		if (ModList.get().isLoaded("skillcasting") || ModList.get().isLoaded("irons_spellbooks")) AttackBlocker.register(player -> player.isLocalPlayer() && Spells.system().localCasting(player));
		if (ModList.get().isLoaded("playeranimator")) modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(PlayerAnimatorCompat::register));
		if (ModList.get().isLoaded("punchy")) modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(PunchyCompat::register));
		if (ModList.get().isLoaded("entity_model_features")) modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(EmfCompat::register));
		sessionListeners();
		// registered after the logout listener, an open editor closes after everything was cleared
		if (ModList.get().isLoaded("ldlib2")) EditorWindow.register(modEventBus);
		tickListeners();
		inputListeners();
		worldListeners();
		renderListeners();
		NeoForge.EVENT_BUS.addListener(RegisterClientCommandsEvent.class, event -> ModelExport.register(event.getDispatcher(), event.getBuildContext()));
	}

	private static void sessionListeners() {
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> {
			RecoveryClient.logout();
			EditorClient.clear();
			ClientAnimations.reset();
			ClientMoves.reset();
			ClientParticles.reset();
			ClientEffects.reset();
			ClientAttacks.reset();
			LocalAttacks.reset();
			LocalMoves.reset();
			PackKeys.clear();
			SeeThrough.free();
			WorldAssets.refresh();
		});
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.Clone.class, event -> {
			if (event.getOldPlayer().isDeadOrDying()) LocalAttacks.reset();
		});
		// after a /reload the tags arrive after our files
		NeoForge.EVENT_BUS.addListener(TagsUpdatedEvent.class, event -> {
			if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) ClientMoves.moves().tagsChanged();
		});
		// an open editor is removed after logout cleared everything, clear again
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingIn.class, event -> {
			EditorClient.clear();
			RecoveryClient.login();
			WorldAssets.refresh();
		});
	}

	private static void tickListeners() {
		// before attacks too, they aim at the locked one
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> LocalLock.tick());
		// pack keys go before attacks, some attacks start from one
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> PackKeys.tick());
		// attacks go before LocalMoves, which drops the clicks nothing took
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> LocalAttacks.tick());
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> LocalMoves.tick());
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> LocalRows.tick());
		// after everyone moved, the server's positions lag a few ticks
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> LocalRows.carryAlong());
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> GuideToast.tick());
		// effects first, a row's effect would age twice in the tick it starts in
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> ClientEffects.tick());
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> ClientAnimations.tick());
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> EditorClient.keys());
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> RecoveryClient.tick());
	}

	private static void inputListeners() {
		NeoForge.EVENT_BUS.addListener(AttackEntityEvent.class, event -> {
			if (event.getEntity() == Minecraft.getInstance().player) GuideToast.attacked(event.getTarget());
		});
		NeoForge.EVENT_BUS.addListener(LivingFallEvent.class, event -> {
			if (event.getEntity() instanceof Player player && player == Minecraft.getInstance().player && LocalAttacks.landing()) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, event -> {
			LocalMoves.holdTurn();
			LocalLock.turn(event.getPartialTick().getGameTimeDeltaPartialTick(true));
		});
		NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, event -> LocalMoves.input(event.getInput()));
		NeoForge.EVENT_BUS.addListener(InputEvent.InteractionKeyMappingTriggered.class, event -> {
			Minecraft mc = Minecraft.getInstance();
			if (event.isUseItem() && (LocalMoves.blocksUse() || LocalAttacks.blocksUse()
				|| event.getHand() == InteractionHand.OFF_HAND && ClientMoves.moves().twoHanded(mc.player))) {
				event.setCanceled(true);
				event.setSwingHand(false);
				return;
			}
			if (!event.isAttack()) return;
			boolean attacks = LocalAttacks.handles(mc);
			// mining is still fine
			boolean prevented = mc.hitResult.getType() != HitResult.Type.BLOCK && States.prevents(mc.player, StateFile.Prevents.ATTACK);
			if (!attacks && !prevented && !LocalMoves.handles(mc) && !Hits.stunned(mc.player)) return;
			event.setCanceled(true);
			event.setSwingHand(false);
			if (attacks) LocalAttacks.attackTriggered();
		});
	}

	private static void worldListeners() {
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EntityJoinLevelEvent.class, event -> {
			if (event.getLevel().isClientSide && event.getEntity() instanceof ThrownWeapon weapon) EmptyHands.spawned(weapon);
		});
		NeoForge.EVENT_BUS.addListener(EntityLeaveLevelEvent.class, event -> {
			if (!event.getLevel().isClientSide) return;
			ClientAnimations.remove(event.getEntity());
			if (event.getEntity() instanceof ThrownWeapon weapon) EmptyHands.gone(weapon);
		});
		NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, event -> {
			if (!event.getLevel().isClientSide()) return;
			ClientAnimations.clear();
			ClientEffects.clear();
			EmptyHands.clear();
		});
	}

	private static void renderListeners() {
		NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, HitFeedback::camera);
		NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFov.class, HitFeedback::fov);
		NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, event -> EffectStage.GAME.flashes.frame());
		NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> ClientEffects.frameDrawn());
		NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, CameraRows::camera);
		NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, event -> {
			if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
				EffectStage.GAME.anchors.beginFrame(event.getProjectionMatrix(), event.getModelViewMatrix(), event.getCamera().getPosition());
				DraggedWeapon.frame(event.getPartialTick().getGameTimeDeltaPartialTick(false));
				SeeThrough.beginFrame();
			}
			if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) SeeThrough.composite();
			if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
				Afterimages.world(event);
				if (!SeeThrough.shaders()) EffectStage.GAME.trails.world(event.getCamera().getPosition());
				EffectStage.GAME.world.draw(event.getStage(), event.getCamera().getPosition());
				EffectStage.GAME.texts.draw(event.getPoseStack(), event.getCamera());
				LocalLock.draw(event);
			}
			if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && SeeThrough.shaders()) overShaderPack(event);
			// fancy rain and clouds draw after particles, the depth from cover() keeps them off the body
			if (event.getStage() == (Minecraft.useShaderTransparency() ? RenderLevelStageEvent.Stage.AFTER_LEVEL : RenderLevelStageEvent.Stage.AFTER_PARTICLES))
				SeeThrough.cover();
		});
		NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, event -> {
			if (FirstPerson.bodyWeight() == 1) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, MoveTooltip::add);
		NeoForge.EVENT_BUS.addListener(ScreenEvent.KeyPressed.Pre.class, MoveTooltip::key);
		NeoForge.EVENT_BUS.addListener(ScreenEvent.KeyReleased.Pre.class, MoveTooltip::released);
		NeoForge.EVENT_BUS.addListener(ScreenEvent.MouseButtonPressed.Pre.class, MoveTooltip::mouse);
		NeoForge.EVENT_BUS.addListener(ScreenEvent.Closing.class, event -> MoveTooltip.closed());
		// ldlib puts tooltips above the mouse, the editors' top row has no room there
		NeoForge.EVENT_BUS.addListener(RenderTooltipEvent.Pre.class, event -> {
			boolean onEditor = EditorClient.drawingWindow || EditorClient.listener != null && EditorClient.listener == Minecraft.getInstance().screen;
			if (onEditor && event.getY() < 24) event.setY(event.getY() + 24);
		});
	}

	// Iris lets our own shader draw nothing until the pack is done with the level
	private static void overShaderPack(RenderLevelStageEvent event) {
		Matrix4fStack view = RenderSystem.getModelViewStack();
		view.pushMatrix().mul(event.getModelViewMatrix());
		RenderSystem.applyModelViewMatrix();
		EffectStage.GAME.trails.world(event.getCamera().getPosition());
		EffectStage.GAME.world.draw(event.getStage(), event.getCamera().getPosition());
		view.popMatrix();
		RenderSystem.applyModelViewMatrix();
		// the pack already drew the hands, their depth has to survive the clear before the hand pass
		if (EffectStage.GAME.trails.anyInHand()) RenderSystem.depthMask(false);
	}
}
