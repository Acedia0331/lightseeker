package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.Lang;
import java.util.*;

/** UIに種類と説明を渡す。未知の種類は黙って通さない。 */
public final class ConditionRegistry {
    private static final Map<String, SeedCondition> ALL = new LinkedHashMap<>();

    static {
        for (SeedCondition c :
                new SeedCondition[] {
                    new OverworldEntryCondition(),
                    new VillageDetailCondition(),
                    new BuriedTreasureDetailCondition(),
                    new ShipwreckDetailCondition(),
                    new DesertPyramidDetailCondition(),
                    new RuinedPortalCompletableCondition(),
                    new SpawnBiomeCondition(),
                    new LavaSourceNearCondition(),
                    new BastionCondition(),
                    new BastionDetailCondition(),
                    new BastionObsidianCondition(),
                    new FortressCondition(),
                    new FortressFirstCondition(),
                    new DivineFossilCondition(),
                    new NetherBiomeCondition(),
                    new EndSpikesCondition(),
                    new EndSpawnBuriedCondition(),
                    new EndDragonCondition(),
                    new TreasureCondition(),
                    new PortalCondition(),
                    // 画面の「目当て」が作る条件
                    new GoalsCondition(dev.acedia.mcsrpractice.seed.SeedDimension.OVERWORLD),
                    new GoalsCondition(dev.acedia.mcsrpractice.seed.SeedDimension.NETHER)
                }) ALL.put(c.type(), c);
    }

    public static void validateFields(String type, com.google.gson.JsonObject rule) {
        java.util.Set<String> allowed =
                new java.util.HashSet<>(
                        java.util.Arrays.asList(
                                "type",
                                "from",
                                "within_chunks",
                                "min_chunks",
                                "metric",
                                "within_blocks",
                                "min_blocks",
                                "optional_note"));
        String extra = "";
        switch (type) {
            case "ow_entry":
            case "bastion":
                extra = "kind,kinds";
                break;
            case "village_detail":
                extra = "kind,kinds,min_iron,min_beds,min_items";
                break;
            case "buried_treasure_detail":
            case "desert_pyramid_detail":
                extra = "min_iron,min_tnt,min_items";
                break;
            case "shipwreck_detail":
                extra = "orientation,portion,beached,map_chest,iron_chest,min_iron,min_items";
                break;
            case "ruined_portal_completable":
                extra = "methods,ignite";
                break;
            case "spawn_biome":
            case "nether_biome_at":
                extra = "biome,biomes";
                if (!rule.has("biome") && !rule.has("biomes"))
                    throw new IllegalArgumentException(Lang.t("%s: biomeまたはbiomesを指定してください。", type));
                break;
            case "lava_source_near":
                extra = "kind,kinds,min_lava_sources,exposed_only";
                break;
            case "bastion_detail":
                extra =
                        "kind,kinds,min_iron,min_items,min_triple,max_triple,min_chests,max_chests,min_gold_blocks,max_gold_blocks,min_gold_ingots,left_triple,rampart_combination,ramparts,gaps,min_good_gaps,max_good_gaps,min_upper_gold_blocks,min_lower_gold_blocks,required_templates";
                break;
            case "bastion_obsidian":
                extra = "min_obsidian,max_gold,min_probability";
                break;
            case "fortress_first":
                extra = "margin_chunks,allow_no_bastion";
                break;
            case "divine_fossil":
                extra = "min_x,max_x";
                break;
            case "end_spikes":
                extra = "max_guarded,min_guarded,spikes,near_spawn_count,near_spawn_max_height";
                break;
            case "end_spawn_buried":
                extra = "min_blocks,max_blocks,tops";
                break;
            case "end_dragon":
                extra = "side,zero_heights,path";
                break;
            case "goals_overworld":
            case "goals_nether":
                extra = "goals"; // 目当ての中身は GoalsCondition.validate で確かめる
                break;
            default:
                break;
        }
        allowed.addAll(java.util.Arrays.asList(extra.split(",")));
        for (java.util.Map.Entry<String, com.google.gson.JsonElement> e : rule.entrySet())
            if (!allowed.contains(e.getKey()))
                throw new IllegalArgumentException(Lang.t("%s: 対応していないパラメータです: %s", type, e.getKey()));
    }

    public static SeedCondition get(String type) {
        SeedCondition c = ALL.get(type);
        if (c == null) throw new IllegalArgumentException(Lang.t("条件の種類が見つかりません: %s", type));
        return c;
    }

    public static Collection<SeedCondition> all() {
        return Collections.unmodifiableCollection(ALL.values());
    }

    private ConditionRegistry() {}
}
