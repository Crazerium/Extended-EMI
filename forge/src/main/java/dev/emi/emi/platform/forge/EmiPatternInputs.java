package dev.emi.emi.platform.forge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jetbrains.annotations.Nullable;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiResolutionRecipe;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.ListEmiIngredient;
import dev.emi.emi.api.stack.TagEmiIngredient;
import dev.emi.emi.bom.BoM;
import net.minecraft.item.Item;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

/** Resolve only the inputs being copied into a pattern. Never mutate the recipe or a saved stack. */
public final class EmiPatternInputs {
	private EmiPatternInputs() {
	}

	public static EmiIngredient narrow(EmiIngredient input) {
		if (input instanceof EmiStack || input.isEmpty()) {
			return input;
		}
		EmiStack choice = selected(input);
		if (choice == null) {
			choice = universalCircuit(input);
		}
		return choice == null ? input : choice.copy().setAmount(input.getAmount()).setChance(input.getChance());
	}

	private static @Nullable EmiStack selected(EmiIngredient input) {
		List<EmiIngredient> keys = new ArrayList<>();
		keys.add(input);
		collectTags(input, keys);
		var tree = BoM.tree;
		if (tree != null) {
			// A local null is an explicit reset, not a missing entry.
			for (EmiIngredient key : keys) {
				if (tree.resolutions.containsKey(key)) {
					return member(input, key, tree.resolutions.get(key));
				}
			}
		}
		for (EmiIngredient key : keys) {
			EmiStack stack = member(input, key, BoM.getRecipe(key));
			if (stack != null) {
				return stack;
			}
		}
		if (input instanceof TagEmiIngredient || keys.size() > 1 || input.getEmiStacks().size() < 2) {
			return null;
		}

		// Network-synced ingredients may contain only concrete items, in a different order.
		// Match a complete set, never a partial overlap or a single item from a larger tag.
		List<EmiIngredient> matches = new ArrayList<>();
		if (tree != null) {
			matchingTags(input, tree.resolutions, matches);
			if (!matches.isEmpty()) {
				return unambiguousChoice(input, matches);
			}
		}
		matchingTags(input, BoM.addedRecipes, matches);
		matchingTags(input, BoM.defaultRecipes, matches);
		return unambiguousChoice(input, matches);
	}

	private static @Nullable EmiStack unambiguousChoice(EmiIngredient input, List<EmiIngredient> matches) {
		var tree = BoM.tree;
		EmiStack choice = null;
		for (EmiIngredient key : matches) {
			EmiStack stack = member(input, key, tree == null ? BoM.getRecipe(key) : tree.getRecipe(key));
			if (stack != null) {
				if (choice != null && !sameItem(choice, stack)) {
					return null; // Two different tags would produce conflicting choices.
				}
				choice = stack;
			}
		}
		return choice;
	}

	private static void collectTags(EmiIngredient ingredient, List<EmiIngredient> keys) {
		if (ingredient instanceof ListEmiIngredient list) {
			for (EmiIngredient child : list.getIngredients()) {
				if (child instanceof TagEmiIngredient) {
					keys.add(child);
				} else if (child instanceof ListEmiIngredient) {
					collectTags(child, keys);
				}
			}
		}
	}

	private static void matchingTags(EmiIngredient input, Map<EmiIngredient, EmiRecipe> recipes, List<EmiIngredient> matches) {
		List<EmiStack> items = input.getEmiStacks();
		for (var entry : recipes.entrySet()) {
			if (entry.getKey() instanceof TagEmiIngredient tag && entry.getValue() instanceof EmiResolutionRecipe
					&& tag.getEmiStacks().size() == items.size() && !matches.contains(tag)
					&& tag.getEmiStacks().stream().allMatch(s -> items.stream().anyMatch(i -> sameItem(i, s)))) {
				matches.add(tag);
			}
		}
	}

	private static @Nullable EmiStack member(EmiIngredient input, EmiIngredient key, @Nullable EmiRecipe recipe) {
		if (recipe instanceof EmiResolutionRecipe resolution && !resolution.stack.isEmpty()) {
			if (key != input && key.getEmiStacks().stream().noneMatch(s -> sameItem(s, resolution.stack))) {
				return null;
			}
			for (EmiStack stack : input.getEmiStacks()) {
				if (sameItem(stack, resolution.stack)) {
					return stack;
				}
			}
		}
		return null;
	}

	private static boolean sameItem(EmiStack a, EmiStack b) {
		return a.getKey() instanceof Item && a.getKey() == b.getKey() && Objects.equals(a.getNbt(), b.getNbt());
	}

	private static @Nullable EmiStack universalCircuit(EmiIngredient input) {
		if (input instanceof TagEmiIngredient tag && (!tag.key.id().getNamespace().equals("gtceu")
				|| !tag.key.id().getPath().startsWith("circuits/"))) {
			return null;
		}
		List<EmiStack> items = input.getEmiStacks();
		if (items.size() < 2) {
			return null;
		}
		for (EmiStack item : items) {
			if (!(item.getKey() instanceof Item)) {
				return null;
			}
			Identifier id = item.getId();
			if (!id.getNamespace().equals("gtocore") || !id.getPath().startsWith("universal_circuit_")) {
				continue;
			}
			String tier = id.getPath().substring("universal_circuit_".length());
			var key = TagKey.of(RegistryKeys.ITEM, new Identifier("gtceu", "circuits/" + tier));
			if (input instanceof TagEmiIngredient tag ? key.equals(tag.key)
					: items.stream().allMatch(s -> s.getItemStack().isIn(key))) {
				return item;
			}
		}
		return null;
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
				List<EmiStack> items = entry.getStacks().stream().map(s -> EmiStack.of(s, 1)).toList();
				if (!items.isEmpty()) {
					choices.add(new TagEmiIngredient(tag.tag, items, 1));
				}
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
		if (choices.isEmpty()) {
			return null;
		}
		return choices.size() == 1 ? choices.get(0).setAmount(amount) : new ListEmiIngredient(choices, amount);
	}
}
