package dev.acedia.mcsrpractice.seed.verify;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.filter.VanillaStructures;

import net.minecraft.block.*;
import net.minecraft.block.entity.*;
import net.minecraft.inventory.*;
import net.minecraft.item.*;
import net.minecraft.loot.*;
import net.minecraft.loot.context.*;
import net.minecraft.nbt.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.*;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.chunk.*;

import java.util.*;

/** 構造物の必要チャンクだけを本物の生成器で生成し、チェストを開けずにルートを再現する。 */
public final class WorldInspector {
    private static void checkedChunk(ServerWorld world, int x, int z) { VerificationCancel.check(); world.getChunk(x, z); }
    /** チェストの中の1スタック(エンチャント付きも分かるように) */
    public static final class Stack {
        public final String id;
        public final int count;
        public final boolean smith;
        public final Map<String, Integer> enchantments;

        Stack(String id, int count, boolean smith, Map<String, Integer> enchantments) {
            this.id = id;
            this.count = count;
            this.smith = smith;
            this.enchantments = enchantments;
        }
    }

    public static final class Snapshot {
        /** チェストの中身をスタックごとに(エンチャントの判定用) */
        public final List<Stack> stacks = new ArrayList<>();
        public final Map<String, Integer> items = new TreeMap<>(), smithItems = new TreeMap<>();
        public final Set<BlockPos> obsidian = new HashSet<>(), lava = new HashSet<>();
        public final JsonArray pieces = new JsonArray(), chests = new JsonArray();
        public final List<PieceInfo> ramparts = new ArrayList<>(), parts = new ArrayList<>();
        public boolean present;
        public int beds, goldBlocks, chestBlocks;
        /** 干し草の俵と、村に最初からいるアイアンゴーレム(部品 village/common/iron_golem の数) */
        public int hayBales, ironGolems;
        /** 置かれている金ブロックのうち、トレジャーの宝物庫(bastion/treasure/bases/ の部品)の外のもの */
        public int goldOutsideVault;
        public boolean hasMapChest, hasIronChest, beached;
        public String shipTemplate = "";
        /** 最初の部品の箱と、向きを戻す回転(左右の判定用) */
        public BlockBox startBox;
        public net.minecraft.util.BlockRotation inverse = net.minecraft.util.BlockRotation.NONE;

        /**
         * ハウジングのレフトの塁壁: "none" | "single" | "triple"。
         * ハウジングの塁壁は2か所(向きを戻した座標で、入口側から z が小さい方と大きい方)。z が大きい方が変わる側で、
         * 部品 ramparts_0 = トリプル、ramparts_1 = シングル、ramparts_2 = 塁壁なし(シード 6・9・10 で確かめた。どちらを左と呼ぶかは見た目での確認はまだ)
         */
        public String housingLeft() {
            if (startBox == null) return "none";
            int oz = new BlockPos(startBox.getCenter()).rotate(inverse).getZ();
            PieceInfo far = null;
            int farZ = Integer.MIN_VALUE;
            for (PieceInfo r : ramparts) {
                int dz = new BlockPos(r.box.getCenter()).rotate(inverse).getZ() - oz;
                if (dz > farZ) {
                    farZ = dz;
                    far = r;
                }
            }
            if (far == null || ramparts.size() < 2) return "none";
            if (far.template.endsWith("ramparts_0")) return "triple";
            if (far.template.endsWith("ramparts_1")) return "single";
            return "none";
        }

        public int item(String id) {
            return items.getOrDefault(id, 0);
        }

        public JsonObject json() {
            JsonObject j = new JsonObject();
            j.add("items", dev.acedia.mcsrpractice.seed.SeedFiles.JSON.toJsonTree(items));
            j.add(
                    "smith_items",
                    dev.acedia.mcsrpractice.seed.SeedFiles.JSON.toJsonTree(smithItems));
            j.addProperty("beds", beds);
            j.addProperty("gold_blocks", goldBlocks);
            j.addProperty("chest_blocks", chestBlocks);
            j.addProperty("hay_bales", hayBales);
            j.addProperty("iron_golems", ironGolems);
            j.addProperty("lava_sources", lava.size());
            j.add("pieces", pieces);
            j.add("chests", chests);
            return j;
        }
    }

