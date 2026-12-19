package io.github.sudabake.storagegel;

import com.simibubi.create.content.kinetics.fan.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.yxiao233.createmoremachines.api.content.encased_fan.CMMEncasedFanBlockEntity;
import net.yxiao233.createmoremachines.api.registry.BuiltInAdvancedMachineTypes;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.*;

/** Server-thread index. Never loads a chunk or changes the current. */
public final class FanBridge {
    private static final Map<ServerLevel,LongOpenHashSet> positions=new WeakHashMap<>();
    static void track(GelEntity gel,boolean add) {
        if(!(gel.getLevel() instanceof ServerLevel level)) return;
        long pos=gel.getBlockPos().asLong();
        if(add) positions.computeIfAbsent(level,l->new LongOpenHashSet()).add(pos);
        else if(positions.containsKey(level)) positions.get(level).remove(pos);
    }
    public static void accept(AirCurrent wind) {
        if(!(wind.source.getAirCurrentWorld() instanceof ServerLevel level)) return;
        var index=positions.get(level);
        if(index==null || index.isEmpty() || wind.direction==null || wind.bounds==null ||
            wind.source.getSpeed()==0 || wind.source.isSourceRemoved()) return;
        BlockPos origin=wind.source.getAirCurrentPos();
        BlockPos.MutableBlockPos p=origin.mutable();
        for(int i=1;i<=Math.ceil(wind.maxDistance);i++) {
            p.move(wind.direction);
            if(!index.contains(p.asLong()) || !level.hasChunkAt(p) || !level.shouldTickBlocksAt(p)) continue;
            Vec3 center=p.getCenter();
            if(!wind.bounds.contains(center)) continue;
            var type=wind.getTypeAt(i-.5f);
            if(type!=null && level.getBlockEntity(p) instanceof GelEntity gel) {
                int speed=ModList.get().isLoaded("createmoremachines")?Enhanced.speed(wind.source):1;
                gel.process(type,speed);
            }
        }
    }
    private static final class Enhanced {
        static int speed(IAirCurrentSource source) {
            if(source instanceof CMMEncasedFanBlockEntity fan &&
               fan.getTier().getSpecial(BuiltInAdvancedMachineTypes.ENCASED_FAN,"speed") instanceof Number speed)
                return Math.max(1,speed.intValue());
            return 1;
        }
    }
}
