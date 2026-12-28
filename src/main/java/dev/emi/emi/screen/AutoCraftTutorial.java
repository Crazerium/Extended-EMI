package dev.emi.emi.screen;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import dev.emi.emi.EmiPort;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.bom.BoM;
import dev.emi.emi.config.EmiConfig;
import dev.emi.emi.input.EmiInput;
import dev.emi.emi.runtime.EmiDrawContext;
import dev.emi.emi.runtime.EmiFavorite;
import dev.emi.emi.runtime.EmiFavoriteGroups;
import dev.emi.emi.runtime.EmiFavoriteGroups.Group;
import dev.emi.emi.runtime.EmiHistory;
import dev.emi.emi.runtime.RecipeFavoriteActions;
import dev.emi.emi.widget.RecipeDefaultButtonWidget;
import dev.emi.emi.widget.RecipeOverlayButtonWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

/** A lesson belongs to one open menu. Its targets are actual EMI widgets and favorite instances. */
final class AutoCraftTutorial {
	private static final int GOLD = 0xFFFFCE73;
	private static @Nullable AutoCraftTutorial active;

	private final RecipeScreen recipes;
	private final EmiRecipe recipe;
	@Nullable private final EmiRecipe component;
	@Nullable private RecipeScreen componentScreen;
	private final int syncId;
	private EmiFavorite result;
	private EmiFavorite componentResult;
	private Group group;
	private boolean running;

	private AutoCraftTutorial(RecipeScreen recipes, EmiRecipe recipe, @Nullable EmiRecipe component) {
		this.recipes = recipes;
		this.recipe = recipe;
		this.component = component;
		this.syncId = recipes.old.getMenu().containerId;
	}

	static @Nullable EmiRecipe example() {
		var manager = EmiApi.getRecipeManager();
		if (manager == null) return null;
		for (String id : List.of("gtocore:ulv_electric_motor", "gtceu:lv_electric_motor",
				"minecraft:crafting_table", "minecraft:stick")) {
			var item = EmiPort.getItemRegistry().get(EmiPort.id(id));
			if (item == null || item == Items.AIR) continue;
			for (EmiRecipe recipe : manager.getRecipesByOutput(EmiStack.of(item))) {
				if (recipe.getCategory() == VanillaEmiRecipeCategories.CRAFTING && recipe.getId() != null
						&& recipe.getOutputs().size() == 1 && recipe.getOutputs().get(0).getItemStack().is(item)
						&& !recipe.getInputs().isEmpty() && recipe.getInputs().size() <= 9) {
					return recipe;
				}
			}
		}
		return null;
	}

	/** Only offer the exercise when this pack actually crafts one conveyor from two motors. */
	static @Nullable EmiRecipe conveyor(@Nullable EmiRecipe motor) {
		if (motor == null || !motor.supportsRecipeTree() || motor.getOutputs().get(0).getAmount() != 1) return null;
		var item = EmiPort.getItemRegistry().get(EmiPort.id("gtocore:ulv_conveyor_module"));
		if (item == null || item == Items.AIR) return null;
		for (var recipe : EmiApi.getRecipeManager().getRecipesByOutput(EmiStack.of(item))) {
			if (recipe.getCategory() != VanillaEmiRecipeCategories.CRAFTING || recipe.getId() == null
					|| !recipe.supportsRecipeTree() || recipe.getInputs().size() > 9 || recipe.getOutputs().size() != 1
					|| !recipe.getOutputs().get(0).getItemStack().is(item) || recipe.getOutputs().get(0).getAmount() != 1) continue;
			long count = recipe.getInputs().stream().filter(i -> i.equals(motor.getOutputs().get(0)))
				.mapToLong(i -> i.getAmount()).sum();
			if (count == 2) return recipe;
		}
		return null;
	}

