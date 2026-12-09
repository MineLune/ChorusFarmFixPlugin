package io.github.minelune.chorusfarmfix.plugin;

import org.bukkit.plugin.java.JavaPlugin;

/**
 * ChorusFarmFixPlugin by MineLune
 *
 * <p>服务端版 <b>ChorusFarmFix</b>：还原 MC-113809 中紫颂花的部分
 * （Minecraft 20w12a / 1.16 修复的 0-tick 瞬长）。
 *
 * <p>原理：原版在紫颂花失去支撑时，会给它排定一个 1 tick 的计划刻；
 * 1.16 起该计划刻只会“检查支撑、没有支撑就破坏”。本插件在检测到紫颂花失去支撑的那一刻
 * 自己排一个下一 tick 的任务：如果那时支撑又被放回来了（0-tick 替换），就按旧版逻辑让它生长。
 */
public final class ChorusFarmFixPlugin extends JavaPlugin {

	@Override
	public void onEnable() {
		getServer().getPluginManager().registerEvents(new ChorusPhysicsListener(this), this);
		getLogger().info("ChorusFarmFixPlugin by MineLune 已启用：还原 MC-113809 的 0-tick 紫颂花瞬长效果。");
	}
}