    public static final class PieceInfo {
        public final String template;
        public final BlockBox box;
        public int chests, gold, lanterns;

        public PieceInfo(String t, BlockBox b) {
            template = t;
            box = b;
        }

        public String rampartKind() {
            return chests >= 3 ? "triple" : chests == 2 ? "lantern" : "single";
        }
    }

    /** inspectと同じ順番・同じ範囲を生成し、存在だけを返す。中身の条件が無いネザー要塞用。 */
    public static boolean present(ServerWorld world, VanillaStructures.Hit hit) {
        if (world == null || hit.start == null)
            throw new IllegalStateException("段階3には生成済みの開始情報が必要です");
        BlockBox initial = hit.start.getBoundingBox();
        for (int cx = initial.minX >> 4; cx <= initial.maxX >> 4; cx++)
            for (int cz = initial.minZ >> 4; cz <= initial.maxZ >> 4; cz++) checkedChunk(world, cx, cz);
        if (!hit.start.hasChildren()) return false;
        BlockBox box = hit.start.getBoundingBox();
        if (box.maxX - box.minX > 1024 || box.maxZ - box.minZ > 1024)
            throw new IllegalArgumentException("構造物が検査範囲を超えています");
        for (int cx = box.minX >> 4; cx <= box.maxX >> 4; cx++)
            for (int cz = box.minZ >> 4; cz <= box.maxZ >> 4; cz++) checkedChunk(world, cx, cz);
        return true;
    }

