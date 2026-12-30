package mekmg.machine.hydro;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Per dimension, accessed on the server thread. Unknown owners retain their cells across unloads. */
final class HydroIndex extends SavedData {
    record Owner(BlockPos axis, UUID id) {}
    private final Map<BlockPos, Owner> cells = new HashMap<>();
    private final Map<BlockPos, Boolean> pendingDrops = new HashMap<>();
    private final Map<BlockPos, UUID> pending = new HashMap<>();

    static HydroIndex get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(HydroIndex::new, HydroIndex::load), "mekmg_hydro");
    }

    HydroStatus claim(ServerLevel level, Owner owner, List<BlockPos> plane) {
        boolean complete = true;
        for (BlockPos p : plane) {
            Owner old = cells.get(p);
            if (owner.equals(old)) continue;
            complete = false;
            if (old == null) continue;
            if (!level.isLoaded(old.axis)) return HydroStatus.WAITING;
            var be = level.getBlockEntity(old.axis);
            if (be instanceof DriveShaftBlockEntity shaft) {
                if (shaft.installed() && old.equals(shaft.owner()) && shaft.occupiedPlane().contains(p)) {
                    return HydroStatus.CONFLICT;
                }
            } else if (level.getBlockState(old.axis).getBlock() instanceof HydroBlock b && b.shaft) {
                return HydroStatus.WAITING;
            }
        }
        if (!complete) {
            for (BlockPos p : plane) cells.put(p, owner);
            setDirty();
        }
        return null;
    }

    void release(Owner owner, List<BlockPos> plane) {
        for (BlockPos p : plane) if (cells.remove(p, owner)) setDirty();
    }

    void defer(BlockPos base, UUID id, boolean drop) {
        pending.put(base, id);
        pendingDrops.put(base, drop);
        setDirty();
    }

    boolean removePending(ServerLevel level, BlockPos base, UUID id) {
        UUID expected = pending.remove(base);
        if (expected == null) return false;
        boolean drop = pendingDrops.remove(base);
        setDirty();
        return expected.equals(id) && level.destroyBlock(base, drop);
    }

    private static CompoundTag entry(BlockPos pos, UUID id) {
        CompoundTag t = new CompoundTag();
        t.putLong("Pos", pos.asLong());
        t.putUUID("Id", id);
        return t;
    }

    @Override
    public CompoundTag save(CompoundTag data, HolderLookup.Provider registries) {
        ListTag claims = new ListTag(), removals = new ListTag();
        cells.forEach((pos, owner) -> {
            CompoundTag t = entry(pos, owner.id);
            t.putLong("Axis", owner.axis.asLong());
            claims.add(t);
        });
        pending.forEach((pos, id) -> {
            CompoundTag t = entry(pos, id);
            t.putBoolean("Drop", pendingDrops.get(pos));
            removals.add(t);
        });
        data.put("Claims", claims);
        data.put("Removals", removals);
        return data;
    }

    static HydroIndex load(CompoundTag data, HolderLookup.Provider registries) {
        HydroIndex index = new HydroIndex();
        for (Tag tag : data.getList("Claims", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) tag;
            index.cells.put(BlockPos.of(t.getLong("Pos")), new Owner(BlockPos.of(t.getLong("Axis")), t.getUUID("Id")));
        }
        for (Tag tag : data.getList("Removals", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) tag;
            BlockPos pos = BlockPos.of(t.getLong("Pos"));
            index.pending.put(pos, t.getUUID("Id"));
            index.pendingDrops.put(pos, t.getBoolean("Drop"));
        }
        return index;
    }
}
