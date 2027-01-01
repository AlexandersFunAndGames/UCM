package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.Constants;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.neoforge.client.anim.SeeThrough;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import net.minecraft.Util;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL20;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

// the entity's model drawn again with another texture, like spider eyes
public final class EntityOverlays {
	private static final String FOLDER = "textures/overlays/";
	private static final String PACKS = "shaders/core/ucm/";
	// one that did not load stays here as null
	private static final Map<ResourceLocation, ShaderInstance> shaders = new HashMap<>();
	private static final Function<Look, RenderType> TYPES = Util.memoize(EntityOverlays::type);
	// pack shaders take their uniforms per draw, so those layers can't share a batch
	private static final List<Layer> pending = new ArrayList<>();
	private static final List<ByteBufferBuilder> POOL = new ArrayList<>();
	private static final float[] fog = new float[4];
	// fog mixes its color in, which adding would turn into a glow
	private static final RenderStateShard.TexturingStateShard BLACK_FOG = new RenderStateShard.TexturingStateShard("ucm_black_fog", () -> {
		System.arraycopy(RenderSystem.getShaderFogColor(), 0, fog, 0, 4);
		RenderSystem.setShaderFogColor(0, 0, 0, fog[3]);
	}, () -> RenderSystem.setShaderFogColor(fog[0], fog[1], fog[2], fog[3]));

	public static MultiBufferSource wrap(Entity entity, MultiBufferSource buffers) {
		List<EntityLooks.Shown> looks = EffectStage.drawing.looks.of(entity);
		// an invisible one has no model to lay it on
		if (looks.isEmpty() || !EntityGlows.drawing || entity.isInvisible()) return buffers;
		List<Layer> layers = new ArrayList<>();
		for (EntityLooks.Shown look : looks) {
			EffectFile.EntityLook layer = look.layer();
			float amount = look.amount();
			if (layer.look() != EffectFile.EntityLook.Look.OVERLAY || amount <= 0) continue;
			ResourceLocation texture = layer.texture().withPath(path -> FOLDER + path + ".png");
			if (EntityGlows.missing(texture)) continue;
			// shader packs replace core shaders, so ours stay off with one
			boolean pack = SeeThrough.shaders();
			ShaderInstance shader = layer.shader() == null || pack ? null : shader(layer.shader());
			RenderType type = TYPES.apply(new Look(texture, shader == null ? null : layer.shader(), layer.blend() == EffectFile.Blend.ADD, layer.glow(), pack));
			layers.add(new Layer(type, look, amount, shader));
		}
		if (layers.isEmpty()) return buffers;
		ResourceLocation[] skin = new ResourceLocation[1];
		return type -> {
			VertexConsumer buffer = buffers.getBuffer(type);
			if (HitFlash.drawingItem || type.format() != DefaultVertexFormat.NEW_ENTITY || type.mode() != VertexFormat.Mode.QUADS) return buffer;
			// the first skin asked for is the main model, a slime's shell shares it. armor has other uvs, a minecart's block comes before the cart
			ResourceLocation texture = EntityGlows.texture(type).orElse(null);
			if (skin[0] == null && texture != null && !texture.equals(InventoryMenu.BLOCK_ATLAS) && !texture.equals(Sheets.CHEST_SHEET)) skin[0] = texture;
			if (texture == null || !texture.equals(skin[0])) return buffer;
			return VertexMultiConsumer.create(new Copy(layers), HitFlash.keep(buffers, type, buffer));
		};
	}

	static void flush() {
		pending.forEach(Layer::draw);
		pending.clear();
	}

	// ids as effect files write them
	public static List<ResourceLocation> shaders() {
		return shaders.keySet().stream().filter(id -> shaders.get(id) != null).sorted().toList();
	}

	public static void reload(RegisterClientReloadListenersEvent event) {
		event.registerReloadListener((ResourceManagerReloadListener) EntityOverlays::load);
	}

	private static void load(ResourceManager manager) {
		for (ShaderInstance shader : shaders.values()) {
			if (shader != null) shader.close();
		}
		shaders.clear();
		for (ResourceLocation file : manager.listResources("shaders/core/ucm", name -> name.getPath().endsWith(".json")).keySet()) {
			ResourceLocation id = file.withPath(path -> path.substring(PACKS.length(), path.length() - ".json".length()));
			shaders.put(id, compile(manager, id));
		}
	}

	@Nullable
	private static ShaderInstance compile(ResourceManager manager, ResourceLocation id) {
		try {
			ShaderInstance shader = new ShaderInstance(manager, id.withPrefix("ucm/"), DefaultVertexFormat.NEW_ENTITY);
			// a failed link only warns, drawing with it would break
			if (GlStateManager.glGetProgrami(shader.getId(), GL20.GL_LINK_STATUS) != 0) return shader;
			Constants.LOGGER.error("Entity shader {} did not link: {}", id, GlStateManager.glGetProgramInfoLog(shader.getId(), 32768));
			shader.close();
		} catch (IOException e) {
			Constants.LOGGER.error("Could not load the entity shader {}", id, e);
		}
		return null;
	}

