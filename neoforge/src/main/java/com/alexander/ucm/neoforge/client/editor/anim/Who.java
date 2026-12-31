package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.EditorClient;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

final class Who extends Browser {
	// a little to the side so long mobs read
	private static final float FACING = 150;
	private static final int MADE_PER_FRAME = 2;
	@Nullable
	private static EntityType<?> mob;

	private final AnimationScreen screen;
	private final PreviewPlayer player;
	private Preview preview;
	private final List<EntityType<?>> mobs;
	@Nullable
	private final EntityType<?> looked;

	// null for a mob that can't be made or drawn
	private final Map<EntityType<?>, Model> drawn = new HashMap<>();
	private int making;

	private record Model(LivingEntity entity, TileModels.Fit fit) {
	}

	Who(AnimationScreen screen, PreviewPlayer player) {
		super(72, 76);
		this.screen = screen;
		this.player = player;
		mobs = BuiltInRegistries.ENTITY_TYPE.stream().filter(Who::isMob)
			.<EntityType<?>>map(type -> type).sorted(Comparator.comparing(type -> type.getDescription().getString())).toList();
		Entity aimed = Minecraft.getInstance().crosshairPickEntity;
		looked = aimed != null && mobs.contains(aimed.getType()) ? aimed.getType() : null;
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.who.tooltip")));
		button.layout(l -> l.widthPercent(100));
		layout(l -> l.width(84).minWidth(48).flexShrink(20)).addChild(button);
		become(mob);
	}

	static boolean isMob(EntityType<?> type) {
		return type != EntityType.PLAYER && DefaultAttributes.hasSupplier(type);
	}

	@Nullable
	static EntityType<?> of(ResourceLocation file) {
		return BuiltInRegistries.ENTITY_TYPE.stream().filter(type -> isMob(type) && file.getPath().equals("animations/" + EntityType.getKey(type).getPath()))
			.findFirst().orElse(null);
	}

	void become(@Nullable EntityType<?> picked) {
		mob = picked;
		if (picked == null) player.stand();
		preview = picked == null ? player : new PreviewMob(picked, player.level(), screen.drafts);
		name(picked == null ? Component.translatable("ucm.animator.who.player") : picked.getDescription());
	}

	@Nullable
	EntityType<?> mob() {
		return mob;
	}

	Preview preview() {
		return preview;
	}

	@Nullable
	ResourceLocation file() {
		return mob == null ? null : Drafts.inPack("animations/" + EntityType.getKey(mob).getPath());
	}

	private boolean hasSomething(EntityType<?> type) {
		return EditorClient.mobAttacks.stream().anyMatch(attack -> attack.types().contains(type)) || screen.drafts.hasOwn(type);
	}

	@Override
	protected List<Category> categories() {
		return List.of(new Category("suggested", Component.translatable("ucm.animator.browser.suggested"), this::suggested),
			new Category(ALL, Component.translatable("ucm.animator.who.all"), this::everyone));
	}

	// a search also finds you
	private List<Tile> everyone() {
		Stream<Tile> every = mobs.stream().map(type -> tile(type, null));
		return (search.getText().isBlank() ? every : Stream.concat(Stream.of(yourself()), every)).toList();
	}

	private Tile yourself() {
		Component you = Component.translatable("ucm.animator.who.player");
		return new Tile("minecraft:player", you, List.of(), (you.getString() + " minecraft:player").toLowerCase(Locale.ROOT),
			mob == null, () -> new Portrait(null), () -> screen.pick(null));
	}

	private List<Tile> suggested() {
		Stream<Tile> first = Stream.of(yourself());
		if (looked != null) first = Stream.concat(first, Stream.of(tile(looked, Component.translatable("ucm.animator.who.looked"))));
		return Stream.concat(first, mobs.stream().filter(type -> type != looked && hasSomething(type)).map(type -> tile(type, null))).toList();
	}

	private Tile tile(EntityType<?> type, @Nullable Component line) {
		String id = EntityType.getKey(type).toString();
		return new Tile(id, type.getDescription(), line == null ? List.of() : List.of(line), (type.getDescription().getString() + " " + id).toLowerCase(Locale.ROOT),
			type == mob, () -> new Portrait(type), () -> screen.pick(type));
	}

	@Override
	protected void frame() {
		making = 0;
	}

	@Override
	void hide() {
		super.hide();
		drawn.clear();
	}

	// a null type is you
	private final class Portrait extends UIElement {
		@Nullable
		private final EntityType<?> type;

		private Portrait(@Nullable EntityType<?> type) {
			this.type = type;
		}

		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			if (!drawn.containsKey(type)) {
				if (making == MADE_PER_FRAME) return;
				making++;
				drawn.put(type, type == null ? measure(Minecraft.getInstance().player) : make(type));
			}
			Model model = drawn.get(type);
			if (model == null) return;
			PoseStack pose = model.fit().centered(context.graphics, getContentX(), getContentY(), getContentWidth(), getContentHeight(), 4, 36);
			context.graphics.flush();
			context.enableScissor(getContentX(), getContentY(), getContentWidth(), getContentHeight());
			Lighting.setupForEntityInInventory();
			boolean fine = draw(model.entity(), pose, context.graphics.bufferSource());
			context.graphics.flush();
			Lighting.setupFor3DItems();
			context.disableScissor();
			if (!fine) drawn.put(type, null);
		}
	}

	@Nullable
	private Model make(EntityType<?> type) {
		return PreviewMob.create(type, player.level()) instanceof LivingEntity living ? measure(living) : null;
	}

	// also a try on a throwaway buffer, a broken renderer leaves a half built vertex
	@Nullable
	private static Model measure(LivingEntity entity) {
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
