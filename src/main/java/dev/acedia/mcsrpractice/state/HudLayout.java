package dev.acedia.mcsrpractice.state;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.config.PracticeConfig.DisplayLevel;
import net.minecraft.client.MinecraftClient;

/**
 * HUD の配置。各表示は今まで通りの場所(初期位置)を計算して描き、その前後をここで挟んで
 * 「初期位置からのずれ」だけ平行移動する(RenderSystem の行列なので、文字・塗り・アイテムのアイコンが全部一緒に動く)。
 * ずれは HUD配置エディタ(gui/ui/HudEditorScreen)で決め、config の hud.<id> = dx,dy に保存する。
 * 画面の大きさが変わっても、初期位置の枠が画面からはみ出さないように詰める。
 */
public final class HudLayout {
    /** 動かせる表示。rect = 初期位置の枠 {x, y, 幅, 高さ}(エディタで掴む範囲。中身の大きさは場面で変わるので目安) */
    public enum Element {
        STRIP("strip", "アイコン列"),
        DISTANCE("distance", "飛距離・パール"),
        MISSION("mission", "目標の丸"),
        WAVE("wave", "One Cycleの判定");

        public final String id;
        public final String label;

        Element(String id, String label) {
            this.id = id;
            this.label = label;
        }

        /** この表示を出す設定が1つでも ON か */
        public boolean enabled() {
            switch (this) {
                case STRIP:
                    return PracticeConfig.eyeCertainty || PracticeConfig.boatSyncCheck || PracticeConfig.boatMeasure && PracticeConfig.boatAngleCheck
                            || PracticeConfig.boatCorrectionShown() || PracticeConfig.fireMode == DisplayLevel.ICON
                            || PracticeConfig.attackMode == DisplayLevel.ICON || PracticeConfig.breakMode == DisplayLevel.ICON
                            || PracticeConfig.piglinDisplay && PracticeConfig.piglinAdmireLine
                            || PracticeConfig.silverfishFinder && PracticeConfig.finderStrip;
                case DISTANCE:
                    return PracticeConfig.trajectory && PracticeConfig.showDistance || PracticeConfig.enableHang;
                case MISSION:
                    return PracticeConfig.missionHud && dev.acedia.mcsrpractice.mission.MissionManager.INSTANCE.mission().active;
                case WAVE:
                default:
                    return PracticeConfig.damageWave;
            }
        }

        public int[] defaultRect(int sw, int sh) {
            switch (this) {
                case STRIP:
                    return new int[]{sw / 2 - 91 - 6 - 100, sh - 27, 100, 27};
                case DISTANCE:
                    return new int[]{sw / 2 + 91 + 4, sh - 45, 110, 43};
                case MISSION:
                    return new int[]{sw - 54, 2, 52, 13};
                case WAVE:
                default:
                    return new int[]{sw / 2 - 92, sh - 86, 83, 36};
            }
        }
    }

    /** エディタを開いている間は、本物の表示を止める(エディタが見本を描く) */
    public static volatile boolean editing;

    private HudLayout() {
    }

    /** 今の配置での枠 {x, y, 幅, 高さ}(画面内に収める) */
    public static int[] rect(Element e, int sw, int sh) {
        int[] d = e.defaultRect(sw, sh);
        int[] off = PracticeConfig.hudOffsets.get(e.id);
        int x = d[0] + (off == null ? 0 : off[0]);
        int y = d[1] + (off == null ? 0 : off[1]);
        x = Math.max(0, Math.min(sw - d[2], x));
        y = Math.max(0, Math.min(sh - d[3], y));
        return new int[]{x, y, d[2], d[3]};
    }

    /** 表示を描く前に呼ぶ。描かない場合は false(エディタ中)。true なら必ず end() を呼ぶ */
    public static boolean begin(Element e) {
        if (editing) {
            return false;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        int[] d = e.defaultRect(sw, sh);
        int[] r = rect(e, sw, sh);
        RenderSystem.pushMatrix();
        RenderSystem.translatef(r[0] - d[0], r[1] - d[1], 0.0F);
        return true;
    }

    public static void end() {
        RenderSystem.popMatrix();
    }

    public static void setOffset(Element e, int dx, int dy) {
        if (dx == 0 && dy == 0) {
            PracticeConfig.hudOffsets.remove(e.id);
        } else {
            PracticeConfig.hudOffsets.put(e.id, new int[]{dx, dy});
        }
    }
}
