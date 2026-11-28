package dev.acedia.mcsrpractice.state;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.KeyBinds;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.LiteralText;

/** 状態表示(②③④⑤⑥)と記録(⑧⑨)の毎tickの更新。MinecraftClientMixin から呼ばれる */
public final class StateTracker {
    private StateTracker() {
    }

    public static void tick(MinecraftClient mc) {
        while (dev.acedia.mcsrpractice.KeyBinds.OPEN_REVIEW.wasPressed()) {
            if (mc.currentScreen == null) {
                mc.openScreen(dev.acedia.mcsrpractice.gui.ui.PracticeUi.openCard(null, "practicelog"));
            }
        }
        while (dev.acedia.mcsrpractice.KeyBinds.ROUTE_MODE.wasPressed()) {
            dev.acedia.mcsrpractice.record.RouteRenderer.toggle();
            if (mc.player != null) {
                mc.player.sendMessage(new LiteralText(Lang.t("§b移動ルートの表示: §f%s", PracticeConfig.routeShow ? "ON" : "OFF")), true);
            }
        }
        while (KeyBinds.MEASURE_MODE.wasPressed()) {
            // 測量方法(通常 / ボート測量)の切り替え
            PracticeConfig.boatMeasure = !PracticeConfig.boatMeasure;
            PracticeConfig.save();
            if (mc.player != null) {
                mc.player.sendMessage(new LiteralText(Lang.t("§b測量方法: §f%s", Lang.t(PracticeConfig.boatMeasure ? "ボート測量" : "通常"))), true);
            }
        }
        while (KeyBinds.SLOW_MOTION.wasPressed()) {
            dev.acedia.mcsrpractice.speed.GameSpeed.toggle(mc);
        }
        while (KeyBinds.QUICK_SAVE.wasPressed()) {
            quick(mc, true);
        }
        while (KeyBinds.QUICK_LOAD.wasPressed()) {
            quick(mc, false);
        }
        while (KeyBinds.OPEN_MISSIONS.wasPressed()) {
            if (mc.currentScreen == null) {
                mc.openScreen(dev.acedia.mcsrpractice.gui.ui.PracticeUi.mission(null));
            }
        }
        dev.acedia.mcsrpractice.analysis.DamageWave.INSTANCE.clientTick(mc);
        dev.acedia.mcsrpractice.record.RunRecorder.INSTANCE.tick(mc);
        dev.acedia.mcsrpractice.record.RouteRenderer.tick(mc);
        dev.acedia.mcsrpractice.mission.MissionManager.INSTANCE.tick(mc);
        dev.acedia.mcsrpractice.analysis.SilverfishFinder.INSTANCE.worldChanged(mc.world);
        if (mc.player == null || mc.world == null) {
            return;
        }
        dev.acedia.mcsrpractice.analysis.BreakTracker.INSTANCE.tick(mc);
        dev.acedia.mcsrpractice.analysis.SilverfishFinder.INSTANCE.tick(mc);
        SyncMonitor.INSTANCE.tick(mc);
        GhostItems.INSTANCE.tick(mc);
        BoatEye.INSTANCE.tick(mc);
        if (PracticeConfig.anyInternals() || PracticeConfig.mobInvulnerability || PracticeConfig.invulTint) {
            Internals.INSTANCE.tick(mc);
        }
    }

    private static void quick(MinecraftClient mc, boolean save) {
        if (mc.player == null) {
            return;
        }
        if (!PracticeConfig.quickSaveEnabled) {
            mc.player.sendMessage(new LiteralText(Lang.t("§7クイックセーブ・ロードは設定で OFF になっています")), true);
            return;
        }
        if (mc.getServer() == null) {
            mc.player.sendMessage(new LiteralText(Lang.t("§cクイックセーブ・ロードはシングルプレイ専用です")), true);
            return;
        }
        if (save) {
            dev.acedia.mcsrpractice.save.QuickSave.requestSave(mc.getServer(), mc.player.getUuid());
        } else {
            dev.acedia.mcsrpractice.save.QuickSave.requestLoad(mc.getServer(), mc.player.getUuid());
        }
    }
}
