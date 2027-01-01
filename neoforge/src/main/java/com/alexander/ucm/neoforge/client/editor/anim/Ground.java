package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.google.common.base.Suppliers;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.utils.data.BlockInfo;
import com.lowdragmc.lowdraglib2.utils.virtuallevel.DummyWorld;
import com.lowdragmc.lowdraglib2.utils.virtuallevel.TrackedDummyWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

final class Ground {
	private static Kind picked = Kind.GRID;

	private enum Kind {
		GRID, PLAIN, GRASS, HERE
	}

	private final AnimationScreen screen;
	private final Scene scene;
	private final Player player = Minecraft.getInstance().player;
	final Selector<Kind> kinds = new Dropdown<>();
	private final TrackedDummyWorld world = new TrackedDummyWorld() {
		{
			asClientWorld = Suppliers.memoize(() -> new PreviewLevel(this));
		}

		@Override
		public Holder<Biome> getBiome(BlockPos pos) {
			return up == Kind.HERE ? player.level().getBiome(player.blockPosition()) : super.getBiome(pos);
		}
	};
	private final DummyWorld flat = new TestLevel(player.level().registryAccess());
	private Map<BlockPos, BlockInfo> copy;
	@Nullable
	private Kind up;
	private Set<BlockPos> shown = Set.of();
	private final Runnable draw;

	Ground(AnimationScreen screen, Scene scene, Runnable draw) {
		this.draw = draw;
		this.screen = screen;
		this.scene = scene;
		scene.syncCompile().createScene(world).setTickWorld(false);
		copy = picked == Kind.HERE ? around() : Map.of();
		kinds.setCandidates(List.of(Kind.values())).setSelected(picked, false);
		kinds.setCandidateUIProvider(k -> new Label().setText("ucm.animator.ground." + (k == null ? picked : k).name().toLowerCase(Locale.ROOT)));
		kinds.setOnValueChanged(kind -> {
			picked = kind;
			if (kind == Kind.HERE) copy = around();
			screen.refreshValues();
		});
		kinds.style(s -> s.tooltips(Component.translatable("ucm.animator.ground.tooltip")));
	}

	void refresh(List<AABB> free, AABB walked, double far) {
		Kind kind = picked == Kind.HERE && copy.isEmpty() ? Kind.PLAIN : picked;
		// ldlib never frees compiled buffers, don't rebuild during drags
		if (kind == Kind.HERE && up == kind && screen.press.isDown()) return;
		Map<BlockPos, BlockInfo> blocks = switch (kind) {
			case GRID -> Map.of();
			case PLAIN -> floor(Mth.floor(walked.minX), Mth.floor(walked.minZ),
				Mth.floor(walked.maxX), Math.max(Mth.floor(far) + 1, Mth.floor(walked.maxZ)), Blocks.SMOOTH_STONE);
			case GRASS -> floor(-8, -8, 7, 24, Blocks.GRASS_BLOCK);
			case HERE -> new HashMap<>(copy);
		};
		blocks.keySet().removeIf(pos -> pos.getY() >= 0 && free.stream().anyMatch(new AABB(pos)::intersects));
		if (kind == up && blocks.keySet().equals(shown)) return;
		// createScene and setRenderedCore move the camera
		Vector3f center = scene.getCenter();
		if (kind != up) {
			scene.useCacheBuffer(kind == Kind.GRASS || kind == Kind.HERE).createScene(world);
			// ldlib skips its own hook when there are no blocks
			scene.getRenderer().setAfterWorldRender(renderer -> draw.run());
		}
		up = kind;
		shown = blocks.keySet();
		world.clear();
		world.addBlocks(blocks);
		scene.setRenderedCore(shown, null, false).setCenter(center);
	}

	// the grid has no blocks, effects still need a floor there
	DummyWorld level() {
		return up == Kind.GRID ? flat : world;
	}

	boolean isGrid() {
		return up == Kind.GRID;
	}

	private static Map<BlockPos, BlockInfo> floor(int left, int back, int right, int far, Block block) {
		return BlockPos.betweenClosedStream(left, -1, back, right, -1, far).collect(Collectors.toMap(BlockPos::immutable, pos -> BlockInfo.fromBlock(block)));
	}

	private Map<BlockPos, BlockInfo> around() {
		Level level = player.level();
		BlockPos.MutableBlockPos feet = BlockPos.containing(player.getX(), player.getY() + 0.1, player.getZ()).mutable();
		if (player.onGround()) feet.set(player.getOnPos().atY(feet.getY()));
		while (feet.getY() > level.getMinBuildHeight() && level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()) {
			feet.move(Direction.DOWN);
		}
		if (feet.getY() == level.getMinBuildHeight()) return Map.of();
		Vec3 corner = new Vec3(Math.round(player.getX()), feet.getY(), Math.round(player.getZ()));
		Direction facing = player.getDirection();
		Rotation back = Rotation.values()[-facing.get2DDataValue() & 3];
		Map<BlockPos, BlockInfo> around = new HashMap<>();
		for (BlockPos pos : BlockPos.betweenClosed(-8, -2, -8, 7, 3, 7)) {
			BlockPos from = BlockPos.containing(corner.add(Vec3.atCenterOf(pos).yRot(-facing.toYRot() * Mth.DEG_TO_RAD)));
			BlockState state = level.getBlockState(from);
			if (!state.isAir()) around.put(pos.immutable(), BlockInfo.fromBlockState(state.rotate(level, from, back)));
		}
		return around;
	}
}
