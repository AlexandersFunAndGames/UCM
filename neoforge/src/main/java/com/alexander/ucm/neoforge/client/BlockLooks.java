package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.WorldShapes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

// the world looks made out of the surface's own blocks
final class BlockLooks {
	// the blocks behind the surface that the game draws as models
	private static List<WorldShapes.Picked> pick(WorldShapes.Surface surface, Direction face, float radius, int cap, Predicate<BlockPos> takes) {
		if (!onBlockEdge(surface, face)) return List.of();
		ClientLevel level = Minecraft.getInstance().level;
		return WorldShapes.blocks(surface.point(), face, radius, cap,
			pos -> level.getBlockState(pos).getRenderShape() == RenderShape.MODEL && takes.test(pos));
	}

	// a slab or path top sits between blocks, nothing there has a face on it
	static boolean onBlockEdge(WorldShapes.Surface surface, Direction face) {
		double plane = surface.point().get(face.getAxis());
		return Math.abs(plane - Math.rint(plane)) <= 0.01;
	}

	// plants and snow don't hold the block under them down
	private static boolean passable(ClientLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
	}

	// a full face there with nothing over it
	static boolean bare(ClientLevel level, BlockPos pos, Direction face) {
		BlockPos front = pos.relative(face);
		return Block.isFaceFull(level.getBlockState(pos).getCollisionShape(level, pos), face)
			&& !Block.isFaceFull(level.getBlockState(front).getCollisionShape(level, front), face.getOpposite());
	}

	static final class Cracked extends WorldEffects.Shown {
		// the client drops a crack that isn't sent again for 400 ticks
		private static final int REFRESH = 200;
		// counts down from the top, entity ids count up from 0 and the server's cracks use the negative ones
		private static int nextBreaker = Integer.MAX_VALUE;
		private final List<WorldShapes.Picked> blocks;
		private final int[] stages;
		private final int breaker;
		private int applied;

		Cracked(EffectFile.World layer, boolean held, int age, WorldShapes.Surface surface) {
			super(layer, held, age);
			ClientLevel level = Minecraft.getInstance().level;
			Direction face = Direction.getNearest(surface.normal().x, surface.normal().y, surface.normal().z);
			blocks = pick(surface, face, layer.radius(), WorldShapes.MAX_CRACKS, pos -> bare(level, pos, face));
			stages = new int[blocks.size()];
			Arrays.fill(stages, -1);
			breaker = nextBreaker;
			nextBreaker -= blocks.size();
		}

		@Override
		void apply() {
			// the game draws these, so they come off the blocks when far
			float strength = hidden(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) ? 0 : current();
			boolean again = ++applied % REFRESH == 0;
			for (int i = 0; i < stages.length; i++) {
				int stage = strength > 0 ? WorldShapes.crackStage(blocks.get(i).distance(), layer.radius(), strength) : -1;
				if (stage != stages[i] || again) send(i, stage);
			}
		}

		@Override
		void remove() {
			for (int i = 0; i < stages.length; i++) {
				if (stages[i] >= 0) send(i, -1);
			}
		}

		private void send(int i, int stage) {
			stages[i] = stage;
			Minecraft.getInstance().levelRenderer.destroyBlockProgress(breaker - i, blocks.get(i).pos(), stage);
		}
	}

	static final class Debris extends WorldEffects.Shown {
		private final List<Hopping> blocks;

		Debris(EffectFile.World layer, boolean held, int age, WorldShapes.Surface surface) {
			super(layer, held, age);
			ClientLevel level = Minecraft.getInstance().level;
			// only things lying on the ground can jump
			blocks = surface.normal().y <= 0.999 * surface.normal().length() ? List.of()
				: pick(surface, Direction.UP, layer.radius(), WorldShapes.MAX_HOPS,
					pos -> level.getBlockState(pos).isCollisionShapeFullBlock(level, pos) && passable(level, pos.above()))
					.stream().map(picked -> new Hopping(picked.pos(), level.getBlockState(picked.pos()), picked.distance())).toList();
		}

		// the last hop can end after the fade times are over
		@Override
		boolean over() {
			return seconds() > Math.min(layer.length(), stoppedSeconds()) + WorldShapes.HOP + 0.05F;
		}

		@Override
		void draw(Vec3 camera, MultiBufferSource.BufferSource buffers) {
			ClientLevel level = Minecraft.getInstance().level;
			float age = seconds(), height = strength() * layer.height(), stopped = stoppedSeconds();
			PoseStack pose = new PoseStack();
			for (Hopping block : blocks) {
				float lift = WorldShapes.hop(age, block.distance, layer.radius(), layer.length(), height);
				BlockPos pos = block.pos;
				// broken or changed since, or the wave only got there after the stop
				if (lift <= 0 || level.getBlockState(pos) != block.state || layer.length() * block.distance / layer.radius() > stopped) continue;
				pose.pushPose();
				pose.translate(pos.getX() - camera.x, pos.getY() + lift - camera.y, pos.getZ() - camera.z);
				copy(level, block, pose, buffers);
				pose.popPose();
			}
		}

		private void copy(ClientLevel level, Hopping block, PoseStack pose, MultiBufferSource buffers) {
			BlockRenderDispatcher renderer = Minecraft.getInstance().getBlockRenderer();
			BlockState state = block.state;
			BakedModel model = renderer.getBlockModel(state);
			long seed = state.getSeed(block.pos);
			ModelData data = model.getModelData(level, block.pos, state, level.getModelData(block.pos));
			for (RenderType type : model.getRenderTypes(state, RandomSource.create(seed), data)) {
				VertexConsumer buffer = buffers.getBuffer(RenderTypeHelper.getMovingBlockRenderType(type));
				if (layer.glow()) {
					int color = Minecraft.getInstance().getBlockColors().getColor(state, level, block.pos, 0);
					renderer.getModelRenderer().renderModel(pose.last(), buffer, state, model, FastColor.ARGB32.red(color) / 255F,
						FastColor.ARGB32.green(color) / 255F, FastColor.ARGB32.blue(color) / 255F, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
						data, type);
				} else {
					// lit as if it stood one up, its real neighbors would make the sides black
					renderer.getModelRenderer().tesselateBlock(level, model, state, block.pos.above(), pose, buffer, false, RandomSource.create(), seed,
						OverlayTexture.NO_OVERLAY, data, type);
				}
			}
		}

		private record Hopping(BlockPos pos, BlockState state, double distance) {
		}
	}

	private BlockLooks() {
	}
}
