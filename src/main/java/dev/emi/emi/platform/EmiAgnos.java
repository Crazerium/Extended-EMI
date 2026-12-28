package dev.emi.emi.platform;

import java.util.List;

import dev.emi.emi.forge.EmiForgePlatform;
import dev.emi.emi.registry.EmiPluginContainer;

/** GTOLib 26.7.4 replaces this entry point to discover plugins through its event. */
public final class EmiAgnos {
	private EmiAgnos() {
	}

	public static List<EmiPluginContainer> getPlugins() {
		return EmiForgePlatform.discoverPlugins();
	}
}
