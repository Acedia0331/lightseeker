package dev.acedia.mcsrpractice.visual;

import dev.acedia.mcsrpractice.mixin.SpriteAccessor;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.util.Identifier;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * ブロックの絵をまとめた画像(アトラス)の中の、決まった絵の不透明度を変える(溶岩・水で共用)。
 *
 * <p>頂点の色ではなく絵そのものを書き換えるので、Sodium の液体の描き方でも同じように効く。
 * 元の不透明度は絵ごとに覚えておき、何度変えても元から計算する(100% で元に戻る)。動く絵は次の tick からこの画像の各コマが送られる。
 */
public final class SpriteOpacity {
    /** 絵ごとの元の不透明度(ミップマップの段ごと、画素ごと) */
    private static final Map<Sprite, byte[][]> ORIGINAL = new IdentityHashMap<>();
    /** 絵ごとに今かかっている倍率。無い = 1 */
    private static final Map<Sprite, Double> APPLIED = new IdentityHashMap<>();

    private SpriteOpacity() {
    }

    /** アトラスが作り直された(絵が読み直された)ので、覚えていたものを捨てる */
    public static void reset() {
        ORIGINAL.clear();
        APPLIED.clear();
    }

    /**
     * ids の絵の不透明度を、元の factor 倍にする(255 で頭打ち)。1 = 元のまま。
     * 描画スレッドで呼ぶ(アトラスを結び付けて送り直す)。
     */
    public static void set(SpriteAtlasTexture atlas, Identifier[] ids, double factor) {
        boolean bound = false;
        for (Identifier id : ids) {
            Sprite s = atlas.getSprite(id);
            if (s == null || APPLIED.getOrDefault(s, 1.0D) == factor) {
                continue;
            }
            NativeImage[] images = ((SpriteAccessor) s).mcsrpractice$getImages();
            if (images == null) {
                continue;
            }
            byte[][] orig = ORIGINAL.get(s);
            if (orig == null) {
                orig = new byte[images.length][];
                for (int i = 0; i < images.length; i++) {
                    NativeImage im = images[i];
                    if (im == null) {
                        continue;
                    }
                    byte[] a = new byte[im.getWidth() * im.getHeight()];
                    for (int y = 0; y < im.getHeight(); y++) {
                        for (int x = 0; x < im.getWidth(); x++) {
                            a[y * im.getWidth() + x] = (byte) (im.getPixelColor(x, y) >>> 24);
                        }
                    }
                    orig[i] = a;
                }
                ORIGINAL.put(s, orig);
            }
            for (int i = 0; i < images.length; i++) {
                NativeImage im = images[i];
                if (im == null || orig[i] == null) {
                    continue;
                }
                for (int y = 0; y < im.getHeight(); y++) {
                    for (int x = 0; x < im.getWidth(); x++) {
                        int c = im.getPixelColor(x, y); // ABGR
                        int a0 = orig[i][y * im.getWidth() + x] & 0xFF;
                        int a = (int) Math.min(255L, Math.round(a0 * factor));
                        im.setPixelColor(x, y, (c & 0x00FFFFFF) | (a << 24));
                    }
                }
            }
            if (!bound) {
                atlas.bindTexture();
                bound = true;
            }
            s.upload();
            APPLIED.put(s, factor);
        }
    }
}
