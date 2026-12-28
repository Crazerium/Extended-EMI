package dev.emi.emi.bom;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jetbrains.annotations.Nullable;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiResolutionRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.ListEmiIngredient;
import dev.emi.emi.api.stack.TagEmiIngredient;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.ResourceLocation;

/** Shared item choices for the recipe tree and pattern encoding. Keep the source recipe intact. */
public final class IngredientChoices {
	private IngredientChoices() {
	}

	public static @Nullable EmiStack choose(EmiIngredient input, @Nullable MaterialTree tree) {
		EmiStack choice = selected(input, tree);
		return choice == null ? universalCircuit(input) : choice;
	}

	// GT can cache an ingredient before the server sends its tags. Recheck it before
	// either the tree or the encoding helper discards empty inputs. Leave populated lists alone.
	public static EmiIngredient refreshEmptyTags(EmiIngredient input) {
		if (input instanceof TagEmiIngredient tag && tag.isEmpty()) {
			var items = tag.key.cast(Registries.ITEM).map(IngredientChoices::tagItems).orElse(List.of());
			if (!items.isEmpty()) {
				return new TagEmiIngredient(tag.key, items, tag.getAmount()).setChance(tag.getChance());
			}
		} else if (input instanceof ListEmiIngredient list) {
			var children = list.getIngredients();
			List<EmiIngredient> updated = null;
			for (int i = 0; i < children.size(); i++) {
				EmiIngredient child = children.get(i);
				EmiIngredient resolved = refreshEmptyTags(child);
				if (resolved != child) {
					if (updated == null) {
						updated = new ArrayList<>(children);
					}
					updated.set(i, resolved);
				}
			}
			if (updated != null) {
				return new ListEmiIngredient(updated, list.getAmount()).setChance(list.getChance());
			}
		}
		return input;
	}

	// Forge's TagEntry.getStacks() substitutes a named barrier for an empty tag.
	public static List<EmiStack> tagItems(TagKey<Item> key) {
		return BuiltInRegistries.ITEM.getTag(key).stream().flatMap(entries -> entries.stream())
			.map(entry -> EmiStack.of(new ItemStack(entry), 1)).filter(stack -> !stack.isEmpty()).toList();
	}

	private static @Nullable EmiStack selected(EmiIngredient input, @Nullable MaterialTree tree) {
		List<EmiIngredient> keys = new ArrayList<>();
		keys.add(input);
		collectTags(input, keys);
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
				return unambiguousChoice(input, matches, tree);
			}
		}
		matchingTags(input, BoM.addedRecipes, matches);
		matchingTags(input, BoM.defaultRecipes, matches);
		return unambiguousChoice(input, matches, tree);
	}

	private static @Nullable EmiStack unambiguousChoice(EmiIngredient input, List<EmiIngredient> matches, @Nullable MaterialTree tree) {
		EmiStack choice = null;
		for (EmiIngredient key : matches) {
			EmiStack stack = member(input, key, tree == null ? BoM.getRecipe(key) : tree.getStoredRecipe(key));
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
		if (input instanceof TagEmiIngredient tag && (!tag.key.location().getNamespace().equals("gtceu")
				|| !tag.key.location().getPath().startsWith("circuits/"))) {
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
			ResourceLocation id = item.getId();
			if (!id.getNamespace().equals("gtocore") || !id.getPath().startsWith("universal_circuit_")) {
				continue;
			}
			String tier = id.getPath().substring("universal_circuit_".length());
			var key = TagKey.create(Registries.ITEM, new ResourceLocation("gtceu", "circuits/" + tier));
			if (input instanceof TagEmiIngredient tag ? key.equals(tag.key)
					: items.stream().allMatch(s -> s.getItemStack().is(key))) {
				return item;
			}
		}
		return null;
	}
}
