package dev.acedia.mcsrpractice.projectile;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.state.HudLayout;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

/**
 * ホットバーの右に、撃つアイテムのアイコンと飛距離(水平)。投げた後は、実際に飛ぶ飛距離(TrajectoryPredictor.thrown)。
 * その上に、これから投げるパールのハングと、ハング中のパールの数。
 */
public final class TrajectoryHud {
    private TrajectoryHud() {
    }

    public static void render(MatrixStack matrices) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.options.hudHidden) {
            return;
        }
        TrajectoryPredictor pred = TrajectoryPredictor.INSTANCE;
        boolean trajectory = PracticeConfig.trajectory && PracticeConfig.isEnabled(pred.kind);
        TextRenderer tr = mc.textRenderer;
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();

        // HUD配置: 飛距離・ハングの文字はまとめて動かす
        if (HudLayout.begin(HudLayout.Element.DISTANCE)) {
            try {
        // ホットバーの右: 撃つアイテムのアイコンと飛距離(水平)。照準付近には何も出さない
        boolean distance = PracticeConfig.showDistance && (pred.thrown != null || trajectory && pred.active);
        if (PracticeConfig.showDistance && pred.thrown != null) {
            // 投げた後: 実際に飛ぶ飛距離
            int x = sw / 2 + 91 + 6;
            int y = sh - 19;
            mc.getItemRenderer().renderGuiItemIcon(pred.thrownIcon, x, y);
            double d = pred.thrown.distance();
            tr.drawWithShadow(matrices, Double.isNaN(d) ? "§7-" : "§f" + f1(d), x + 18, y + 4, 0xFFFFFF);
        } else if (trajectory && PracticeConfig.showDistance && pred.active) {
            TrajectoryPath p = pred.main();
            int x = sw / 2 + 91 + 6;
            int y = sh - 19;
            mc.getItemRenderer().renderGuiItemIcon(pred.icon, x, y);
            String s = p.landed() ? "§f" + f1(horizontal(pred.state.feetPos(), p.landingPos())) : "§7-";
            int tx = x + 18;
            tx = tr.drawWithShadow(matrices, s, tx, y + 4, 0xFFFFFF);
            if (!Double.isNaN(pred.entityHitChance)) {
                // 枠と同じ色(低い = 黄色 → 高い = 赤)
                int[] c = TrajectoryRenderer.entityColor(pred.entityHitChance);
                tr.drawWithShadow(matrices, " " + Math.round(pred.entityHitChance * 100) + "%", tx, y + 4,
                        (c[0] << 16) | (c[1] << 8) | c[2]);
            }
        }

        // これから投げるパールのハングと、ハング中のパールの数・解除に必要な描画距離の目安
        if (PracticeConfig.enableHang) {
            int hanging = 0;
            int maxD = -1;
            ProjectileTracker.TickingSnapshot snap = TrajectoryPredictor.snapshotFor(mc);
            for (ProjectileTracker.Flight f : pred.confirmed) {
                if (f.kind == ProjectileKind.ENDER_PEARL && f.hanging && f.currentPos != null) {
                    hanging++;
                    if (snap != null) {
                        int d = Math.max(Math.abs((MathHelper.floor(f.currentPos.x) >> 4) - snap.playerChunkX),
                                Math.abs((MathHelper.floor(f.currentPos.z) >> 4) - snap.playerChunkZ));
                        maxD = Math.max(maxD, d);
                    }
                }
            }
            // 飛距離を出しているときは、その上の段に
            int hy = distance ? sh - 31 : sh - 19;
            String hang = pred.active ? hangLine(pred) : null;
            if (hang != null) {
                hy = hangText(matrices, tr, hang, sw, sh, hy) - 12;
            }
            hy = Math.min(hy, sh - 31);
            if (hanging > 0) {
                String s = Lang.t("§dハング中 ×%s", hanging);
                int release = maxD < 0 ? -1 : PearlHang.releaseDistance(maxD);
                if (release >= 0) {
                    s += " " + Lang.t("§7解除: 描画距離 %s 以上", release);
                }
                hangText(matrices, tr, s, sw, sh, hy);
            }
        }
            } finally {
                HudLayout.end();
            }
        }
    }

    /** ホットバーの右に描く。画面の右からはみ出すときは、満腹度の上で右端にそろえる。描いた高さを返す */
    private static int hangText(MatrixStack matrices, TextRenderer tr, String s, int sw, int sh, int y) {
        int x = sw / 2 + 91 + 6;
        int right = sw - 2 - tr.getWidth(s);
        if (x > right) {
            x = right;
            y = Math.min(y, sh - 51);
        }
        tr.drawWithShadow(matrices, s, x, y, 0xFFFFFF);
        return y;
    }

    /** これから投げるパールのハング。止まらず、止まる描画距離もなければ null */
    private static String hangLine(TrajectoryPredictor pred) {
        if (pred.kind != ProjectileKind.ENDER_PEARL || pred.main() == null) {
            return null;
        }
        TrajectoryPath p = pred.main();
        if (p.hangs()) {
            return Lang.t("§dパールハング: §f%s tick 目に止まる", p.hangTick);
        }
        return pred.hangRenderDistance >= 0 ? Lang.t("§dパールハング: §f描画距離 %s 以下", pred.hangRenderDistance) : null;
    }

    private static double horizontal(Vec3d a, Vec3d b) {
        double dx = b.x - a.x;
        double dz = b.z - a.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static String f1(double d) {
        return String.format(Locale.ROOT, "%.1f", d);
    }
}
