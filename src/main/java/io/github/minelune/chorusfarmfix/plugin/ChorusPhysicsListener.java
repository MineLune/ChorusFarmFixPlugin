package io.github.minelune.chorusfarmfix.plugin;

import java.util.Random;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPhysicsEvent;

/**
 * 还原 MC-113809（紫颂花部分）。
 *
 * <p>原版 1.16+ 在紫颂花失去支撑时，会通过 {@code updateShape} 给它排定一个 1 tick 的计划刻，
 * 而该计划刻只会“检查支撑，没支撑就破坏”。1.16 之前，这个计划刻还会执行完整生长逻辑，
 * 于是在同一个 tick 内把支撑方块换走又换回（0-tick 装置），紫颂花就会立即长高一格。
 *
 * <p>插件侧的做法：
 * <ol>
 *   <li>用 {@link BlockPhysicsEvent} 捕获“紫颂花此刻失去支撑”的瞬间（等价于原版排定计划刻的时机）；</li>
 *   <li>用下一 tick 的任务代替那个计划刻：若此时支撑已恢复，就按旧版逻辑执行生长。</li>
 * </ol>
 */
public final class ChorusPhysicsListener implements Listener {

	private final ChorusFarmFixPlugin plugin;
	private final Random random = new Random();

	ChorusPhysicsListener(ChorusFarmFixPlugin plugin) {
		this.plugin = plugin;
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBlockPhysics(BlockPhysicsEvent event) {
		Block block = event.getBlock();

		// 情况一：物理更新直接发生在紫颂花本身
		if (block.getType() == Material.CHORUS_FLOWER) {
			scheduleSupportCheck(block);
			return;
		}

		// 情况二：物理更新发生在支撑方块（例如活塞/放置把它换掉），其上方是紫颂花
		Block above = block.getRelative(BlockFace.UP);
		if (above.getType() == Material.CHORUS_FLOWER) {
			scheduleSupportCheck(above);
		}
	}

	/**
	 * 只有在“此刻支撑已经失效”时才排定检查，避免普通邻居更新也让花朵乱长。
	 */
	private void scheduleSupportCheck(Block flower) {
		if (ChorusGrowth.canSurvive(flower)) {
			return;
		}

		final Location location = flower.getLocation();
		plugin.getServer().getScheduler().runTask(plugin, () -> {
			Block current = location.getBlock();
			if (current.getType() != Material.CHORUS_FLOWER) {
				return;
			}
			// 支撑真的被移走了：交给原版计划刻去破坏，插件什么都不做
			if (!ChorusGrowth.canSurvive(current)) {
				return;
			}
			// 支撑在同一个 tick 内被换回来了：按 1.16 之前的计划刻逻辑生长
			ChorusGrowth.grow(current, random);
		});
	}
}
