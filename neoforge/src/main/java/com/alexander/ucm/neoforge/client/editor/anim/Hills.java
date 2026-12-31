package com.alexander.ucm.neoforge.client.editor.anim;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

// a meadow with hills and mountains around it, all of it stays where it is when the camera moves
final class Hills {
	private static final int ZENITH = 0xFF6C9BF0, HORIZON = 0xFFC0D8FF, GRASS = 0xFF91BD59, LEAVES = 0xFF6FA63A;
	// grass_block_top with the tint, what the textured grass looks like from far away
	private static final int PLAIN = 0xFF54702F;
	private static final int PATCH = 96, FADE = 56, FLAT_TO = 26, VALLEY = 104, EDGE = 208, RINGS = 16, AROUND = 32;
	private static final float SKY = 60, FAR = 400, CLEAR = 24, PALE = 300;
	private static final RenderType GROUND = textured("ucm_hills_ground", RenderStateShard.RENDERTYPE_TRANSLUCENT_SHADER,
		RenderStateShard.NO_CULL, RenderStateShard.NO_DEPTH_TEST, RenderStateShard.COLOR_WRITE);
	private static final RenderType BLOCKS = textured("ucm_hills", RenderStateShard.RENDERTYPE_CUTOUT_MIPPED_SHADER,
		RenderStateShard.CULL, RenderStateShard.LEQUAL_DEPTH_TEST, RenderStateShard.COLOR_DEPTH_WRITE);
	private static final int[][] WAYS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
	// random phases for the ridge lines, same ones every time
	private static final float[] PHASES = new float[12];
	@Nullable
	private static VertexBuffer ground, blocks;
	// a resource reload stitches new sprites and moves the old ones
	@Nullable
	private static TextureAtlasSprite built;

	static {
		RandomSource random = RandomSource.create(7);
		for (int i = 0; i < PHASES.length; i++) PHASES[i] = random.nextFloat() * Mth.TWO_PI;
	}

	static void draw(Vector3f eye, MultiBufferSource.BufferSource buffers) {
		Function<ResourceLocation, TextureAtlasSprite> atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
		if (atlas.apply(block("grass_block_top")) != built) build(atlas);
		Backdrop.sky(eye, SKY, ZENITH, HORIZON, buffers.getBuffer(Backdrop.FLAT));
		buffers.endBatch(Backdrop.FLAT);
		float wasStart = RenderSystem.getShaderFogStart(), wasEnd = RenderSystem.getShaderFogEnd();
		float[] was = RenderSystem.getShaderFogColor().clone();
		FogShape shape = RenderSystem.getShaderFogShape();
		RenderSystem.setShaderFogStart(CLEAR);
		RenderSystem.setShaderFogEnd(PALE);
		RenderSystem.setShaderFogShape(FogShape.SPHERE);
		RenderSystem.setShaderFogColor(FastColor.ARGB32.red(HORIZON) / 255F, FastColor.ARGB32.green(HORIZON) / 255F, FastColor.ARGB32.blue(HORIZON) / 255F);
		plain(eye, buffers.getBuffer(Backdrop.FLOOR));
		buffers.endBatch(Backdrop.FLOOR);
		draw(ground, GROUND, eye);
		draw(blocks, BLOCKS, eye);
		RenderSystem.setShaderFogStart(wasStart);
		RenderSystem.setShaderFogEnd(wasEnd);
		RenderSystem.setShaderFogShape(shape);
		RenderSystem.setShaderFogColor(was[0], was[1], was[2], was[3]);
		// the preview is always in front, also of a hill the camera is behind
		RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
	}

	// flat green under everything, with the same haze the shader gives the blocks
	private static void plain(Vector3f eye, VertexConsumer quads) {
		for (int ring = 0; ring < RINGS; ring++) {
			float near = FAR * ring / RINGS, far = FAR * (ring + 1) / RINGS;
			int from = hazy(near, eye.y), to = hazy(far, eye.y);
			for (int i = 0; i < AROUND; i++) {
				float left = i * Mth.TWO_PI / AROUND, right = (i + 1) * Mth.TWO_PI / AROUND;
				quads.addVertex(eye.x + near * Mth.cos(left), 0, eye.z + near * Mth.sin(left)).setColor(from);
				quads.addVertex(eye.x + far * Mth.cos(left), 0, eye.z + far * Mth.sin(left)).setColor(to);
				quads.addVertex(eye.x + far * Mth.cos(right), 0, eye.z + far * Mth.sin(right)).setColor(to);
				quads.addVertex(eye.x + near * Mth.cos(right), 0, eye.z + near * Mth.sin(right)).setColor(from);
			}
		}
	}