	static void begin(EmiRecipe recipe, @Nullable EmiRecipe component) {
		stop();
		AbstractContainerScreen<?> menu = EmiApi.getHandledScreen();
		if (menu == null || !FavoriteGroupSidebar.canAutoCraft(recipe, menu)
				|| (component != null && !FavoriteGroupSidebar.canAutoCraft(component, menu))) {
			FavoriteGroupSidebar.feedback("lesson.workbench", ChatFormatting.YELLOW);
			return;
		}
		EmiApi.displayRecipe(recipe);
		if (Minecraft.getInstance().screen instanceof RecipeScreen screen && screen.old == menu) {
			active = new AutoCraftTutorial(screen, recipe, component);
			// A repeated lesson can resume an existing order without replacing the group.
			if (component == null && RecipeFavoriteActions.isSaved(recipe)) active.bindResult();
		}
	}

	private void bindResult() {
		result = RecipeFavoriteActions.find(recipe);
		if (component != null) componentResult = RecipeFavoriteActions.find(component);
		group = result == null ? null : EmiFavoriteGroups.groupFor(result);
		if (!validGroup()) {
			stop();
			FavoriteGroupSidebar.feedback("lesson.other_page", ChatFormatting.YELLOW);
		}
	}

	private boolean validGroup() {
		if (component == null) return singleRecipe(group, recipe);
		return group != null && group.quantity == 1 && componentResult != null
			&& EmiFavoriteGroups.groupFor(componentResult) == group && EmiFavoriteGroups.groupFor(result) == group;
	}

	static boolean singleRecipe(Group group, EmiRecipe recipe) {
		return group != null && !group.craftingChain && group.quantity == 1 && !group.members().isEmpty()
			&& group.members().stream().allMatch(f -> recipe.getId().equals(f.getRecipeId()));
	}

	private boolean selected() {
		return component == null || BoM.getRecipeStatus(component) == BoM.DefaultStatus.FULL;
	}

	static boolean needsHeart(EmiRecipe recipe) {
		return active != null && active.component == recipe && active.result == null;
	}

	private boolean motorSlot(SlotWidget slot) {
		return component != null && slot.getRecipe() == null && slot.getStack().equals(component.getOutputs().get(0));
	}

	static boolean highlightWidget(RecipeScreen screen, EmiRecipe recipe, Widget widget) {
		if (active == null || active.result != null) return false;
		if (screen == active.componentScreen) {
			return widget instanceof RecipeDefaultButtonWidget && recipe == active.component && !active.selected();
		}
		if (active.recipes != screen || active.recipe != recipe) return false;
		if (widget instanceof RecipeOverlayButtonWidget) return active.selected();
		return widget instanceof SlotWidget slot && active.motorSlot(slot) && !active.selected();
	}

	static boolean openComponent(RecipeScreen screen, SlotWidget slot) {
		if (active == null || active.recipes != screen || active.result != null || !active.motorSlot(slot)) return false;
		EmiApi.displayRecipe(active.component);
		if (Minecraft.getInstance().screen instanceof RecipeScreen child && child != screen) {
			active.componentScreen = child;
		}
		return true;
	}

	static boolean saveBookmark(RecipeScreen screen, EmiRecipe recipe) {
		if (active != null && active.componentScreen == screen) return true;
		if (active == null || active.recipes != screen || active.recipe != recipe) return false;
		if (active.result == null && active.selected() && EmiInput.isControlDown()) {
			if (active.component == null) {
				RecipeFavoriteActions.saveTutorialRecipe(recipe);
			} else if (!RecipeFavoriteActions.saveTutorialTree(recipe, active.component)) {
				FavoriteGroupSidebar.feedback("lesson.tree.conflict", ChatFormatting.YELLOW);
				return true;
			}
			active.bindResult();
		}
		// A stray plain click or double click must not remove the order being taught.
		return true;
	}

	static @Nullable AutoCraftTutorial current() {
		return active;
	}

	static void stop() {
		active = null;
	}

	static void tick(boolean crafting) {
		if (active == null) return;
		var client = Minecraft.getInstance();
		Screen screen = client.screen;
		var menu = active.recipes.old;
		if (client.player == null || client.player.containerMenu != menu.getMenu()
				|| menu.getMenu().containerId != active.syncId || (active.running && !crafting)
				|| screen == null || (screen != active.recipes && screen != active.componentScreen
					&& screen != menu && !(screen instanceof AutoCraftGuideScreen))
				|| (screen == menu && active.result == null)
				|| (active.group != null && (!EmiFavoriteGroups.groups().contains(active.group)
					|| !active.validGroup()))) {
			stop();
		} else if (screen == active.componentScreen && active.selected() && !EmiConfig.back.isBound()) {
			EmiHistory.pop();
		}
	}

