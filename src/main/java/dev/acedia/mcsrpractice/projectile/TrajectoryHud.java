package dev.acedia.mcsrpractice.projectile;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.state.HudLayout;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 全モード共通: ホットバーの右に撃つアイテムのアイコンと飛距離(水平)。投げた後は、実際に飛ぶ飛距離(TrajectoryPredictor.thrown)。
 * 詳細モード: 画面右上(F3表示中は右下)に数値一式。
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

        // HUD配置: 飛距離・ハング・エンド埋まりの文字はまとめて動かす
        if (HudLayout.begin(HudLayout.Element.DISTANCE)) {
            try {
        // ホットバーの右: 撃つアイテムのアイコンと飛距離(水平)。照準付近には何も出さない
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
                tx = tr.drawWithShadow(matrices, " " + Math.round(pred.entityHitChance * 100) + "%", tx, y + 4,
                        (c[0] << 16) | (c[1] << 8) | c[2]);
            }
            String rest = "";
            if (PracticeConfig.enableHang && p.kind == ProjectileKind.ENDER_PEARL && p.hangs()) {
                rest += " " + Lang.t("§dハング");
            }
            if (!rest.isEmpty()) {
                tr.drawWithShadow(matrices, rest, tx, y + 4, 0xFFFFFF);
            }
        }

        // ハング中のパール: ホットバー右の1段上に数と、解除に必要な描画距離の目安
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
            if (!trajectory && pred.active && pred.kind == ProjectileKind.ENDER_PEARL) {
                List<String> hangLines = new ArrayList<>();
                addHangLines(hangLines, pred);
                int hy = sh - 19;
                for (String line : hangLines) {
                    tr.drawWithShadow(matrices, line, sw / 2 + 91 + 6, hy, 0xFFFFFF);
                    hy -= 10;
                }
            }
            if (hanging > 0) {
                String s = Lang.t("§dハング中 ×%s", hanging);
                int release = maxD < 0 ? -1 : PearlHang.releaseDistance(maxD);
                if (release >= 0) {
                    s += " " + Lang.t("§7解除: 描画距離 %s 以上", release);
                }
                tr.drawWithShadow(matrices, s, sw / 2 + 91 + 6, sh - 31, 0xFFFFFF);
            }
        }

            } finally {
                HudLayout.end();
            }
        }

        // 右上パネル: 詳細モードの数値
        List<String> lines = new ArrayList<>();
        if (trajectory && PracticeConfig.trajPanel && pred.active) {
            addDetailLines(lines, pred);
        }
        if (lines.isEmpty()) {
            return;
        }
        int width = 0;
        for (String s : lines) {
            width = Math.max(width, tr.getWidth(s));
        }
        if (!HudLayout.begin(HudLayout.Element.PANEL)) {
            return;
        }
        try {
            int x = sw - width - 4;
            int y = mc.options.debugEnabled ? sh - 60 - lines.size() * 10 : 4;
            for (String s : lines) {
                tr.drawWithShadow(matrices, s, x, y, 0xFFFFFF);
                y += 10;
            }
        } finally {
            HudLayout.end();
        }
    }

    private static String entityName(String key) {
        return key == null ? Lang.t("エンティティ") : I18n.translate(key);
    }

    private static void addDetailLines(List<String> lines, TrajectoryPredictor pred) {
        String src = Lang.t(pred.state.source == ThrowerState.Source.SERVER ? "サーバー" : "§eクライアント推定");
        String head = Lang.t("§b軌道予測: §f%s", Lang.t(pred.kind.label));
        if (!Float.isNaN(pred.pull)) {
            head += " " + Lang.t("§7引き %s", (pred.pull >= 1.0F ? "§a" : "§e") + Math.round(pred.pull * 100) + "%");
        }
        if (pred.paths.size() > 1) {
            head += " §7×" + pred.paths.size();
        }
        if (pred.coolingDown) {
            head += " " + Lang.t("§cクールダウン中");
        }
        lines.add(head);
        lines.add(Lang.t("§7入力: %s", src));

        if (!Double.isNaN(pred.desync)) {
            String color = pred.desync < 1.0E-6 ? "§a" : "§e";
            lines.add(Lang.t("§7位置ずれ(C-S): %s", color + f3(pred.desync)));
        }

        TrajectoryPath p = pred.main();
        if (p.end == TrajectoryPath.End.PORTAL) return;
        if (!p.landed()) {
            lines.add(Lang.t("§c着弾なし: %s (%s tick)", Lang.t(p.end.label), p.ticks));
            return;
        }
        Vec3d feet = pred.state.feetPos();
        Vec3d lp = p.landingPos();
        if (p.hitEntity()) {
            lines.add(Lang.t("§c命中: %s", entityName(p.hitEntityKey))
                    + (Double.isNaN(pred.entityHitChance) ? "" : " " + Lang.t("§7(乱数込みで %s%%)", Math.round(pred.entityHitChance * 100))));
        }
        lines.add(Lang.t("§7着弾まで: §f%s tick §7(%s s)", p.ticks, f2(p.ticks / 20.0D)));
        lines.add(Lang.t("§7水平 §f%s §7/ 高低差 §f%s", f2(horizontal(feet, lp)), signed(lp.y - feet.y)));
        String label = Lang.t(pred.kind == ProjectileKind.ENDER_PEARL ? "テレポート先" : "着弾点");
        lines.add("§7" + label + ": §f" + f2(lp.x) + ", " + f2(lp.y) + ", " + f2(lp.z));

        if (pred.noInertia != null && pred.noInertia.landed()) {
            Vec3d np = pred.noInertia.landingPos();
            double shift = lp.distanceTo(np);
            double dh = horizontal(feet, lp) - horizontal(feet, np);
            lines.add(Lang.t("§7慣性: 着弾点 §f%s §7移動 (水平 %s)", f2(shift), signed(dh)));
        } else if (pred.kind == ProjectileKind.CROSSBOW_ARROW) {
            lines.add(Lang.t("§7慣性: クロスボウは加算されない"));
        }
        addHangLines(lines, pred);
        Vec3d v = pred.state.velocity;
        lines.add(Lang.t("§7速度: %s, %s, %s", f3(v.x), f3(v.y), f3(v.z)) + " " + Lang.t(pred.state.onGround ? "§a接地" : "§e空中"));

        if (!Double.isNaN(pred.spreadRms)) {
            lines.add(Lang.t("§7ばらつき: §f半径 %s §7(95%%) / ±%s (RMS)", f2(pred.spreadRadius), f2(pred.spreadRms)));
            if (pred.regions.size() > 1) {
                StringBuilder sb = new StringBuilder(Lang.t("§7着弾面: §e%s箇所", pred.regions.size()) + " §7(");
                for (int i = 0; i < pred.regions.size(); i++) {
                    if (i > 0) {
                        sb.append(" / ");
                    }
                    sb.append(Math.round(pred.regions.get(i).fraction * 100)).append('%');
                }
                lines.add(sb.append(')').toString());
            }
        }
    }

    private static void addHangLines(List<String> lines, TrajectoryPredictor pred) {
        if (!PracticeConfig.enableHang || pred.kind != ProjectileKind.ENDER_PEARL || pred.main() == null) return;
        TrajectoryPath p = pred.main();
        if (p.hangs()) {
            lines.add(Lang.t("§dパールハング: §f%s tick 目に止まる(今の描画距離)", p.hangTick));
        } else if (pred.hangRenderDistance >= 0) {
            lines.add(Lang.t("§dパールハング: §f描画距離 %s 以下", pred.hangRenderDistance));
        }
    }

    private static double horizontal(Vec3d a, Vec3d b) {
        double dx = b.x - a.x;
        double dz = b.z - a.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static String f1(double d) {
        return String.format(Locale.ROOT, "%.1f", d);
    }

    private static String f2(double d) {
        return String.format(Locale.ROOT, "%.2f", d);
    }

    private static String f3(double d) {
        return String.format(Locale.ROOT, "%.3f", d);
    }

    private static String signed(double d) {
        return String.format(Locale.ROOT, "%+.2f", d);
    }
}
