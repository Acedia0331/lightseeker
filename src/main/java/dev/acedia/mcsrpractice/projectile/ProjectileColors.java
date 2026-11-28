package dev.acedia.mcsrpractice.projectile;

/** Entity hit chance and teleport overlap use the same continuous RGB interpolation. */
public final class ProjectileColors {
    private static final int[] RED={255,50,50}, YELLOW={255,230,0}, WHITE={255,255,255};
    private ProjectileColors() { }
    public static int[] entity(double chance) { return mix(WHITE,RED,Double.isNaN(chance)?1:chance); } // 白(当たりにくい)→ 赤(当たりやすい)
    public static int[] teleport(double overlap) { return mix(WHITE,RED,Double.isNaN(overlap)?0:overlap); }
    private static int[] mix(int[] from,int[] to,double value) {
        double t=Math.max(0,Math.min(1,value));
        return new int[]{(int)Math.round(from[0]+(to[0]-from[0])*t),
                (int)Math.round(from[1]+(to[1]-from[1])*t),
                (int)Math.round(from[2]+(to[2]-from[2])*t)};
    }
}
