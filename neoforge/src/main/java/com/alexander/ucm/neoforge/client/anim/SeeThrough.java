package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.EntityGlows;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;

public final class SeeThrough {
	// 1 = half the screen height
	private static final float NEAR = 0.1F, FAR = 0.45F;
	private static final float[][] RIGHT_ARM = box(-3 / 16F, -2 / 16F, -2 / 16F, 1 / 16F, 10 / 16F, 2 / 16F);
	private static final float[][] LEFT_ARM = box(-1 / 16F, -2 / 16F, -2 / 16F, 3 / 16F, 10 / 16F, 2 / 16F);
	private static final float[][] CUBE = box(0, 0, 0, 1, 1, 1);
	private static final Map<BakedModel, float[][]> SHAPES = new WeakHashMap<>();
	private static final BooleanSupplier SHADER_PACK = shaderPack();
	private static ShaderInstance shader, front;
	private static TextureTarget target, opaque, translucent;
	private static boolean drawing, drawn;
	private static float closest;

	public static void register(RegisterShadersEvent event) {
		try {
			var provider = event.getResourceProvider();
			var body = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "see_through");
			var cover = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "see_through_front");
			event.registerShader(new ShaderInstance(provider, body, DefaultVertexFormat.POSITION), loaded -> shader = loaded);
			event.registerShader(new ShaderInstance(provider, cover, DefaultVertexFormat.POSITION), loaded -> front = loaded);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public static boolean on() {
		return UCMClientConfig.SEE_THROUGH.get() && !shaders();
	}

	public static boolean shaders() {
		return SHADER_PACK.getAsBoolean();
	}

	private static BooleanSupplier shaderPack() {
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object iris = api.getMethod("getInstance").invoke(null);
			Method inUse = api.getMethod("isShaderPackInUse");
			return () -> {
				try {
					return (boolean) inUse.invoke(iris);
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
			};
		} catch (ClassNotFoundException e) {
			return () -> false;
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Unexpected Iris API", e);
		}
	}

	public static void beginFrame() {
		drawn = false;
	}

	public static MultiBufferSource begin(MultiBufferSource buffers) {
		Minecraft mc = Minecraft.getInstance();
		RenderTarget main = mc.getMainRenderTarget();
		// flush what earlier entities buffered, that belongs on the screen
		mc.renderBuffers().bufferSource().endBatch();
		EntityGlows.flush();
		target = sized(target, main);
		target.clear(Minecraft.ON_OSX);
		target.copyDepthFrom(main);
		target.bindWrite(false);
		drawing = true;
		closest = 9;
		return Minecraft.useShaderTransparency() ? type -> buffers.getBuffer(ownTarget(type)) : buffers;
	}

	// fabulous sends these to the item entity target, swap in the ones it uses otherwise
	private static RenderType ownTarget(RenderType type) {
		if (type == Sheets.translucentItemSheet()) return Sheets.translucentCullBlockSheet();
		return type == RenderType.glintTranslucent() ? RenderType.glint() : type;
	}

	private static TextureTarget sized(@Nullable TextureTarget existing, RenderTarget main) {
		if (existing == null) {
			existing = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
			existing.setClearColor(0, 0, 0, 0);
			// depth blits need the same format on both ends
			if (main.isStencilEnabled()) existing.enableStencil();
		} else if (existing.width != main.width || existing.height != main.height) {
			existing.resize(main.width, main.height, Minecraft.ON_OSX);
		}
		return existing;
	}

	public static void end() {
		Minecraft mc = Minecraft.getInstance();
		mc.renderBuffers().bufferSource().endBatch();
		// the body depth is only in this target, its glows can't wait
		EntityGlows.flush();
		mc.getMainRenderTarget().bindWrite(false);
		drawing = false;
		drawn = true;
	}

	public static void endHands() {
		end();
		composite();
	}

