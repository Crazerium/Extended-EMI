package dev.emi.emi.platform.forge;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.runtime.EmiLog;
import net.minecraft.world.item.crafting.Ingredient;

/** Read the complete item choices without modifying GTO's shared recipe or its display stacks. */
public final class GtoRecipeInputs {
	private static final String RECIPE = "com.gtocore.integration.emi.GTEMIRecipe";
	private static final AtomicBoolean warned = new AtomicBoolean();

	private GtoRecipeInputs() {
	}

	static boolean supports(EmiRecipe recipe) {
		return recipe != null && recipe.getClass().getName().equals(RECIPE);
	}

	public static List<EmiIngredient> inputs(EmiRecipe recipe) {
		return restore(recipe, recipe.getInputs(), false);
	}

	public static List<EmiIngredient> catalysts(EmiRecipe recipe) {
		if (supports(recipe)) {
			recipe.getInputs(); // GTEMIRecipe initializes both lists lazily.
		}
		return restore(recipe, recipe.getCatalysts(), true);
	}

	private static List<EmiIngredient> restore(EmiRecipe recipe, List<EmiIngredient> original, boolean catalysts) {
		if (original.isEmpty() || !supports(recipe) || Access.INSTANCE == null) {
			return original;
		}
		try {
			Access access = Access.INSTANCE;
			Object definition = access.definition.get(recipe);
			List<?> items = (List<?>) access.itemInputs.get(definition);
			List<EmiIngredient> result = null;
			int slot = 0;
			// GTO 0.5.6 separates zero-chance catalysts, then appends fluids to each list.
			for (Object content : items) {
				int chance = access.chance.getInt(content);
				if ((chance <= 0) != catalysts) {
					continue;
				}
				if (slot >= original.size()) {
					return original;
				}
				Object item = access.item.get(content);
				Ingredient source = (Ingredient) access.ingredient.get(item);
				EmiIngredient shown = original.get(slot);
				if (source.values.length > 1 || shown.isEmpty()) {
					long amount = access.amount.getLong(item);
					EmiIngredient full = EmiPatternInputs.fromEntries(source, amount);
					if (full != null) {
						if (result == null) {
							result = new ArrayList<>(original);
						}
						// The shared EMPTY sentinel discards the amount and chance of a missing tag.
						float probability = shown == EmiStack.EMPTY ? (float) chance / access.maxChance : shown.getChance();
						result.set(slot, full.setChance(probability));
					}
				}
				slot++;
			}
			return result == null ? original : result;
		} catch (ReflectiveOperationException | RuntimeException e) {
			warn(e);
			return original;
		}
	}

	private static void warn(Exception error) {
		if (warned.compareAndSet(false, true)) {
			EmiLog.LOG.warn("Could not read GTO item alternatives. Using the displayed ingredients.", error);
		}
	}

	// Resolve optional GTO types only when an actual recipe needs them. A recipe ID alone
	// cannot identify the definition for generated recipes and recipes with variants.
	private record Access(Field definition, Field itemInputs, Field chance, Field item, Field ingredient, Field amount,
			int maxChance) {
		private static final Access INSTANCE = find();

		private static Access find() {
			try {
				Field definition = Class.forName(RECIPE).getDeclaredField("recipe");
				definition.setAccessible(true);
				Class<?> content = Class.forName("com.gregtechceu.gtceu.api.recipe.content.Content");
				Class<?> item = Class.forName("com.gregtechceu.gtceu.api.recipe.ingredient.ItemIngredient");
				return new Access(definition, definition.getType().getField("itemInputs"), content.getField("chance"),
					content.getField("inner"), item.getField("inner"), item.getField("amount"),
					content.getField("MAX_CHANCE").getInt(null));
			} catch (ReflectiveOperationException | RuntimeException e) {
				warn(e);
				return null;
			}
		}
	}
}
