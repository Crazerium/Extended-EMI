package dev.emi.emi.data;

import java.util.List;
import java.util.Map;

import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeManager;
import dev.emi.emi.api.recipe.EmiResolutionRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.TagEmiIngredient;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import net.minecraft.util.JsonHelper;

public class RecipeDefaults {
	public final List<Identifier> added = Lists.newArrayList();
	public final List<Resolution> resolutions = Lists.newArrayList();
	public final List<Tag> tags = Lists.newArrayList();

	public void add(Identifier id) {
		added.add(id);
	}

	public void add(Identifier id, JsonArray arr) {
		resolutions.add(new Resolution(id, arr.asList()));
	}

	public void addTag(JsonElement tag, JsonElement stack) {
		tags.add(new Tag(tag, stack));
	}

	public void remove(Identifier id) {
		added.remove(id);
		resolutions.removeIf(r -> r.recipe.equals(id));
	}

	public void clear() {
		added.clear();
		resolutions.clear();
		tags.clear();
	}

	public Map<EmiIngredient, EmiRecipe> bake() {
		Map<EmiIngredient, EmiRecipe> map = Maps.newHashMap();
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.world == null) {
			return map;
		}
		EmiRecipeManager manager = EmiApi.getRecipeManager();
		for (Identifier id : added) {
			EmiRecipe recipe = manager.getRecipe(id);
			if (recipe != null) {
				for (EmiIngredient stack : recipe.getOutputs()) {
					map.put(stack, recipe);
				}
			}
		}
		for (Resolution r : resolutions) {
			EmiRecipe recipe = manager.getRecipe(r.recipe);
			if (recipe != null) {
				for (JsonElement el : r.stacks) {
					EmiIngredient stack = EmiIngredientSerializer.getDeserialized(el);
					if (!stack.isEmpty()) {
						map.put(stack, recipe);
					}
				}
			}
		}
		for (Tag t : tags) {
			putTag(map, t.tag, t.stack);
		}
		return map;
	}

	public static void putTag(Map<EmiIngredient, EmiRecipe> recipes, JsonElement key, JsonElement value) {
		EmiIngredient tag = EmiIngredientSerializer.getDeserialized(key);
		if (!tag.isEmpty() && JsonHelper.isString(key) && key.getAsString().startsWith("#item:")) {
			// The normal ingredient factory groups items by content. For a saved preference the
			// original key matters, even when two tags have identical members or just one item.
			Identifier id = Identifier.tryParse(key.getAsString().substring("#item:".length()));
			if (id == null) {
				return;
			}
			var raw = TagKey.of(RegistryKeys.ITEM, id);
			if (!(tag instanceof TagEmiIngredient named && named.key.equals(raw))) {
				tag = new TagEmiIngredient(raw, tag.getEmiStacks(), 1);
			}
		}
		EmiIngredient stack = EmiIngredientSerializer.getDeserialized(value);
		if (!tag.isEmpty() && !stack.isEmpty() && stack.getEmiStacks().size() == 1 && tag.getEmiStacks().containsAll(stack.getEmiStacks())) {
			recipes.put(tag, new EmiResolutionRecipe(tag, stack.getEmiStacks().get(0)));
		}
	}

	public static record Resolution(Identifier recipe, List<JsonElement> stacks) {
	}

	public static record Tag(JsonElement tag, JsonElement stack) {
	}
}
