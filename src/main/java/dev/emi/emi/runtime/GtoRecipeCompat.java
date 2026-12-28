package dev.emi.emi.runtime;

import java.lang.invoke.MethodHandles;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import dev.emi.emi.EmiPort;

public final class GtoRecipeCompat {
	private static final long TIMEOUT_MS = 120_000;

	private GtoRecipeCompat() {
	}

	// Only called on EMI's reload worker. GTOCore 0.5.6 publishes this field once, at the end of Data.clientInit().
	static boolean awaitRecipes(BooleanSupplier cancelled) {
		try {
			var field = Class.forName("com.gtocore.common.data.GTORecipes").getField("EMI_RECIPES");
			var recipes = MethodHandles.lookup().unreflectVarHandle(field);
			if (recipes.getVolatile() != null) {
				return true;
			}
			// GTO exposes commonInit failures through getThrowable(). If later client work
			// fails without publishing its set, the timeout still prevents a null bake.
			var failure = Class.forName("com.gtocore.data.Data").getMethod("getThrowable");
			long start = System.nanoTime();
			boolean waiting = false;
			while (recipes.getVolatile() == null) {
				if (cancelled.getAsBoolean()) {
					return false;
				}
				if (failure.invoke(null) instanceof Throwable cause) {
					EmiReloadLog.warn("GTOCore failed to initialize its recipe data", cause);
					return false;
				}
				if (TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) >= TIMEOUT_MS) {
					EmiReloadLog.warn("GTORecipes.EMI_RECIPES is still null after " + TIMEOUT_MS
						+ "ms. Check earlier GTOCore errors during Data.clientInit().");
					return false;
				}
				if (!waiting) {
					EmiReloadManager.step(EmiPort.translatable("emi.reloading.gto_recipes"), TIMEOUT_MS);
					waiting = true;
				}
				Thread.sleep(100);
			}
			EmiLog.info("GTOCore recipes ready after " + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) + "ms");
			return true;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			EmiLog.warn("Interrupted while waiting for GTOCore recipes");
			return false;
		} catch (ReflectiveOperationException e) {
			// Other GTOCore versions may not expose these fields. Preserve their normal bake path.
			EmiLog.warn("Cannot check GTOCore recipe readiness: " + e);
			return true;
		}
	}
}
