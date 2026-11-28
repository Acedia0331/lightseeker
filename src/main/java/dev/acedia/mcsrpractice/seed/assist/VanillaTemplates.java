package dev.acedia.mcsrpractice.seed.assist;
import net.minecraft.nbt.*;
import net.minecraft.structure.*;
import net.minecraft.resource.*;
import net.minecraft.datafixer.Schemas;
import net.minecraft.util.*;
import net.minecraft.world.level.storage.LevelStorage;
import java.nio.file.*;
import java.util.*;

/** Read only vanilla 1.16.1 templates, without constructing a ServerWorld. */
public final class VanillaTemplates {
 private static StructureManager manager;
 private static final Map<String,Integer> chests=new HashMap<>();
 private static final DefaultResourcePack pack=new DefaultResourcePack("minecraft");
 public static synchronized StructureManager manager() {
  if(manager!=null)return manager;
  try {
   Path temp=Files.createTempDirectory("mcsrpractice-template-metadata-");
   LevelStorage storage=LevelStorage.create(temp);
   try(LevelStorage.Session session=storage.createSession("metadata")){
    ReloadableResourceManagerImpl resources=new ReloadableResourceManagerImpl(ResourceType.SERVER_DATA);
    resources.addPack(pack);manager=new StructureManager(resources,session,Schemas.getFixer());
   }
   return manager;
  }catch(Exception e){throw new IllegalStateException("バニラ部品を読めません",e);}
 }
 public static synchronized int chests(String name) {
  if(chests.containsKey(name))return chests.get(name);
  try(java.io.InputStream in=pack.open(ResourceType.SERVER_DATA,new Identifier("structures/"+new Identifier(name).getPath()+".nbt"))){
   CompoundTag t=NbtIo.readCompressed(in);ListTag palette=t.getList("palette",10),blocks=t.getList("blocks",10);Set<Integer> ids=new HashSet<>();
   for(int i=0;i<palette.size();i++)if(palette.getCompound(i).getString("Name").equals("minecraft:chest"))ids.add(i);
   int n=0;for(int i=0;i<blocks.size();i++)if(ids.contains(blocks.getCompound(i).getInt("state")))n++;
   chests.put(name,n);return n;
  }catch(Exception e){throw new IllegalStateException(name,e);}
 }
 private VanillaTemplates(){}
}
