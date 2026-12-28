package dev.emi.emi.data;

import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeManager;
import dev.emi.emi.api.recipe.EmiResolutionRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import dev.emi.emi.api.stack.TagEmiIngredient;

public class RecipeDefaults {
	public final List<ResourceLocation> added = Lists.newArrayList();
	public final List<Resolution> resolutions = Lists.newArrayList();
	public final List<Tag> tags = Lists.newArrayList();

	public void add(ResourceLocation id) {
		added.add(id);
	}

	public void add(ResourceLocation id, JsonArray arr) {
		resolutions.add(new Resolution(id, arr.asList()));
	}

	public void addTag(JsonElement tag, JsonElement stack) {
		tags.add(new Tag(tag, stack));
	}

	public void remove(ResourceLocation id) {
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
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return map;
		}
		EmiRecipeManager manager = EmiApi.getRecipeManager();
		for (ResourceLocation id : added) {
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
		if (!tag.isEmpty() && GsonHelper.isStringValue(key) && key.getAsString().startsWith("#item:")) {
			// The normal ingredient factory groups items by content. For a saved preference the
			// original key matters, even when two tags have identical members or just one item.
			ResourceLocation id = ResourceLocation.tryParse(key.getAsString().substring("#item:".length()));
			if (id == null) {
				return;
			}
			var raw = TagKey.create(Registries.ITEM, id);
			if (!(tag instanceof TagEmiIngredient named && named.key.equals(raw))) {
				tag = new TagEmiIngredient(raw, tag.getEmiStacks(), 1);
			}
		}
		EmiIngredient stack = EmiIngredientSerializer.getDeserialized(value);
		if (!tag.isEmpty() && !stack.isEmpty() && stack.getEmiStacks().size() == 1 && tag.getEmiStacks().containsAll(stack.getEmiStacks())) {
			recipes.put(tag, new EmiResolutionRecipe(tag, stack.getEmiStacks().get(0)));
		}
	}

	public static record Resolution(ResourceLocation recipe, List<JsonElement> stacks) {
	}

	public static record Tag(JsonElement tag, JsonElement stack) {
	}
}