	// call after all entities and before translucents, those draw over the body
	public static void composite() {
		if (!drawn) return;
		RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
		opaque = sized(opaque, main);
		opaque.copyDepthFrom(main);
		main.bindWrite(false);
		RenderSystem.enableDepthTest();
		RenderSystem.depthFunc(GL11.GL_LEQUAL);
		RenderSystem.depthMask(!on());
		draw(shader);
		RenderSystem.depthMask(true);
	}

	public static void cover() {
		if (!drawn) return;
		Minecraft mc = Minecraft.getInstance();
		RenderTarget main = mc.getMainRenderTarget();
		LevelRenderer level = mc.levelRenderer;
		RenderTarget[] layers = {level.getTranslucentTarget(), level.getItemEntityTarget(), level.getParticlesTarget(),
			level.getWeatherTarget(), level.getCloudsTarget()};
		if (Minecraft.useShaderTransparency()) {
			if (translucent != null) translucent.destroyBuffers();
			translucent = null;
		} else {
			translucent = sized(translucent, main);
			translucent.copyDepthFrom(main);
			Arrays.fill(layers, translucent);
		}
		// destroyBuffers() also unbinds main
		main.bindWrite(false);
		front.setSampler("Opaque", opaque.getDepthTextureId());
		for (int i = 0; i < layers.length; i++) front.setSampler("Layer" + i, layers[i].getDepthTextureId());
		RenderSystem.enableDepthTest();
		RenderSystem.depthFunc(GL11.GL_ALWAYS);
		RenderSystem.depthMask(true);
		draw(front);
		RenderSystem.depthFunc(GL11.GL_LEQUAL);
	}

	// the depth clear before the hands wiped the body, put it back next to them
	public static void stamp() {
		if (!drawn) return;
		RenderSystem.enableDepthTest();
		RenderSystem.depthFunc(GL11.GL_ALWAYS);
		RenderSystem.depthMask(true);
		RenderSystem.colorMask(false, false, false, false);
		draw(shader);
		RenderSystem.colorMask(true, true, true, true);
		RenderSystem.depthFunc(GL11.GL_LEQUAL);
		RenderSystem.disableDepthTest();
	}

	private static void draw(ShaderInstance program) {
		float near = 1 - Mth.clamp((closest - NEAR) / (FAR - NEAR), 0, 1);
		float body = FirstPerson.punchy() && FirstPerson.on() ? FirstPerson.moveWeight(Minecraft.getInstance().player) : FirstPerson.bodyWeight();
		float strength = near * near * (3 - 2 * near) * Math.min(1, body + FirstPerson.handsWeight());
		program.setSampler("Color", target.getColorTextureId());
		program.setSampler("Depth", target.getDepthTextureId());
		float opacity = UCMClientConfig.SEE_THROUGH.get() ? UCMClientConfig.SEE_THROUGH_OPACITY.get().floatValue() : 1;
		program.safeGetUniform("Alpha").set(Mth.lerp(strength, 1, opacity));
		RenderSystem.setShader(() -> program);
		RenderSystem.enableBlend();
		// the target colors are premultiplied
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
		quad.addVertex(-1, -1, 0);
		quad.addVertex(1, -1, 0);
		quad.addVertex(1, 1, 0);
		quad.addVertex(-1, 1, 0);
		BufferUploader.drawWithShader(quad.buildOrThrow());
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableBlend();
	}

	public static void arms(PoseStack pose, ArmedModel model) {
		if (!drawing) return;
		for (HumanoidArm side : HumanoidArm.values()) {
			if (!FirstPerson.punchy() && !FirstPerson.showsArm(side)) continue;
			pose.pushPose();
			model.translateToHand(side, pose);
			arm(side, pose);
			pose.popPose();
		}
	}

	// the pose is already at the hand
	public static void arm(HumanoidArm side, PoseStack pose) {
		if (drawing) closest = Math.min(closest, nearest(pose.last().pose(), side == HumanoidArm.RIGHT ? RIGHT_ARM : LEFT_ARM));
	}

