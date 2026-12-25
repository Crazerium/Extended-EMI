package dev.emi.emi.mixin.forge;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.emi.emi.platform.forge.EmiPatternInputs;
import dev.emi.emi.registry.EmiRecipeFiller;
import net.minecraft.recipe.Ingredient;

@Pseudo
@Mixin(targets = "appeng.integration.modules.jeirei.EncodingHelper", remap = false)
public abstract class Ae2CraftingPatternMixin {
	@ModifyVariable(method = "encodeCraftingRecipe", at = @At("STORE"), ordinal = 0, require = 0)
	private static Ingredient emi$selectCraftingInput(Ingredient input) {
		return EmiRecipeFiller.isTransferring() ? EmiPatternInputs.narrowCrafting(input) : input;
	}
}
