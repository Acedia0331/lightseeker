package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.analysis.PiglinMonitor;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.PiglinBrain;
import net.minecraft.entity.mob.PiglinEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Random;

/**
 * ピグリンが怒った原因と、交易した瞬間を記録する(サーバースレッド)。交易品の乱数をワールドごとに決まった並びにする(BarterRandom)。
 * ブロックを壊すと、クライアントも同じ処理をほぼ同時に通る。記録が混ざらないように、サーバーの側だけを見る
 */
@Mixin(PiglinBrain.class)
public abstract class PiglinBrainMixin {
    @Inject(method = "onGuardedBlockBroken", at = @At("HEAD"), require = 0)
    private static void mcsrpractice$guardedHead(PlayerEntity player, boolean blockOpen, CallbackInfo ci) {
        if (!player.world.isClient) {
            PiglinMonitor.INSTANCE.onGuardedBlock(blockOpen);
        }
    }

    @Inject(method = "onGuardedBlockBroken", at = @At("RETURN"), require = 0)
    private static void mcsrpractice$guardedReturn(PlayerEntity player, boolean blockOpen, CallbackInfo ci) {
        if (!player.world.isClient) {
            PiglinMonitor.INSTANCE.clearPending();
        }
    }

    @Inject(method = "onAttacked", at = @At("HEAD"), require = 0)
    private static void mcsrpractice$attackedHead(PiglinEntity piglin, LivingEntity target, CallbackInfo ci) {
        if (!piglin.world.isClient) {
            PiglinMonitor.INSTANCE.onAttacked();
        }
    }

    @Inject(method = "onAttacked", at = @At("RETURN"), require = 0)
    private static void mcsrpractice$attackedReturn(PiglinEntity piglin, LivingEntity target, CallbackInfo ci) {
        if (!piglin.world.isClient) {
            PiglinMonitor.INSTANCE.clearPending();
        }
    }

    @Inject(method = "becomeAngryWith", at = @At("HEAD"), require = 0)
    private static void mcsrpractice$angry(PiglinEntity piglin, LivingEntity target, CallbackInfo ci) {
        if (target instanceof PlayerEntity && !piglin.world.isClient) {
            PiglinMonitor.INSTANCE.onBecomeAngry(piglin);
        }
    }

    @Inject(method = "getBarteredItem", at = @At("RETURN"), require = 0)
    private static void lightseeker$barterDrawn(PiglinEntity piglin, CallbackInfoReturnable<List<ItemStack>> cir) {
        // Vanilla calls this from the adult + gold-ingot + drop-items branch only.
        List<ItemStack> items = cir.getReturnValue();
        if (piglin.isAdult() && items != null && !items.isEmpty()) PiglinMonitor.INSTANCE.onBarter(piglin, items);
    }

    /** 今交易品を決めているピグリン(getBarteredItem の間だけ。サーバースレッド) */
    private static PiglinEntity mcsrpractice$bartering;

    @Inject(method = "getBarteredItem", at = @At("HEAD"), require = 0)
    private static void mcsrpractice$barterHead(PiglinEntity piglin, CallbackInfoReturnable<List<ItemStack>> cir) {
        mcsrpractice$bartering = piglin;
    }

    @ModifyArg(method = "getBarteredItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/loot/context/LootContext$Builder;random(Ljava/util/Random;)Lnet/minecraft/loot/context/LootContext$Builder;"),
            require = 0)
    private static Random mcsrpractice$fixedBarter(Random vanilla) {
        PiglinEntity p = mcsrpractice$bartering;
        mcsrpractice$bartering = null;
        if (p == null || !(p.world instanceof net.minecraft.server.world.ServerWorld)
                || !dev.acedia.mcsrpractice.seed.BarterRandom.active(((net.minecraft.server.world.ServerWorld) p.world).getServer())) {
            return vanilla; // SeedPicker で交易の最低保証を使ったワールドだけ
        }
        try {
            return dev.acedia.mcsrpractice.seed.BarterRandom.next((net.minecraft.server.world.ServerWorld) p.world);
        } catch (RuntimeException e) {
            return vanilla;
        }
    }
}