	private static int hazy(float far, float up) {
		float along = Mth.clamp((Mth.sqrt(far * far + up * up) - CLEAR) / (PALE - CLEAR), 0, 1);
		return FastColor.ARGB32.lerp(along * along * (3 - 2 * along), PLAIN, HORIZON);
	}

	private static void draw(VertexBuffer mesh, RenderType type, Vector3f eye) {
		type.setupRenderState();
		mesh.bind();
		// these shaders measure the haze from the offset, so that has to be the camera
		Uniform offset = RenderSystem.getShader().CHUNK_OFFSET;
		offset.set(-eye.x, -eye.y, -eye.z);
		mesh.drawWithShader(new Matrix4f(RenderSystem.getModelViewMatrix()).translate(eye), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
		offset.set(0F, 0F, 0F);
		VertexBuffer.unbind();
		type.clearRenderState();
	}

	private static RenderType textured(String name, RenderStateShard.ShaderStateShard shader, RenderStateShard.CullStateShard cull,
			RenderStateShard.DepthTestStateShard depth, RenderStateShard.WriteMaskStateShard write) {
		return RenderType.create(name, DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 1536,
			RenderType.CompositeState.builder()
				.setShaderState(shader)
				.setLightmapState(RenderStateShard.LIGHTMAP)
				.setTextureState(new RenderStateShard.TextureStateShard(InventoryMenu.BLOCK_ATLAS, false, true))
				.setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
				// a hill must not hide everything once the camera is in it
				.setCullState(cull)
				.setDepthTestState(depth)
				.setWriteMaskState(write)
				.createCompositeState(false));
	}

	private static ResourceLocation block(String name) {
		return ResourceLocation.withDefaultNamespace("block/" + name);
	}

	private static void build(Function<ResourceLocation, TextureAtlasSprite> atlas) {
		built = atlas.apply(block("grass_block_top"));
		if (ground != null) {
			ground.close();
			blocks.close();
		}
		try (ByteBufferBuilder flat = new ByteBufferBuilder(1 << 20); ByteBufferBuilder solid = new ByteBufferBuilder(1 << 22)) {
			BufferBuilder grass = new BufferBuilder(flat, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
			for (int x = -PATCH; x < PATCH; x++) {
				for (int z = -PATCH; z < PATCH; z++) {
					if (x * x + z * z >= PATCH * PATCH) continue;
					patch(grass, x, z, 0, 0);
					patch(grass, x, z, 0, 1);
					patch(grass, x, z, 1, 1);
					patch(grass, x, z, 1, 0);
				}
			}
			Mesh mesh = new Mesh(new BufferBuilder(solid, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK));
			range(mesh, atlas);
			trees(mesh, atlas);
			plants(mesh, atlas);
			ground = upload(grass);
			blocks = upload(mesh.blocks);
		}
	}

	private static VertexBuffer upload(BufferBuilder builder) {
		VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
		buffer.bind();
		buffer.upload(builder.buildOrThrow());
		VertexBuffer.unbind();
		return buffer;
	}

	private static void patch(BufferBuilder grass, int x, int z, int u, int v) {
		float far = Mth.sqrt((x + u) * (x + u) + (z + v) * (z + v));
		float solid = Mth.clamp((PATCH - far) / (PATCH - FADE), 0, 1);
		grass.addVertex(x + u, 0, z + v).setUv(u == 0 ? built.getU0() : built.getU1(), v == 0 ? built.getV0() : built.getV1())
			.setColor(FastColor.ARGB32.color((int) (255 * solid), GRASS)).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
	}

	private static void range(Mesh mesh, Function<ResourceLocation, TextureAtlasSprite> atlas) {
		TextureAtlasSprite top = built, side = atlas.apply(block("grass_block_side")),
			overlay = atlas.apply(block("grass_block_side_overlay")), dirt = atlas.apply(block("dirt"));
		for (int x = -VALLEY; x < VALLEY; x++) {
			for (int z = -VALLEY; z < VALLEY; z++) column(mesh, top, side, overlay, dirt, x, z, 1);
		}
		// the mountains are far away, bigger blocks do
		for (int x = -EDGE; x < EDGE; x += 2) {
			for (int z = -EDGE; z < EDGE; z += 2) column(mesh, top, side, overlay, dirt, x, z, 2);
		}
	}

	private static void column(Mesh mesh, TextureAtlasSprite top, TextureAtlasSprite side, TextureAtlasSprite overlay, TextureAtlasSprite dirt,
			int x, int z, int size) {
		int high = height(x, z, size);
		if (high == 0) return;
		mesh.size = size;
		mesh.top(top, x, high, z, GRASS);
		for (int[] way : WAYS) {
			for (int y = height(x + way[0] * size, z + way[1] * size, size); y < high; y += size) {
				boolean last = y == high - size;
				mesh.side(last ? side : dirt, x, y, z, way, -1);
				if (last) mesh.side(overlay, x, y, z, way, GRASS);
			}
		}
		mesh.size = 1;
	}

	private static int height(int x, int z, int size) {
		float middle = x + size / 2F, deep = z + size / 2F;
		float far = Mth.sqrt(middle * middle + deep * deep);
		if (size == 1 ? far < FLAT_TO || far >= VALLEY : far < VALLEY || far >= EDGE) return 0;
		float angle = (float) Mth.atan2(deep, middle);
		float bumps = 0.25F * Mth.sin(middle * 0.13F + PHASES[3]) * Mth.sin(deep * 0.11F + PHASES[7]);
		float high = size == 1 ? Math.max(ridge(far, angle, bumps, 0, 46, 16, -4, 8), ridge(far, angle, bumps, 4, 78, 20, -3, 16))
			: ridge(far, angle, bumps, 8, 158, 44, 14, 62);
		return Math.max(0, Math.round(high / size) * size);
	}

	private static float ridge(float far, float angle, float bumps, int phase, float at, float half, float low, float high) {
		float off = (far - at - 4 * Mth.sin(3 * angle + PHASES[phase])) / half;
		if (Math.abs(off) >= 1) return 0;
		float wave = 0.5F + bumps + 0.3F * Mth.sin(3 * angle + PHASES[phase + 1]) + 0.2F * Mth.sin(7 * angle + PHASES[phase + 2])
			+ 0.08F * Mth.sin(17 * angle + PHASES[phase + 3]);
		return Mth.lerp(wave, low, high) * (1 - off * off);
	}

	private static void trees(Mesh mesh, Function<ResourceLocation, TextureAtlasSprite> atlas) {
		TextureAtlasSprite bark = atlas.apply(block("oak_log")), leaves = atlas.apply(block("oak_leaves"));
		RandomSource random = RandomSource.create(11);
		for (int i = 0; i < 230; i++) {
			float angle = random.nextFloat() * Mth.TWO_PI, far = 28 + random.nextFloat() * 64;
			int x = Mth.floor(far * Mth.cos(angle)), z = Mth.floor(far * Mth.sin(angle));
			int foot = height(x, z, 1), trunk = 3 + random.nextInt(2);
			for (int y = foot; y < foot + trunk; y++) {
				for (int[] way : WAYS) mesh.side(bark, x, y, z, way, -1);
			}
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					for (int dy = -1; dy <= 2; dy++) {
						if (!leafy(dx, dy, dz)) continue;
						int leafX = x + dx, leafY = foot + trunk + dy, leafZ = z + dz;
						if (!leafy(dx, dy + 1, dz)) mesh.top(leaves, leafX, leafY + 1, leafZ, LEAVES);
						if (!leafy(dx, dy - 1, dz)) mesh.bottom(leaves, leafX, leafY, leafZ, LEAVES);
						for (int[] way : WAYS) {
							if (!leafy(dx + way[0], dy, dz + way[1])) mesh.side(leaves, leafX, leafY, leafZ, way, LEAVES);
						}
					}
				}
			}
		}
	}

