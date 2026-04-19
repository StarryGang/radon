package radon.mixin;

import radon.Radon;
import radon.event.events.AttackEvent;
import radon.event.events.BlockBreakingEvent;
import radon.event.events.PostItemUseEvent;
import radon.event.events.PreItemUseEvent;
import radon.event.events.TickEvent;
import radon.manager.EventManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
public final class MinecraftClientMixin {
    @Shadow
    @Nullable
    public ClientWorld world;

    @Shadow
    private int itemUseCooldown;

    @Inject(method = "tick", at = @At("HEAD"))
    private void radon$onTick(CallbackInfo ci) {
        if (Radon.INSTANCE == null || world == null) {
            return;
        }

        Radon.INSTANCE.tickClient();
        EventManager.b(new TickEvent());
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void radon$onItemUseHead(CallbackInfo ci) {
        if (Radon.INSTANCE == null) {
            return;
        }

        PreItemUseEvent event = new PreItemUseEvent(itemUseCooldown);
        EventManager.b(event);
        itemUseCooldown = event.cooldown;
        if (event.isCancelled()) {
            ci.cancel();
        }
    }

    @Inject(method = "doItemUse", at = @At("RETURN"), cancellable = true)
    private void radon$onItemUseReturn(CallbackInfo ci) {
        if (Radon.INSTANCE == null) {
            return;
        }

        PostItemUseEvent event = new PostItemUseEvent(itemUseCooldown);
        EventManager.b(event);
        itemUseCooldown = event.cooldown;
        if (event.isCancelled()) {
            ci.cancel();
        }
    }

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void radon$onAttack(CallbackInfoReturnable<Boolean> cir) {
        if (Radon.INSTANCE == null) {
            return;
        }

        AttackEvent event = new AttackEvent();
        EventManager.b(event);
        if (event.isCancelled()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void radon$onHandleBlockBreaking(boolean breaking, CallbackInfo ci) {
        if (Radon.INSTANCE == null) {
            return;
        }

        BlockBreakingEvent event = new BlockBreakingEvent();
        EventManager.b(event);
        if (event.isCancelled()) {
            ci.cancel();
        }
    }

    @Inject(method = "getWindowTitle", at = @At("HEAD"), cancellable = true)
    private void radon$getWindowTitle(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue("Radon | 1.21.4");
    }
}
