package dev.emi.emi.platform.forge;

import java.util.List;

import dev.emi.emi.forge.EmiForgePlatform;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;

/** GTOLib 26.7.4 injects advanced fluid details into this instance method. */
public final class EmiAgnosForge {
	public static final EmiAgnosForge INSTANCE = new EmiAgnosForge();

	private EmiAgnosForge() {
	}

	public List<Component> getFluidTooltipAgnos(Fluid fluid, CompoundTag nbt) {
		return List.of(EmiForgePlatform.getFluidName(fluid, nbt));
	}
}
