package dev.acedia.mcsrpractice.seed;

import dev.acedia.mcsrpractice.seed.world.WorldSeeds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.PiglinEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.LootTables;
import net.minecraft.loot.context.LootContext;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.PersistentState;

import java.util.List;
import java.util.Random;

/**
 * ピグリンの交易の乱数を、ワールドごとに決まった並びにする。
 *
 * <pre>
 * - バニラは交易品を世界の乱数(world.random)で決めるので、同じシードでも毎回違う。
 *   ここでは「このワールドで何回目の交易か」と、ネザーのシードから乱数を作る(PiglinBrainMixin で差し替え)。
 *   どのピグリンと交易しても、k 回目の交易品は同じになる
 * - 何回交易したかはワールドに保存する(data/mcsrpractice_barter.dat)。クイックロードでは、セーブした時の回数に戻す
 * - SeedPicker の「黒曜石の最低保証」「交易の最低保証」は、同じ並びで「手に入る金を全部交易したら、何がいくつ出るか」を数える(simulateAll)
 * - 並びを決まったものにするのは、SeedPicker から遊んだワールドで、条件に黒曜石か交易の最低保証が入っていたときだけ。
 *   ワールドを作るときに mcsrpractice_seeds.json に fixed_barter: true を書き、それがあるワールドだけ差し替える。ほかはバニラのまま
 * </pre>
 */
public final class BarterRandom {
    private BarterRandom() {
    }

    private static final String ID = "mcsrpractice_barter";

    /** 耐火ポーション(飲む・スプラッシュをまとめて数える名前) */
    public static final String FIRE_RESISTANCE = "fire_resistance";

    /** 交易の最低保証で数えるもの {こだわりのキー, アイテムの id(耐火ポーションは飲む・スプラッシュの両方), 画面の名前} */
    public static final String[][] ITEMS = {
            {"barter_ender_pearl", "minecraft:ender_pearl", "エンダーパール"},
            {"barter_string", "minecraft:string", "糸"},
            {"barter_crying_obsidian", "minecraft:crying_obsidian", "泣く黒曜石"},
            {"barter_glowstone_dust", "minecraft:glowstone_dust", "グロウストーンダスト"},
            {"barter_fire_resistance", FIRE_RESISTANCE, "耐火ポーション"},
            {"barter_soul_sand", "minecraft:soul_sand", "ソウルサンド"},
            {"barter_gravel", "minecraft:gravel", "砂利"}};

    /** このワールドで交易の並びを決まったものにするか(SeedPicker から遊んだワールドで、条件に交易の最低保証があったとき) */
    public static boolean active(MinecraftServer server) {
        try {
            com.google.gson.JsonObject r = WorldSeeds.record(server);
            return r != null && r.has("fixed_barter") && r.get("fixed_barter").getAsBoolean();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** 条件の JSON に、交易に頼る最低保証(黒曜石・交易の最低保証)が 1 以上で入っているか */
    public static boolean needsFixed(com.google.gson.JsonElement e) {
        if (e == null) {
            return false;
        }
        if (e.isJsonArray()) {
            for (com.google.gson.JsonElement x : e.getAsJsonArray()) {
                if (needsFixed(x)) {
                    return true;
                }
            }
            return false;
        }
        if (!e.isJsonObject()) {
            return false;
        }
        for (java.util.Map.Entry<String, com.google.gson.JsonElement> en : e.getAsJsonObject().entrySet()) {
            String k = en.getKey();
            com.google.gson.JsonElement v = en.getValue();
            if ((k.equals("min_obsidian_guaranteed") || k.startsWith("barter_")) && v.isJsonPrimitive()) {
                try {
                    if (v.getAsInt() > 0) {
                        return true;
                    }
                } catch (RuntimeException ignored) {
                    // 数でなければ数えない
                }
            }
            if (needsFixed(v)) {
                return true;
            }
        }
        return false;
    }

    /** k 回目の交易の乱数(ネザーのシードと k から、ばらけるように混ぜる) */
    public static Random random(long netherSeed, long k) {
        long z = netherSeed + 0x9E3779B97F4A7C15L * (k + 1);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return new Random(z ^ (z >>> 31));
    }

    /** 交易1回分の乱数(サーバースレッド)。回数を1つ進めて保存する */
    public static Random next(ServerWorld world) {
        MinecraftServer server = world.getServer();
        Count c = count(server);
        long k = c.n++;
        c.markDirty();
        return random(netherSeed(server), k);
    }

    public static long index(MinecraftServer server) {
        return count(server).n;
    }

    public static void setIndex(MinecraftServer server, long n) {
        Count c = count(server);
        c.n = Math.max(0, n);
        c.markDirty();
    }

    private static long netherSeed(MinecraftServer server) {
        try {
            return WorldSeeds.current(server).nether;
        } catch (RuntimeException e) {
            return server.getSaveProperties().getGeneratorOptions().getSeed();
        }
    }

    private static Count count(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(Count::new, ID);
    }

    /** 1回分の交易品(バニラの PiglinBrain.getBarteredItem と同じ作り方で、乱数だけ渡したもの) */
    public static List<ItemStack> barter(ServerWorld world, PiglinEntity piglin, Random random) {
        LootTable table = world.getServer().getLootManager().getTable(LootTables.PIGLIN_BARTERING_GAMEPLAY);
        return table.generateLoot(new LootContext.Builder(world)
                .parameter(LootContextParameters.THIS_ENTITY, piglin)
                .random(random)
                .build(LootContextTypes.BARTER));
    }

    /** 最初の trades 回の交易で出る item の数(ネザーのシード netherSeed のワールド) */
    public static int simulate(ServerWorld world, long netherSeed, int trades, String item) {
        return simulateAll(world, netherSeed, trades).getOrDefault(item, 0);
    }

    /** 最初の trades 回の交易で出るもの全部(アイテムの id → 数。耐火ポーションは FIRE_RESISTANCE にもまとめる) */
    public static java.util.Map<String, Integer> simulateAll(ServerWorld world, long netherSeed, int trades) {
        java.util.Map<String, Integer> out = new java.util.TreeMap<>();
        PiglinEntity piglin = EntityType.PIGLIN.create(world);
        if (piglin == null) {
            return out;
        }
        for (int k = 0; k < trades; k++) {
            for (ItemStack s : barter(world, piglin, random(netherSeed, k))) {
                out.merge(net.minecraft.util.registry.Registry.ITEM.getId(s.getItem()).toString(), s.getCount(), Integer::sum);
                if ((s.getItem() == net.minecraft.item.Items.POTION || s.getItem() == net.minecraft.item.Items.SPLASH_POTION)
                        && (net.minecraft.potion.PotionUtil.getPotion(s) == net.minecraft.potion.Potions.FIRE_RESISTANCE
                        || net.minecraft.potion.PotionUtil.getPotion(s) == net.minecraft.potion.Potions.LONG_FIRE_RESISTANCE)) {
                    out.merge(FIRE_RESISTANCE, s.getCount(), Integer::sum);
                }
            }
        }
        return out;
    }

    private static final class Count extends PersistentState {
        long n;

        Count() {
            super(ID);
        }

        @Override
        public void fromTag(CompoundTag tag) {
            n = tag.getLong("trades");
        }

        @Override
        public CompoundTag toTag(CompoundTag tag) {
            tag.putLong("trades", n);
            return tag;
        }
    }
}
