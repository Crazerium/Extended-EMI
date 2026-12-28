package dev.emi.emi.platform;

/**
 * GTOLib 26.7.4 and Sophisticated Core read onServer through this binary name.
 * Inherit the field so Forge networking and both integrations share one value.
 */
public final class EmiClient extends dev.emi.emi.EmiClient {
	private EmiClient() {
	}
}