    public static Snapshot inspect(ServerWorld world, VanillaStructures.Hit hit) {
        if (world == null || hit.start == null)
            throw new IllegalStateException("段階3には生成済みの開始情報が必要です");
        Snapshot s = new Snapshot();
        BlockBox initial = hit.start.getBoundingBox();
        for (int cx = initial.minX >> 4; cx <= initial.maxX >> 4; cx++)
            for (int cz = initial.minZ >> 4; cz <= initial.maxZ >> 4; cz++) checkedChunk(world, cx, cz);
        s.present = hit.start.hasChildren();
        if (!s.present) return s;
        BlockBox box = hit.start.getBoundingBox();
        List<PieceInfo> parts = new ArrayList<>();
        if (box.maxX - box.minX > 1024 || box.maxZ - box.minZ > 1024)
            throw new IllegalArgumentException("構造物が検査範囲を超えています");
        for (StructurePiece p : hit.start.getChildren()) {
            CompoundTag tag = p.getTag();
            String template = tag.getCompound("pool_element").getString("location");
            if (template.isEmpty()) template = tag.getString("Template");
            PieceInfo info = new PieceInfo(template, p.getBoundingBox());
            parts.add(info);
            s.parts.add(info);
            if (template.contains("/ramparts/") && !template.contains("treasure/"))
                s.ramparts.add(info);
            JsonObject j = new JsonObject();
            j.addProperty("template", template);
            j.addProperty("x", p.getBoundingBox().getCenter().getX());
            j.addProperty("z", p.getBoundingBox().getCenter().getZ());
            s.pieces.add(j);
            if (template.contains("village/common/iron_golem")) s.ironGolems++;
            if (template.contains("shipwreck/")) {
                s.shipTemplate = template;
                s.beached = tag.getBoolean("isBeached");
            }
        }
        for (int cx = box.minX >> 4; cx <= box.maxX >> 4; cx++)
            for (int cz = box.minZ >> 4; cz <= box.maxZ >> 4; cz++) checkedChunk(world, cx, cz);
        BlockPos.Mutable p = new BlockPos.Mutable();
        // ピラミッドの宝の部屋(チェスト4つ)は部品の範囲より下にある(DesertTempleGenerator は部品の底から 11 下にチェストを置く)。
        int minY = box.minY;
        if (hit.feature == net.minecraft.world.gen.feature.StructureFeature.DESERT_PYRAMID)
            for (StructurePiece piece : hit.start.getChildren()) minY = Math.min(minY, piece.getBoundingBox().minY - 15);
        for (int x = box.minX; x <= box.maxX; x++)
            for (int z = box.minZ; z <= box.maxZ; z++)
                for (int y = Math.max(0, minY); y <= Math.min(255, box.maxY); y++) {
                    p.set(x, y, z);
                    BlockState b = world.getBlockState(p);
                    if (b.isOf(Blocks.GOLD_BLOCK)) s.goldBlocks++;
                    if (b.isOf(Blocks.HAY_BLOCK)) s.hayBales++;
                    if (b.isOf(Blocks.GOLD_BLOCK)) {
                        boolean vault = false;
                        for (PieceInfo part : parts)
                            vault |= part.template.contains("bastion/treasure/bases/") && part.box.contains(p);
                        if (!vault) s.goldOutsideVault++;
                    }
                    if (b.isOf(Blocks.OBSIDIAN)) s.obsidian.add(p.toImmutable());
                    if (b.getBlock() instanceof BedBlock
                            && b.get(BedBlock.PART) == net.minecraft.block.enums.BedPart.HEAD)
                        s.beds++;
                    if (world.getFluidState(p).getFluid() == net.minecraft.fluid.Fluids.LAVA
                            && world.getFluidState(p).isStill()) s.lava.add(p.toImmutable());
                    if (b.getBlock() instanceof ChestBlock) s.chestBlocks++;
                    // この3種類以外は部品別の値を変えない。ワールドの読み順・生成順はそのまま。
                    if (!dev.acedia.mcsrpractice.seed.filter.VerificationTuning.enabled()
                            || b.isOf(Blocks.GOLD_BLOCK) || b.getBlock() instanceof ChestBlock || b.isOf(Blocks.LANTERN))
                        for (PieceInfo part : parts)
                            if (part.box.contains(p)) {
                                if (b.isOf(Blocks.GOLD_BLOCK)) part.gold++;
                                if (b.getBlock() instanceof ChestBlock) part.chests++;
                                if (b.isOf(Blocks.LANTERN)) part.lanterns++;
                            }
                    if (b.getBlock() instanceof ChestBlock) {
                        BlockEntity entity = world.getBlockEntity(p);
                        if (entity instanceof LootableContainerBlockEntity)
                            inspectChest(world, (LootableContainerBlockEntity) entity, s);
                    }
                }
        net.minecraft.util.BlockRotation inverse = net.minecraft.util.BlockRotation.NONE;
        if (!hit.start.getChildren().isEmpty()
                && hit.start.getChildren().get(0) instanceof PoolStructurePiece) {
            net.minecraft.util.BlockRotation rotation =
                    ((PoolStructurePiece) hit.start.getChildren().get(0)).getRotation();
            inverse =
                    rotation == net.minecraft.util.BlockRotation.CLOCKWISE_90
                            ? net.minecraft.util.BlockRotation.COUNTERCLOCKWISE_90
                            : rotation == net.minecraft.util.BlockRotation.COUNTERCLOCKWISE_90
                                    ? net.minecraft.util.BlockRotation.CLOCKWISE_90
                                    : rotation;
        }
        final net.minecraft.util.BlockRotation inv = inverse;
        s.inverse = inverse;
        if (!hit.start.getChildren().isEmpty()) s.startBox = hit.start.getChildren().get(0).getBoundingBox();
        s.ramparts.sort(
                Comparator.comparingInt(
                                (PieceInfo a) -> new BlockPos(a.box.getCenter()).rotate(inv).getZ())
                        .thenComparingInt(a -> new BlockPos(a.box.getCenter()).rotate(inv).getX()));
        s.parts.sort(
                Comparator.comparingInt(
                        (PieceInfo a) -> new BlockPos(a.box.getCenter()).rotate(inv).getZ()));
        return s;
    }

