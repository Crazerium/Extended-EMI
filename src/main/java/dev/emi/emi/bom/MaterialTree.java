package dev.emi.emi.bom;

import java.util.Map;

import com.google.common.collect.Maps;

import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.recipe.EmiResolutionRecipe;
import dev.emi.emi.api.stack.ListEmiIngredient;
import dev.emi.emi.api.stack.TagEmiIngredient;
import net.minecraft.world.item.Item;

public class MaterialTree {
	public MaterialNode goal;
	public TreeCost cost = new TreeCost();
	public Map<EmiIngredient, EmiRecipe> resolutions = Maps.newHashMap();
	public long batches = 1;

	public MaterialTree(EmiRecipe recipe) {
		EmiStack output = recipe.getOutputs().get(0);
		goal = new MaterialNode(output);
		goal.defineRecipe(recipe);
		recalculate();
	}

	public EmiRecipe getRecipe(EmiIngredient stack) {
		EmiRecipe recipe = getStoredRecipe(stack);
		if (recipe != null && !(recipe instanceof EmiResolutionRecipe)) {
			return recipe;
		}
		if (!(stack instanceof TagEmiIngredient || stack instanceof ListEmiIngredient)
				|| stack.getEmiStacks().stream().noneMatch(s -> s.getKey() instanceof Item)) {
			return recipe;
		}
		// Keep the original tag as the selectable parent. Its amount and chance are applied once.
		EmiStack choice = IngredientChoices.choose(stack, this);
		return choice == null ? null : new EmiResolutionRecipe(stack, choice.copy().setAmount(1).setChance(1));
	}

	EmiRecipe getStoredRecipe(EmiIngredient stack) {
		return resolutions.containsKey(stack) ? resolutions.get(stack) : BoM.getRecipe(stack);
	}

	public void addResolution(EmiIngredient ingredient, EmiRecipe recipe) {
		resolutions.put(ingredient, recipe);
		if (ingredient.equals(goal.ingredient)) {
			goal.defineRecipe(recipe);
			goal.amount = ingredient.getAmount();
		}
		recalculate();
	}

	public void recalculate() {
		goal.recalculate(this);
	}

	public void calculateProgress(EmiPlayerInventory inventory) {
		cost.calculateProgress(goal, batches, inventory);
	}

	public void calculateCost() {
		cost.calculate(goal, batches);
	}
}