	public static void item(LivingEntity holder, ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose) {
		if (!drawing) return;
		BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(stack, holder.level(), holder, holder.getId() + context.ordinal());
		pose.pushPose();
		model = model.applyTransform(context, pose, left);
		pose.translate(-0.5F, -0.5F, -0.5F);
		closest = Math.min(closest, nearest(pose.last().pose(), SHAPES.computeIfAbsent(model, SeeThrough::shape)));
		pose.popPose();
	}

	private static float nearest(Matrix4f pose, float[][] quads) {
		float nearest = 9;
		Matrix4f clip = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(pose);
		float aspect = (float) Minecraft.getInstance().getWindow().getWidth() / Minecraft.getInstance().getWindow().getHeight();
		float[] x = new float[8], y = new float[8];
		Vector4f[] corners = {new Vector4f(), new Vector4f(), new Vector4f(), new Vector4f()};
		Vector4f cut = new Vector4f();
		for (float[] quad : quads) {
			for (int i = 0; i < 4; i++) clip.transform(corners[i].set(quad[i * 3], quad[i * 3 + 1], quad[i * 3 + 2], 1));
			int n = 0;
			for (int i = 0; i < 4; i++) {
				Vector4f a = corners[i], b = corners[(i + 1) % 4];
				if (a.w >= 0.01F) {
					x[n] = a.x / a.w * aspect;
					y[n++] = a.y / a.w;
				}
				if (a.w >= 0.01F != b.w >= 0.01F) {
					a.lerp(b, (0.01F - a.w) / (b.w - a.w), cut);
					x[n] = cut.x / cut.w * aspect;
					y[n++] = cut.y / cut.w;
				}
			}
			if (n < 3) continue;
			int turns = 0;
			for (int i = 0; i < n; i++) {
				int j = (i + 1) % n;
				float dx = x[j] - x[i], dy = y[j] - y[i];
				float cross = dy * x[i] - dx * y[i];
				turns |= cross > 0 ? 1 : cross < 0 ? 2 : 0;
				float t = Mth.clamp(-(x[i] * dx + y[i] * dy) / Math.max(dx * dx + dy * dy, 1e-9F), 0, 1);
				nearest = Math.min(nearest, Mth.sqrt(Mth.square(x[i] + dx * t) + Mth.square(y[i] + dy * t)));
			}
			if (turns == 1 || turns == 2) return 0;
		}
		return nearest;
	}

	private static float[][] shape(BakedModel model) {
		RandomSource random = RandomSource.create(42);
		List<BakedQuad> quads = new ArrayList<>(model.getQuads(null, null, random));
		for (Direction side : Direction.values()) quads.addAll(model.getQuads(null, side, random));
		List<float[]> found = new ArrayList<>();
		for (BakedQuad quad : quads) {
			if (!model.isGui3d() && quad.getDirection().getAxis() == Direction.Axis.Z) continue;
			int[] data = quad.getVertices();
			int stride = data.length / 4;
			float[] corners = new float[12];
			for (int i = 0; i < 12; i++) corners[i] = Float.intBitsToFloat(data[i / 3 * stride + i % 3]);
			found.add(corners);
		}
		return found.isEmpty() ? CUBE : found.toArray(float[][]::new);
	}

	private static float[][] box(float x0, float y0, float z0, float x1, float y1, float z1) {
		int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
		float[][] quads = new float[6][12];
		for (int f = 0; f < 6; f++) {
			for (int i = 0; i < 4; i++) {
				int corner = faces[f][i];
				quads[f][i * 3] = (corner & 1) == 0 ? x0 : x1;
				quads[f][i * 3 + 1] = (corner & 2) == 0 ? y0 : y1;
				quads[f][i * 3 + 2] = (corner & 4) == 0 ? z0 : z1;
			}
		}
		return quads;
	}

	public static void free() {
		for (TextureTarget made : new TextureTarget[] {target, opaque, translucent}) {
			if (made != null) made.destroyBuffers();
		}
		target = opaque = translucent = null;
		drawn = false;
	}

	private SeeThrough() {
	}
}
