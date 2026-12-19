package io.github.sudabake.storagegel.mixin;

import com.simibubi.create.content.kinetics.fan.AirCurrent;
import io.github.sudabake.storagegel.FanBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe a completed current tick, without replacing Create's entity or belt handlers. */
@Mixin(value=AirCurrent.class,remap=false)
abstract class AirCurrentMixin {
    @Inject(method="tick",at=@At("TAIL"),require=1)
    private void storagegel$afterWind(CallbackInfo ci) {
        FanBridge.accept((AirCurrent)(Object)this);
    }
}
