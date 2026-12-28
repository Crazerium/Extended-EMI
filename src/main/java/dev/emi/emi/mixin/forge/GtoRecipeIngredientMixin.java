package dev.emi.emi.mixin.forge;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.TagEmiIngredient;
import dev.emi.emi.platform.forge.EmiPatternInputs;
import net.minecraft.world.item.crafting.Ingredient;

@Pseudo
@Mixin(targets = "com.gtocore.integration.emi.GTEMIRecipe", remap = false)
public abstract class GtoRecipeIngredientMixin {
	@Inject(method = "getEmiIngredient(Lcom/gregtechceu/gtceu/api/recipe/ingredient/ItemIngredient;Z)Ldev/emi/emi/api/stack/EmiIngredient;",
		at = @At("RETURN"), locals = LocalCapture.CAPTURE_FAILSOFT, cancellable = true, require = 0)
	private static void emi$keepAlternatives(@Coerce Object gtIngredient, boolean input,
			CallbackInfoReturnable<EmiIngredient> cir, Ingredient inner) {
		if (!input) {
			return;
		}
		EmiIngredient original = cir.getReturnValue();
		// EMI consolidates equivalent tags for display. A valid, non-canonical tag can look empty.
		boolean missingTag = original instanceof TagEmiIngredient && original.isEmpty();
		if (!missingTag && (inner.values.length < 2 || original.isEmpty())) {
			return;
		}
		var full = EmiPatternInputs.fromEntries(inner, original.getAmount());
		if (full != null) {
			cir.setReturnValue(full);
		}
	}
}
