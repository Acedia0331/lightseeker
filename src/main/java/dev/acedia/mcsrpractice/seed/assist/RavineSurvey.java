package dev.acedia.mcsrpractice.seed.assist;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.filter.*;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.ChunkRandom;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import java.util.*;

/** Vanilla LIQUID canyon has index zero, probability .02 (DefaultBiomeFeatures). */
public final class RavineSurvey {
    public static boolean ocean(ChunkGenerator g,int x,int z) {
        return g.getBiomeSource().getBiomeForNoiseGen(x*4,0,z*4).getCategory()==Biome.Category.OCEAN;
    }
    public static boolean start(long seed,int x,int z) {
        ChunkRandom r=new ChunkRandom();r.setCarverSeed(seed,x,z);return r.nextFloat()<=.02f;
    }
    public static double fraction(ChunkGenerator g,int x,int z,int radius) {
        int n=0;for(int a=x-radius;a<=x+radius;a++)for(int b=z-radius;b<=z+radius;b++)if(ocean(g,a,b))n++;
        return n/(double)((2*radius+1)*(2*radius+1));
    }
    public static List<int[]> starts(long seed,int x,int z,int radius,ChunkGenerator g,boolean waterOnly) {
        List<int[]> n=new ArrayList<>();for(int a=x-radius;a<=x+radius;a++)for(int b=z-radius;b<=z+radius;b++)
            if(start(seed,a,b)&&(!waterOnly||ocean(g,a,b)))n.add(new int[]{a,b});return n;
    }
    private RavineSurvey(){}
}
