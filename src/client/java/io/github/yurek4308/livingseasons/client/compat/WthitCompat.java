package io.github.yurek4308.livingseasons.client.compat;

import mcp.mobius.waila.api.IBlockAccessor;
import mcp.mobius.waila.api.IBlockComponentProvider;
import mcp.mobius.waila.api.IEntityAccessor;
import mcp.mobius.waila.api.IEntityComponentProvider;
import mcp.mobius.waila.api.IPluginConfig;
import mcp.mobius.waila.api.IRegistrar;
import mcp.mobius.waila.api.ITooltip;
import mcp.mobius.waila.api.IWailaPlugin;
import mcp.mobius.waila.api.TooltipPosition;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;

/** The same for WTHIT. Never loaded without it. */
public final class WthitCompat implements IWailaPlugin {
	@Override
	public void register(IRegistrar registrar) {
		registrar.addComponent(new IBlockComponentProvider() {
			@Override
			public void appendBody(ITooltip tooltip, IBlockAccessor accessor, IPluginConfig config) {
				for (Component line : Looking.aboutBlock(accessor.getWorld(), accessor.getPosition(), accessor.getBlockState())) {
					tooltip.addLine(line);
				}
			}
		}, TooltipPosition.BODY, Block.class);
		registrar.addComponent(new IEntityComponentProvider() {
			@Override
			public void appendBody(ITooltip tooltip, IEntityAccessor accessor, IPluginConfig config) {
				for (Component line : Looking.aboutEntity(accessor.getEntity())) {
					tooltip.addLine(line);
				}
			}
		}, TooltipPosition.BODY, Entity.class);
	}
}
