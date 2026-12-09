package io.github.minelune.chorusfarmfix.plugin;

import java.util.Random;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;

/**
 * 与 Minecraft 1.16 之前 {@code ChorusFlowerBlock.updateTick} 等价的生长逻辑。
 *
 * <p>逐条对应原版 {@code ChorusFlowerBlock#randomTick} 的实现：
 * 向上生长一格的判定是确定性的（只要下方是末地石类的支撑、上方两格为空），
 * 分支与枯死部分才带随机。
 */
final class ChorusGrowth {

	private static final BlockFace[] HORIZONTAL = {
			BlockFace.NORTH, BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST
	};
	private static final BlockFace[] ALL_FACES = {
			BlockFace.DOWN, BlockFace.UP, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST
	};
	private static final int MAX_AGE = 5;

	private ChorusGrowth() {
	}

	/**
	 * 对应原版 {@code ChorusFlowerBlock#canSurvive}。
	 */
	static boolean canSurvive(Block flower) {
		Block below = flower.getRelative(BlockFace.DOWN);
		Material belowType = below.getType();
		if (belowType == Material.CHORUS_PLANT || supportsChorusFlower(belowType)) {
			return true;
		}
		if (!isAir(belowType)) {
			return false;
		}
		boolean onePlantNeighbour = false;
		for (BlockFace face : HORIZONTAL) {
			Material neighbour = flower.getRelative(face).getType();
			if (neighbour == Material.CHORUS_PLANT) {
				if (onePlantNeighbour) {
					return false;
				}
				onePlantNeighbour = true;
			} else if (!isAir(neighbour)) {
				return false;
			}
		}
		return onePlantNeighbour;
	}

	/**
	 * 一次生长尝试，对应 1.16 之前计划刻里的那段逻辑。
	 */
	static void grow(Block flower, Random random) {
		Block above = flower.getRelative(BlockFace.UP);
		if (!isAir(above.getType())) {
			return;
		}
		if (!(flower.getBlockData() instanceof Ageable)) {
			return;
		}
		int age = ((Ageable) flower.getBlockData()).getAge();
		if (age >= MAX_AGE) {
			return;
		}

		boolean growUpwards = false;
		boolean pillarOnSupportBlock = false;
		Block below = flower.getRelative(BlockFace.DOWN);
		Material belowType = below.getType();

		if (supportsChorusFlower(belowType)) {
			growUpwards = true;
		} else if (belowType == Material.CHORUS_PLANT) {
			int height = 1;
			for (int i = 0; i < 4; i++) {
				Block probe = flower.getRelative(0, -(height + 1), 0);
				if (probe.getType() != Material.CHORUS_PLANT) {
					if (supportsChorusFlower(probe.getType())) {
						pillarOnSupportBlock = true;
					}
					break;
				}
				height++;
			}
			if (height < 2 || height <= random.nextInt(pillarOnSupportBlock ? 5 : 4)) {
				growUpwards = true;
			}
		} else if (isAir(belowType)) {
			growUpwards = true;
		}

		if (growUpwards && allNeighboursEmpty(above, null) && isAir(above.getRelative(BlockFace.UP).getType())) {
			turnIntoPlant(flower);
			placeGrownFlower(above, age);
			connectUpwards(flower);
		} else if (age < 4) {
			int attempts = random.nextInt(4);
			if (pillarOnSupportBlock) {
				attempts++;
			}
			boolean branched = false;
			for (int i = 0; i < attempts; i++) {
				BlockFace direction = HORIZONTAL[random.nextInt(HORIZONTAL.length)];
				Block target = flower.getRelative(direction);
				if (isAir(target.getType())
						&& isAir(target.getRelative(BlockFace.DOWN).getType())
						&& allNeighboursEmpty(target, direction.getOppositeFace())) {
					placeGrownFlower(target, age + 1);
					branched = true;
				}
			}
			if (branched) {
				turnIntoPlant(flower);
			} else {
				placeDeadFlower(flower);
			}
		} else {
			placeDeadFlower(flower);
		}
	}

	private static void placeGrownFlower(Block target, int age) {
		BlockData data = Material.CHORUS_FLOWER.createBlockData();
		if (data instanceof Ageable) {
			((Ageable) data).setAge(Math.min(age, ((Ageable) data).getMaximumAge()));
		}
		target.setBlockData(data, true);
		playSound(target, Sound.BLOCK_CHORUS_FLOWER_GROW);
	}

	private static void placeDeadFlower(Block target) {
		BlockData data = Material.CHORUS_FLOWER.createBlockData();
		if (data instanceof Ageable) {
			((Ageable) data).setAge(((Ageable) data).getMaximumAge());
		}
		target.setBlockData(data, true);
		playSound(target, Sound.BLOCK_CHORUS_FLOWER_DEATH);
	}

	/**
	 * 把当前花朵所在方块替换成紫颂植物，并按邻居情况连好六个方向。
	 */
	private static void turnIntoPlant(Block flower) {
		BlockData data = Material.CHORUS_PLANT.createBlockData();
		if (data instanceof MultipleFacing) {
			MultipleFacing plant = (MultipleFacing) data;
			for (BlockFace face : ALL_FACES) {
				Material neighbour = flower.getRelative(face).getType();
				boolean connect;
				if (face == BlockFace.DOWN) {
					connect = neighbour == Material.CHORUS_PLANT || supportsChorusFlower(neighbour);
				} else {
					connect = neighbour == Material.CHORUS_PLANT || neighbour == Material.CHORUS_FLOWER;
				}
				plant.setFace(face, connect);
			}
		}
		flower.setBlockData(data, true);
	}

	/**
	 * 新花朵放下后，把紫颂植物的 UP 连接补上（原版由邻居形状更新完成，这里做一次兜底）。
	 */
	private static void connectUpwards(Block plant) {
		BlockData data = plant.getBlockData();
		if (!(data instanceof MultipleFacing)) {
			return;
		}
		MultipleFacing facing = (MultipleFacing) data;
		if (facing.getAllowedFaces().contains(BlockFace.UP) && !facing.hasFace(BlockFace.UP)) {
			facing.setFace(BlockFace.UP, true);
			plant.setBlockData(facing, false);
		}
	}

	private static void playSound(Block block, Sound sound) {
		Location location = block.getLocation().add(0.5, 0.5, 0.5);
		block.getWorld().playSound(location, sound, 1.0F, 1.0F);
	}

	private static boolean allNeighboursEmpty(Block block, BlockFace ignore) {
		for (BlockFace face : HORIZONTAL) {
			if (face != ignore && !isAir(block.getRelative(face).getType())) {
				return false;
			}
		}
		return true;
	}

	private static boolean isAir(Material material) {
		return material == Material.AIR || material == Material.CAVE_AIR || material == Material.VOID_AIR;
	}

	/**
	 * 对应原版 {@code BlockTags.SUPPORTS_CHORUS_FLOWER}（原版只有末地石）。
	 */
	private static boolean supportsChorusFlower(Material material) {
		return material == Material.END_STONE;
	}
}
