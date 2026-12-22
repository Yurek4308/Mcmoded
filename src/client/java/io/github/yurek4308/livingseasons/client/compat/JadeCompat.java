package io.github.yurek4308.livingseasons.client.compat;

import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/** Temperature and the like under the crosshair, when Jade is installed. Never loaded without it. */
@WailaPlugin
public final class JadeCompat implements IWailaPlugin {
	private static final ResourceLocation BLOCKS = LivingSeasons.id("temperature");
	private static final ResourceLocation ENTITIES = LivingSeasons.id("temperature_around");

	@Override
	public void registerClient(IWailaClientRegistration registration) {
		registration.registerBlockComponent(new IBlockComponentProvider() {
			@Override
			public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
				for (Component line : Looking.aboutBlock(accessor.getLevel(), accessor.getPosition(), accessor.getBlockState())) {
					tooltip.add(line);
				}
			}

			@Override
			public ResourceLocation getUid() {
				return BLOCKS;
			}
		}, Block.class);
		registration.registerEntityComponent(new IEntityComponentProvider() {
			@Override
			public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
				for (Component line : Looking.aboutEntity(accessor.getEntity())) {
					tooltip.add(line);
				}
			}

			@Override
			public ResourceLocation getUid() {
				return ENTITIES;
			}
		}, Entity.class);
	}
}
