package dev.emi.emi.mixin.forge;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.platform.forge.EmiPatternInputs;

@Pseudo
@Mixin(targets = "appeng.integration.modules.emi.EmiEncodePatternHandler", remap = false)
public abstract class Ae2GuiPatternMixin {
	// AE2 uses the displayed slots when there is no backing Minecraft recipe.
	@Redirect(method = "getGuiIngredientsForCrafting", at = @At(value = "INVOKE",
		target = "Ldev/emi/emi/api/stack/EmiIngredient;getEmiStacks()Ljava/util/List;"), require = 0)
	private List<EmiStack> emi$selectDisplayedInput(EmiIngredient input) {
		return EmiPatternInputs.narrow(input).getEmiStacks();
	}
}
