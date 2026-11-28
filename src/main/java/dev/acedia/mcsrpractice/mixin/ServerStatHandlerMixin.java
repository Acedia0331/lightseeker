package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.record.RunRecorder;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.stat.ServerStatHandler;
import net.minecraft.stat.Stat;
import net.minecraft.stat.StatHandler;
import net.minecraft.stat.StatType;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * バニラの統計(採掘・クラフト・使用・拾った・倒した など)が増えた瞬間を記録する。
 * 統計は全部ここを通るので、1か所のフックで済む。毎tick増える custom 統計(プレイ時間など)は除く。
 */
@Mixin(ServerStatHandler.class)
public abstract class ServerStatHandlerMixin extends StatHandler {
    @Inject(method = "setStat", at = @At("HEAD"), require = 0)
    private void mcsrpractice$onSetStat(PlayerEntity player, Stat<?> stat, int value, CallbackInfo ci) {
        try {
            int delta = value - this.getStat(stat);
            if (delta == 0) {
                return;
            }
            StatType<?> type = stat.getType();
            Identifier typeId = Registry.STAT_TYPE.getId(type);
            if (typeId == null) {
                return;
            }
            String t = typeId.getPath();
            Identifier valueId = mcsrpractice$valueId(stat);
            String v = valueId == null ? "?" : valueId.getPath();
            if ("custom".equals(t)) {
                if (!"deaths".equals(v)) {
                    return;
                }
            } else if (!("mined".equals(t) || "crafted".equals(t) || "used".equals(t) || "broken".equals(t)
                    || "picked_up".equals(t) || "dropped".equals(t) || "killed".equals(t) || "killed_by".equals(t))) {
                return;
            }
            RunRecorder.INSTANCE.serverEvent("stat", t + ":" + v, String.valueOf(delta), "");
        } catch (RuntimeException ignored) {
            // 記録できなくてもゲームは止めない
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Identifier mcsrpractice$valueId(Stat<?> stat) {
        Registry reg = stat.getType().getRegistry();
        return reg.getId(stat.getValue());
    }
}
