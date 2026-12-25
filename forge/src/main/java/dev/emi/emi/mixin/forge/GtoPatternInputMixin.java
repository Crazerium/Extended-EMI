package dev.emi.emi.mixin.forge;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.platform.forge.EmiPatternInputs;

@Pseudo
@Mixin(targets = "com.gtocore.integration.emi.GTEmiEncodingHelper", remap = false)
public abstract class GtoPatternInputMixin {
	@ModifyVariable(method = "intoGenericStack(Ldev/emi/emi/api/stack/EmiIngredient;Z)Ljava/util/List;",
		at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private static EmiIngredient emi$selectPatternInput(EmiIngredient value, EmiIngredient original, boolean virtual) {
		return virtual ? value : EmiPatternInputs.narrow(value);
	}
}