	// the crown of a small oak, 0 is the block on top of the trunk
	private static boolean leafy(int x, int y, int z) {
		if (y < -1 || y > 2) return false;
		int wide = y <= 0 ? 2 : 1, farX = Math.abs(x), farZ = Math.abs(z);
		if (farX > wide || farZ > wide) return false;
		return farX != wide || farZ != wide || wide == 1 && y != 2;
	}

	// close things move past each other the most when the camera turns
	private static void plants(Mesh mesh, Function<ResourceLocation, TextureAtlasSprite> atlas) {
		TextureAtlasSprite grass = atlas.apply(block("short_grass"));
		List<TextureAtlasSprite> flowers = Stream.of("poppy", "dandelion", "cornflower", "oxeye_daisy").map(Hills::block).map(atlas).toList();
		RandomSource random = RandomSource.create(23);
		for (int i = 0; i < 420; i++) {
			float angle = random.nextFloat() * Mth.TWO_PI, far = 4 + random.nextFloat() * 50;
			int x = Mth.floor(far * Mth.cos(angle)), z = Mth.floor(far * Mth.sin(angle));
			boolean flower = random.nextInt(6) == 0;
			mesh.cross(flower ? flowers.get(random.nextInt(flowers.size())) : grass, x, height(x, z, 1), z, flower ? -1 : GRASS);
		}
	}