	@Nullable
	private static ShaderInstance shader(ResourceLocation id) {
		ShaderInstance shader = shaders.get(id);
		if (shader == null && !shaders.containsKey(id)) {
			Constants.LOGGER.error("There is no entity shader {} in shaders/core/ucm", id);
			shaders.put(id, null);
		}
		return shader;
	}

	private static RenderType type(Look look) {
		// eyes fades alpha with the fog too, which darkens a normal blend
		RenderStateShard.ShaderStateShard shader = look.shader != null ? new RenderStateShard.ShaderStateShard(() -> shaders.get(look.shader))
			: look.glow && look.add ? RenderStateShard.RENDERTYPE_EYES_SHADER : RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER;
		var state = RenderType.CompositeState.builder()
			.setShaderState(shader)
			.setTextureState(new RenderStateShard.TextureStateShard(look.texture, false, false))
			.setTransparencyState(look.add ? RenderStateShard.LIGHTNING_TRANSPARENCY : RenderStateShard.TRANSLUCENT_TRANSPARENCY)
			// equal only lands where the model itself drew, shader packs may move it a hair
			.setDepthTestState(look.pack ? RenderStateShard.LEQUAL_DEPTH_TEST : RenderStateShard.EQUAL_DEPTH_TEST)
			.setLightmapState(RenderStateShard.LIGHTMAP)
			.setOverlayState(RenderStateShard.OVERLAY)
			.setWriteMaskState(RenderStateShard.COLOR_WRITE);
		if (look.add && !look.glow) state.setTexturingState(BLACK_FOG);
		return RenderType.create("ucm_overlay", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, state.createCompositeState(false));
	}

	private record Look(ResourceLocation texture, @Nullable ResourceLocation shader, boolean add, boolean glow, boolean pack) {
	}

	// one layer on one entity for this draw
	private static final class Layer {
		private final RenderType type;
		private final EntityLooks.Shown look;
		private final float amount, u, v;
		private final int color;
		@Nullable
		private final ShaderInstance shader;
		@Nullable
		private BufferBuilder builder;

		private Layer(RenderType type, EntityLooks.Shown look, float amount, @Nullable ShaderInstance shader) {
			this.type = type;
			this.look = look;
			this.amount = amount;
			this.shader = shader;
			color = FastColor.ARGB32.color(Math.round(amount * 255), look.layer().color());
			u = EntityGlows.scroll(look.layer().scroll().x);
			v = EntityGlows.scroll(look.layer().scroll().y);
		}

		private VertexConsumer buffer() {
			if (shader == null) return EntityGlows.buffer(type);
			if (builder == null) {
				if (pending.size() == POOL.size()) POOL.add(new ByteBufferBuilder(1536));
				builder = new BufferBuilder(POOL.get(pending.size()), VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
				pending.add(this);
			}
			return builder;
		}

		private void draw() {
			// one shader serves every layer with its id, so the values go back after
			Map<Uniform, Float> before = new HashMap<>();
			look.inputs.forEach((name, value) -> set(name, value, before));
			set("Strength", amount, before);
			set("UcmTime", look.seconds(), before);
			type.draw(builder.buildOrThrow());
			builder = null;
			before.forEach(Uniform::set);
		}

		// packs name these as they like, anything that isn't a float is left alone
		private void set(String name, float value, Map<Uniform, Float> before) {
			Uniform uniform = shader.getUniform(name);
			if (uniform == null || uniform.getType() != Uniform.UT_FLOAT1) return;
			before.put(uniform, uniform.getFloatBuffer().get(0));
			uniform.set(value);
		}
	}

	// holds a quad until it's whole, then draws it once for every layer
	private static final class Copy implements VertexConsumer {
		private final List<Layer> layers;
		private final Vector3f[] corners = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
		private final float[] us = new float[4], vs = new float[4];
		private final int[] overlays = new int[4], lights = new int[4];
		private int count;

		private Copy(List<Layer> layers) {
			this.layers = layers;
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			corners[count].set(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			us[count] = u;
			vs[count] = v;
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			overlays[count] = u | v << 16;
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			lights[count] = u | v << 16;
			return this;
		}

		// the normal is the last thing a vertex gets
		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			if (++count < 4) return this;
			count = 0;
			for (Layer layer : layers) {
				VertexConsumer buffer = layer.buffer();
				boolean glow = layer.look.layer().glow();
				// the translucent shader still shades by face, straight up comes out brightest
				boolean flat = glow && layer.shader == null && layer.look.layer().blend() == EffectFile.Blend.NORMAL;
				// the positions stay exactly as they came, the equal depth test needs that
				for (int i = 0; i < 4; i++) {
					Vector3f at = corners[i];
					buffer.addVertex(at.x, at.y, at.z, layer.color, us[i] + layer.u, vs[i] + layer.v, overlays[i],
						glow ? LightTexture.FULL_BRIGHT : lights[i], flat ? 0 : x, flat ? 1 : y, flat ? 0 : z);
				}
			}
			return this;
		}
	}

	private EntityOverlays() {
	}
}
