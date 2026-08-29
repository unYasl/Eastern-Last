package com.eastern.mixin;

import com.eastern.module.impl.world.WorldTweaks;
import com.eastern.util.IMinecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 改群系天气判定：WorldTweaks 强制下雨/下雪就是改这俩方法的返回值
@Mixin(Biome.class)
public class MixinBiome implements IMinecraft {

    @Inject(method = "hasPrecipitation", at = @At("HEAD"), cancellable = true)
    private void hasPrecipitation(CallbackInfoReturnable<Boolean> cir) {
        WorldTweaks module = instance.getModuleManager().getModule(WorldTweaks.class);

        if (module.isEnabled()) {
            if (module.weather.is("Rain") || module.weather.is("Snow")) {
                cir.setReturnValue(true);
            }
        }
    }

    @Inject(method = "isCold", at = @At("HEAD"), cancellable = true)
    private void isCold(BlockPos pos, int seaLevel, CallbackInfoReturnable<Boolean> cir) {
        WorldTweaks module = instance.getModuleManager().getModule(WorldTweaks.class);

        if (module.isEnabled()) {
            if (module.weather.is("Snow")) {
                cir.setReturnValue(true);
            }
        }
    }
}