	private static final class Mesh {
		private final BufferBuilder blocks;
		private int size = 1;

		private Mesh(BufferBuilder blocks) {
			this.blocks = blocks;
		}

		private void top(TextureAtlasSprite sprite, int x, int y, int z, int tint) {
			vertex(sprite, x, y, z, 0, 0, tint);
			vertex(sprite, x, y, z + size, 0, 1, tint);
			vertex(sprite, x + size, y, z + size, 1, 1, tint);
			vertex(sprite, x + size, y, z, 1, 0, tint);
		}

		private void bottom(TextureAtlasSprite sprite, int x, int y, int z, int tint) {
			int color = shaded(tint, 0.5F);
			vertex(sprite, x, y, z, 0, 0, color);
			vertex(sprite, x + 1, y, z, 1, 0, color);
			vertex(sprite, x + 1, y, z + 1, 1, 1, color);
			vertex(sprite, x, y, z + 1, 0, 1, color);
		}

		// way points out of the face
		private void side(TextureAtlasSprite sprite, int x, int y, int z, int[] way, int tint) {
			int fromX = way[0] > 0 || way[1] < 0 ? x + size : x, toX = way[0] < 0 || way[1] < 0 ? x : x + size;
			int fromZ = way[0] > 0 || way[1] > 0 ? z + size : z, toZ = way[0] > 0 || way[1] < 0 ? z : z + size;
			// shaded like blocks in the world
			quad(sprite, fromX, fromZ, toX, toZ, y, shaded(tint, way[0] == 0 ? 0.8F : 0.65F));
		}

		private void cross(TextureAtlasSprite sprite, int x, int y, int z, int tint) {
			quad(sprite, x, z, x + 1, z + 1, y, tint);
			quad(sprite, x + 1, z + 1, x, z, y, tint);
			quad(sprite, x + 1, z, x, z + 1, y, tint);
			quad(sprite, x, z + 1, x + 1, z, y, tint);
		}

		private void quad(TextureAtlasSprite sprite, int fromX, int fromZ, int toX, int toZ, int y, int color) {
			vertex(sprite, fromX, y + size, fromZ, 0, 0, color);
			vertex(sprite, fromX, y, fromZ, 0, 1, color);
			vertex(sprite, toX, y, toZ, 1, 1, color);
			vertex(sprite, toX, y + size, toZ, 1, 0, color);
		}

		private static int shaded(int tint, float light) {
			return FastColor.ARGB32.color(255, (int) (FastColor.ARGB32.red(tint) * light), (int) (FastColor.ARGB32.green(tint) * light),
				(int) (FastColor.ARGB32.blue(tint) * light));
		}

		private void vertex(TextureAtlasSprite sprite, int x, int y, int z, int u, int v, int color) {
			blocks.addVertex(x, y, z).setUv(u == 0 ? sprite.getU0() : sprite.getU1(), v == 0 ? sprite.getV0() : sprite.getV1()).setColor(color).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
		}
	}

	private Hills() {
	}
}
