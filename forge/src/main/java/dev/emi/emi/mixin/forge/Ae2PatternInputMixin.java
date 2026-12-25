package dev.emi.emi.mixin.forge;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.platform.forge.EmiPatternInputs;

@Pseudo
@Mixin(targets = "appeng.integration.modules.emi.EmiStackHelper", remap = false)
public abstract class Ae2PatternInputMixin {
	// Only the ingredient overload is used by ofInputs. Outputs use the EmiStack overload.
	@ModifyVariable(method = "toGenericStack(Ldev/emi/emi/api/stack/EmiIngredient;)Ljava/util/List;",
		at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private static EmiIngredient emi$selectPatternInput(EmiIngredient input) {
		return EmiPatternInputs.narrow(input);
	}
}
