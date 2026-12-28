package dev.emi.emi.platform.forge;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.emi.emi.runtime.EmiLog;

/** Apply EMI choices at AE2 encoding time, after GTO has arranged its input slots. */
public final class GtoPatternTransfer {
	private GtoPatternTransfer() {
	}

	public static List<List<?>> resolve(@Nullable EmiRecipe recipe, List<List<?>> encoded) {
		if (!GtoRecipeInputs.supports(recipe)) {
			return encoded;
		}
		// GTO 0.5.6 keeps one list per input, including empty lists. Shift/Ctrl can prepend
		// catalysts or a single virtual provider. AE2 removes empty slots after this point.
		var displayed = recipe.getInputs();
		var inputs = GtoRecipeInputs.inputs(recipe);
		int offset = encoded.size() - inputs.size();
		List<EmiIngredient> catalysts = offset > 0 ? GtoRecipeInputs.catalysts(recipe) : List.of();
		if (offset != 0 && offset != Math.max(1, catalysts.size())) {
			return encoded;
		}
		List<List<?>> result = null;
		Method convert = null;
		try {
			for (int i = 0; i < inputs.size(); i++) {
				EmiIngredient input = inputs.get(i);
				EmiIngredient resolved = EmiPatternInputs.narrow(input);
				// The restored choices can differ even without a saved preference.
				if (resolved == displayed.get(i)) {
					continue;
				}
				if (convert == null) {
					// Use GTO's public converter so amounts, NBT and circuit rules match its handler.
					convert = encodingHelper(recipe).getMethod("intoGenericStack", EmiIngredient.class);
				}
				if (convert.invoke(null, resolved) instanceof List<?> candidates && !candidates.isEmpty()) {
					if (result == null) {
						result = new ArrayList<>(encoded);
					}
					result.set(offset + i, candidates);
				}
			}
			if (!catalysts.isEmpty()) {
				List<List<?>> slots = result == null ? encoded : result;
				return resolveCatalysts(recipe, catalysts, slots);
			}
		} catch (ReflectiveOperationException e) {
			EmiLog.error("Could not resolve GTO pattern inputs for " + recipe.getId(), e);
		}
		return result == null ? encoded : result;
	}

	private static Class<?> encodingHelper(EmiRecipe recipe) throws ClassNotFoundException {
		return Class.forName("com.gtocore.integration.emi.GTEmiEncodingHelper", false, recipe.getClass().getClassLoader());
	}

	private static List<List<?>> resolveCatalysts(EmiRecipe recipe, List<EmiIngredient> catalysts,
			List<List<?>> slots) throws ReflectiveOperationException {
		// Let GTO encode just the changed catalysts. Its public ofInputs handles both real
		// items (Shift) and marked virtual providers (Ctrl), including their NBT.
		var displayed = recipe.getCatalysts();
		var changed = new ArrayList<Integer>();
		var view = new BasicEmiRecipe(recipe.getCategory(), recipe.getId(), 0, 0) {
			@Override
			public void addWidgets(WidgetHolder widgets) {
			}
		};
		for (int i = 0; i < catalysts.size(); i++) {
			EmiIngredient catalyst = catalysts.get(i);
			EmiIngredient resolved = EmiPatternInputs.narrow(catalyst);
			if (resolved != displayed.get(i)) {
				changed.add(i);
				view.getCatalysts().add(resolved);
			}
		}
		if (changed.isEmpty()) {
			return slots;
		}
		Object encoded = encodingHelper(recipe).getMethod("ofInputs", EmiRecipe.class).invoke(null, view);
		if (!(encoded instanceof List<?> replacements) || replacements.size() != changed.size()) {
			return slots;
		}
		var result = new ArrayList<>(slots);
		for (int i = 0; i < changed.size(); i++) {
			if (replacements.get(i) instanceof List<?> candidates && !candidates.isEmpty()) {
				result.set(changed.get(i), candidates);
			}
		}
		return result;
	}
}
