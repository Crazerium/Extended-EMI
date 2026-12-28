package dev.emi.emi.platform.forge;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.ListEmiIngredient;
import dev.emi.emi.api.stack.TagEmiIngredient;
import dev.emi.emi.bom.BoM;
import dev.emi.emi.bom.IngredientChoices;
import net.minecraft.recipe.Ingredient;

/** Resolve only the inputs being copied into a pattern. Never mutate the recipe or a saved stack. */
public final class EmiPatternInputs {
	private EmiPatternInputs() {
	}

	public static EmiIngredient narrow(EmiIngredient input) {
		if (input instanceof EmiStack) {
			return input;
		}
		input = IngredientChoices.refreshEmptyTags(input);
		if (input.isEmpty()) {
			return input;
		}
		EmiStack choice = IngredientChoices.choose(input, BoM.tree);
		return choice == null ? input : choice.copy().setAmount(input.getAmount()).setChance(input.getChance());
	}

	public static Ingredient narrowCrafting(Ingredient ingredient) {
		if (ingredient.isEmpty() || ingredient.getMatchingStacks().length < 2) {
			return ingredient;
		}
		EmiIngredient input = fromEntries(ingredient, 1);
		if (input != null && narrow(input) instanceof EmiStack choice) {
			var stack = choice.getItemStack();
			if (ingredient.test(stack)) {
				return Ingredient.ofStacks(stack);
			}
		}
		return ingredient;
	}

	// GTEMIRecipe 0.5.6 returns inside the loop over values, dropping all but the first.
	// Keep the tag entries for later selection, including in a mixed tag + item ingredient.
	public static @Nullable EmiIngredient fromEntries(Ingredient ingredient, long amount) {
		List<EmiIngredient> choices = new ArrayList<>();
		for (Ingredient.Entry entry : ingredient.entries) {
			if (entry instanceof Ingredient.TagEntry tag) {
				choices.add(new TagEmiIngredient(tag.tag, IngredientChoices.tagItems(tag.tag), 1));
			} else {
				for (var stack : entry.getStacks()) {
					if (!stack.isEmpty()) {
						EmiStack option = EmiStack.of(stack, 1);
						if (stack.hasNbt()) {
							option.comparison(Comparison.compareNbt());
						}
						choices.add(option);
					}
				}
			}
		}
		if (choices.stream().allMatch(EmiIngredient::isEmpty)) {
			return null;
		}
		return choices.size() == 1 ? choices.get(0).setAmount(amount) : new ListEmiIngredient(choices, amount);
	}
}
