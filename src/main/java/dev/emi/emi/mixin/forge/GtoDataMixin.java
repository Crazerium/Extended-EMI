package dev.emi.emi.mixin.forge;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.emi.emi.platform.forge.GtoMultiblockCache;
import dev.emi.emi.runtime.GtoRecipeCompat;

@Pseudo
@Mixin(targets = "com.gtocore.data.Data", remap = false)
public abstract class GtoDataMixin {
	@ModifyArg(method = "init()V", at = @At(value = "INVOKE",
		target = "Lcom/gtolib/utils/GTOUtils;asyncExecute(Ljava/lang/Runnable;)V"), index = 0, require = 0)
	private static Runnable emi$monitorClientInit(Runnable task) {
		return GtoRecipeCompat.monitorClientInit(task);
	}

	@Inject(method = "clientInit()V", at = @At(value = "INVOKE",
		target = "Lcom/gtolib/api/machine/MultiblockDefinition;init()V"), require = 0)
	private static void emi$checkMultiblockCache(CallbackInfo ci) {
		GtoMultiblockCache.check();
	}
}
