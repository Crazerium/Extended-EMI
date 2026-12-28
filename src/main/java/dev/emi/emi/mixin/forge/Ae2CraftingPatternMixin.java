package dev.emi.emi.mixin.forge;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.emi.emi.platform.forge.EmiPatternInputs;
import dev.emi.emi.platform.forge.GtoPatternTransfer;
import dev.emi.emi.registry.EmiRecipeFiller;
import net.minecraft.world.item.crafting.Ingredient;

@Pseudo
@Mixin(targets = "appeng.integration.modules.jeirei.EncodingHelper", remap = false)
public abstract class Ae2CraftingPatternMixin {
	@ModifyVariable(method = "encodeProcessingRecipe(Lappeng/menu/me/items/PatternEncodingTermMenu;Ljava/util/List;Ljava/util/List;)V",
		at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private static List<List<?>> emi$resolveProcessingInputs(List<List<?>> inputs) {
		return GtoPatternTransfer.resolve(EmiRecipeFiller.getTransferringRecipe(), inputs);
	}

	@ModifyVariable(method = "encodeCraftingRecipe", at = @At("STORE"), ordinal = 0, require = 0)
	private static Ingredient emi$selectCraftingInput(Ingredient input) {
		return EmiRecipeFiller.isTransferring() ? EmiPatternInputs.narrowCrafting(input) : input;
	}
}
