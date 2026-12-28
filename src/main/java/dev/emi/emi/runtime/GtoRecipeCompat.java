package dev.emi.emi.runtime;

import java.lang.invoke.MethodHandles;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import dev.emi.emi.EmiPort;

public final class GtoRecipeCompat {
	private static final long TIMEOUT_MS = 120_000;
	private static volatile Throwable clientInitFailure;

	private GtoRecipeCompat() {
	}

	// Data.getThrowable() only covers commonInit(). Preserve failures from the later client-only stages too.
	public static Runnable monitorClientInit(Runnable task) {
		clientInitFailure = null;
		return () -> {
			try {
				task.run();
			} catch (Throwable error) {
				clientInitFailure = error;
				EmiLog.error("GTOCore Data.clientInit() failed while preparing client recipes", error);
				throw error;
			}
		};
	}

	// Only called on EMI's reload worker. GTOCore 0.5.6 publishes this field once, at the end of Data.clientInit().
	static boolean awaitRecipes(BooleanSupplier cancelled) {
		try {
			var field = Class.forName("com.gtocore.common.data.GTORecipes").getField("EMI_RECIPES");
			var recipes = MethodHandles.lookup().unreflectVarHandle(field);
			if (recipes.getVolatile() != null) {
				return true;
			}
			var failure = Class.forName("com.gtocore.data.Data").getMethod("getThrowable");
			long start = System.nanoTime();
			boolean waiting = false;
			while (recipes.getVolatile() == null) {
				if (cancelled.getAsBoolean()) {
					return false;
				}
				if (clientInitFailure != null) {
					EmiReloadLog.warn("GTOCore did not publish EMI_RECIPES. See the earlier Data.clientInit() error.");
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
