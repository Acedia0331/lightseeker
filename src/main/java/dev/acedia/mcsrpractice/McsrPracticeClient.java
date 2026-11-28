package dev.acedia.mcsrpractice;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.fabricmc.api.ClientModInitializer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class McsrPracticeClient implements ClientModInitializer {
    public static final String MOD_ID = "mcsrpractice";
    public static final Logger LOGGER = LogManager.getLogger("lightseeker");

    @Override
    public void onInitializeClient() {
        PracticeConfig.load();
        dev.acedia.mcsrpractice.seed.SeedPicker.game();
        LOGGER.info("lightseeker loaded (practice only - never use in verified runs)");
    }
}