    private static void inspectChest(
            ServerWorld world, LootableContainerBlockEntity chest, Snapshot s) {
        CompoundTag tag = chest.toTag(new CompoundTag());
        String table = tag.getString("LootTable");
        Inventory inventory = chest;
        if (!table.isEmpty()) {
            long seed = tag.getLong("LootTableSeed");
            if (seed == 0) throw new IllegalStateException("ルート種0は非決定的なので合格にしません");
            inventory = new SimpleInventory(chest.size());
            world.getServer()
                    .getLootManager()
                    .getTable(new Identifier(table))
                    .supplyInventory(
                            inventory,
                            new LootContext.Builder(world)
                                    .parameter(LootContextParameters.POSITION, chest.getPos())
                                    .random(seed)
                                    .luck(0)
                                    .build(LootContextTypes.CHEST));
        }
        boolean smith =
                table.endsWith("village_weaponsmith")
                        || table.endsWith("village_toolsmith")
                        || table.endsWith("village_armorer");
        s.hasMapChest |= table.endsWith("shipwreck_map");
        s.hasIronChest |= table.endsWith("shipwreck_treasure");
        JsonObject record = new JsonObject();
        record.addProperty("table", table);
        record.addProperty("seed", Long.toString(tag.getLong("LootTableSeed")));
        record.addProperty("x", chest.getPos().getX());
        record.addProperty("y", chest.getPos().getY());
        record.addProperty("z", chest.getPos().getZ());
        JsonObject contents = new JsonObject();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack item = inventory.getStack(i);
            if (item.isEmpty()) continue;
            String id = Registry.ITEM.getId(item.getItem()).toString();
            s.items.merge(id, item.getCount(), Integer::sum);
            if (smith) s.smithItems.merge(id, item.getCount(), Integer::sum);
            Map<String, Integer> enchantments = new TreeMap<>();
            for (Map.Entry<net.minecraft.enchantment.Enchantment, Integer> e :
                    net.minecraft.enchantment.EnchantmentHelper.get(item).entrySet())
                enchantments.put(Registry.ENCHANTMENT.getId(e.getKey()).toString(), e.getValue());
            s.stacks.add(new Stack(id, item.getCount(), smith, enchantments));
            contents.addProperty(
                    id, (contents.has(id) ? contents.get(id).getAsInt() : 0) + item.getCount());
        }
        record.add("items", contents);
        s.chests.add(record);
    }

    /**
     * 構造物が本当にブロックとして置かれるか。
     * 1.16.1 の廃ポータル(RuinedPortalStructurePiece.generate)は、テンプレートの原点(TPX/TPZ)を含むチャンクの生成でしか置かれない。
     * ところが置きに来るのは、部品の範囲(BlockBox)と重なるチャンクだけ(StructureStart.generateStructure)。
     * 回転・反転で原点が範囲のチャンクの外に出ると、その廃ポータルはどこにも置かれない(構造物としては記録されている)。
     */
    public static boolean placed(VanillaStructures.Hit hit) {
        if (hit.start == null) return false;
        for (StructurePiece p : hit.start.getChildren()) {
            if (!(p instanceof RuinedPortalStructurePiece)) continue;
            CompoundTag tag = p.getTag();
            int cx = tag.getInt("TPX") >> 4, cz = tag.getInt("TPZ") >> 4;
            BlockBox b = p.getBoundingBox();
            if (cx < (b.minX >> 4) || cx > (b.maxX >> 4) || cz < (b.minZ >> 4) || cz > (b.maxZ >> 4)) return false;
        }
        return true;
    }

    public static boolean itemsMeet(JsonObject rule, Map<String, Integer> items) {
        if (items.getOrDefault("minecraft:iron_ingot", 0)
                        < dev.acedia.mcsrpractice.seed.filter.Parameters.integer(
                                rule, "min_iron", 0)
                || items.getOrDefault("minecraft:tnt", 0)
                        < dev.acedia.mcsrpractice.seed.filter.Parameters.integer(
                                rule, "min_tnt", 0)) return false;
        if (rule.has("min_items"))
            for (Map.Entry<String, JsonElement> e : rule.getAsJsonObject("min_items").entrySet())
                if (items.getOrDefault(e.getKey(), 0) < e.getValue().getAsInt()) return false;
        return true;
    }

    private WorldInspector() {}
}