	EmiFavorite result() {
		return result;
	}

	Group group() {
		return group;
	}

	private long target() {
		return recipe.getOutputs().get(0).getAmount() * (component == null ? 2 : 1);
	}

	static boolean ready(Group group) {
		return group != null && active != null && group == active.group && active.result.getAmount() == active.target()
			&& (active.component == null || (group.craftingChain && active.componentResult.getAmount() == 2));
	}

	static boolean treeLesson() {
		return active != null && active.component != null;
	}

	static void started(Group group, boolean missingOnly) {
		if (ready(group) && !missingOnly) active.running = true;
		else stop();
	}

	static void finished(Group group) {
		if (active != null && active.running && active.group == group) {
			String key = treeLesson() ? "lesson.tree.done" : "lesson.done";
			FavoriteGroupSidebar.feedback(key, ChatFormatting.GREEN, active.target(), active.recipe.getOutputs().get(0).getName());
		} else {
			FavoriteGroupSidebar.feedback("finished", ChatFormatting.GREEN);
		}
		stop();
	}

	static void highlight(GuiGraphics draw, Bounds b) {
		draw.renderOutline(b.x() - 2, b.y() - 2, b.width() + 4, b.height() + 4, GOLD);
	}

	void render(EmiDrawContext draw, @Nullable Bounds slot, @Nullable Bounds handle, EmiScreenManager.SidebarPanel panel) {
		if (running) return;
		Screen screen = Minecraft.getInstance().screen;
		if (screen != null && screen == componentScreen) {
			Component text = selected()
				? Component.translatable("emi.autocraft.lesson.tree.back", EmiConfig.back.getBindText())
				: Component.translatable("emi.autocraft.lesson.tree.heart");
			FavoriteGroupSidebar.banner(draw, text, GOLD, true);
			return;
		}
		if (screen == recipes) {
			String key;
			if (component == null) key = result == null ? "save" : "return";
			else if (result != null) key = "tree.return";
			else key = selected() ? "tree.save" : "tree.motor";
			FavoriteGroupSidebar.banner(draw, Component.translatable("emi.autocraft.lesson." + key), GOLD, true);
			return;
		}
		if (screen != recipes.old || result == null) return;
		if (panel == null) {
			prompt(draw, null, "favorites");
		} else if (handle == null || slot == null && !group.collapsed) {
			var stacks = panel.space.getStacks();
			for (int i = 0; i < stacks.size(); i++) {
				if (stacks.get(i) == result) {
					int page = i / Math.max(1, panel.space.pageSize);
					var arrow = page < panel.page ? panel.pageLeft : panel.pageRight;
					prompt(draw, new Bounds(arrow.getX(), arrow.getY(), arrow.getWidth(), arrow.getHeight()), "page", page + 1);
					return;
				}
			}
			prompt(draw, null, "favorites");
		} else if (group.collapsed) {
			prompt(draw, handle, "expand");
		} else if (component != null && !group.craftingChain) {
			prompt(draw, handle, "tree.chain");
		} else if (!ready(group)) {
			String key = result.getAmount() < target() ? "more" : "less";
			prompt(draw, slot, component == null ? key : "tree.quantity", result.getAmount(), target());
		} else {
			prompt(draw, handle, component == null ? "handle" : "tree.handle");
		}
	}

	private static void prompt(EmiDrawContext draw, @Nullable Bounds bounds, String key, Object... args) {
		if (bounds != null) {
			draw.push();
			draw.matrices().translate(0, 0, 300);
			highlight(draw.raw(), bounds);
			draw.pop();
		}
		FavoriteGroupSidebar.banner(draw, Component.translatable("emi.autocraft.lesson." + key, args),
			GOLD, bounds != null && bounds.top() < 54);
	}
}
