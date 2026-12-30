package com.genshincraft.data;

import com.genshincraft.element.Element;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Server-level persistent world registry (attached to Overworld via Fabric Attachment API)
 * tracking:
 * 1) All deployed unbreakable Statues of the Seven across ALL dimensions (Overworld, Nether, End & modded!).
 * 2) All spawned uncollected Oculi across ALL dimensions so the Oculi Compass points to the closest
 *    Oculus NO MATTER THE DISTANCE (even in unloaded chunks thousands of blocks away!).
 */
public final class GenshinWorldData {
    public record StatueRecord(
            UUID id,
            String name,
            String dimensionId,
            int x, int y, int z,
            UUID ownerUuid,
            String ownerName
    ) {
        public BlockPos blockPos() {
            return new BlockPos(x, y, z);
        }

        public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("id", id.toString());
            t.putString("name", name);
            t.putString("dim", dimensionId);
            t.putInt("x", x);
            t.putInt("y", y);
            t.putInt("z", z);
            if (ownerUuid != null) t.putString("owner", ownerUuid.toString());
            t.putString("ownerName", ownerName == null ? "" : ownerName);
            return t;
        }

        public static StatueRecord fromNbt(CompoundTag t) {
            UUID id;
            try { id = UUID.fromString(t.getStringOr("id", "")); }
            catch (Exception e) { id = UUID.randomUUID(); }
            UUID owner = null;
            String oStr = t.getStringOr("owner", "");
            if (!oStr.isEmpty()) {
                try { owner = UUID.fromString(oStr); } catch (Exception ignored) {}
            }
            return new StatueRecord(
                    id,
                    t.getStringOr("name", "Statue of the Seven"),
                    t.getStringOr("dim", "minecraft:overworld"),
                    t.getIntOr("x", 0),
                    t.getIntOr("y", 64),
                    t.getIntOr("z", 0),
                    owner,
                    t.getStringOr("ownerName", "")
            );
        }
    }

    public record OculusRecord(
            UUID id,
            String dimensionId,
            int x, int y, int z,
            Element element
    ) {
        public BlockPos blockPos() {
            return new BlockPos(x, y, z);
        }

        public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("id", id.toString());
            t.putString("dim", dimensionId);
            t.putInt("x", x);
            t.putInt("y", y);
            t.putInt("z", z);
            t.putString("el", element.id());
            return t;
        }

        public static OculusRecord fromNbt(CompoundTag t) {
            UUID id;
            try { id = UUID.fromString(t.getStringOr("id", "")); }
            catch (Exception e) { id = UUID.randomUUID(); }
            Element el = Element.fromId(t.getStringOr("el", "anemo"));
            if (el == Element.PHYSICAL) el = Element.ANEMO;
            return new OculusRecord(
                    id,
                    t.getStringOr("dim", "minecraft:overworld"),
                    t.getIntOr("x", 0),
                    t.getIntOr("y", 70),
                    t.getIntOr("z", 0),
                    el
            );
        }
    }

    private final List<StatueRecord> statues = new ArrayList<>();
    private final List<OculusRecord> oculi = new ArrayList<>();
    private final java.util.LinkedHashSet<String> playerPlacedPlants = new java.util.LinkedHashSet<>();
    private final java.util.LinkedHashSet<String> claimedWorldGenPlants = new java.util.LinkedHashSet<>();
    private final java.util.LinkedHashSet<String> playerPlacedChests = new java.util.LinkedHashSet<>();
    private long abyssalDomainCooldownUntilDayTime = 0L;
    private long stygianDomainCooldownUntilDayTime = 0L;
    private CompoundTag abyssalDomainState = new CompoundTag();
    private CompoundTag stygianDomainState = new CompoundTag();

    public CompoundTag getAbyssalDomainState() {
        return abyssalDomainState == null ? new CompoundTag() : abyssalDomainState.copy();
    }

    public void setAbyssalDomainState(CompoundTag tag) {
        this.abyssalDomainState = tag == null ? new CompoundTag() : tag.copy();
    }

    public CompoundTag getStygianDomainState() {
        return stygianDomainState == null ? new CompoundTag() : stygianDomainState.copy();
    }

    public void setStygianDomainState(CompoundTag tag) {
        this.stygianDomainState = tag == null ? new CompoundTag() : tag.copy();
    }

    public long getAbyssalDomainCooldownUntilDayTime() {
        return abyssalDomainCooldownUntilDayTime;
    }

    public void setAbyssalDomainCooldownUntilDayTime(long dayTime) {
        this.abyssalDomainCooldownUntilDayTime = Math.max(0L, dayTime);
    }

    public boolean isAbyssalDomainOffCooldown(long currentDayTime) {
        return currentDayTime >= abyssalDomainCooldownUntilDayTime;
    }

    public long getStygianDomainCooldownUntilDayTime() {
        return stygianDomainCooldownUntilDayTime;
    }

    public void setStygianDomainCooldownUntilDayTime(long dayTime) {
        this.stygianDomainCooldownUntilDayTime = Math.max(0L, dayTime);
    }

    public boolean isStygianDomainOffCooldown(long currentDayTime) {
        return currentDayTime >= stygianDomainCooldownUntilDayTime;
    }

    public static String plantKey(String dimensionId, BlockPos pos) {
        return (dimensionId == null ? "minecraft:overworld" : dimensionId) + "|" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    public void markPlayerPlacedChest(String dimensionId, BlockPos pos) {
        if (pos == null) return;
        String key = plantKey(dimensionId, pos);
        playerPlacedChests.add(key);
        if (playerPlacedChests.size() > 16000) {
            Iterator<String> it = playerPlacedChests.iterator();
            if (it.hasNext()) { it.next(); it.remove(); }
        }
    }

    public void clearPlayerPlacedChest(String dimensionId, BlockPos pos) {
        if (pos == null) return;
        playerPlacedChests.remove(plantKey(dimensionId, pos));
    }

    public boolean isPlayerPlacedChest(String dimensionId, BlockPos pos) {
        if (pos == null) return false;
        return playerPlacedChests.contains(plantKey(dimensionId, pos));
    }

    public void markPlayerPlacedPlant(String dimensionId, BlockPos pos) {
        String key = plantKey(dimensionId, pos);
        playerPlacedPlants.add(key);
        if (playerPlacedPlants.size() > 8000) {
            Iterator<String> it = playerPlacedPlants.iterator();
            if (it.hasNext()) { it.next(); it.remove(); }
        }
    }

    public boolean isPlayerPlacedPlant(String dimensionId, BlockPos pos) {
        return playerPlacedPlants.contains(plantKey(dimensionId, pos));
    }

    public boolean isWorldGenPlantClaimed(String key) {
        return key != null && claimedWorldGenPlants.contains(key);
    }

    /** Atomically marks a world-gen plant as already healed by Baizhu; returns true ONLY the very first time! */
    public boolean claimWorldGenPlant(String key) {
        if (key == null || key.isEmpty() || playerPlacedPlants.contains(key)) return false;
        if (!claimedWorldGenPlants.add(key)) return false;
        if (claimedWorldGenPlants.size() > 12000) {
            Iterator<String> it = claimedWorldGenPlants.iterator();
            if (it.hasNext()) { it.next(); it.remove(); }
        }
        return true;
    }

    public List<StatueRecord> getStatues() {
        return Collections.unmodifiableList(statues);
    }

    public List<OculusRecord> getOculi() {
        return Collections.unmodifiableList(oculi);
    }

    public StatueRecord addStatue(String name, String dimensionId, BlockPos pos, UUID ownerUuid, String ownerName) {
        StatueRecord existing = findStatueAt(dimensionId, pos);
        if (existing != null) return existing;
        String finalName = (name == null || name.isBlank())
                ? ("Statue #" + (statues.size() + 1) + " (" + shortDimName(dimensionId) + ")")
                : name.trim();
        StatueRecord rec = new StatueRecord(UUID.randomUUID(), finalName, dimensionId,
                pos.getX(), pos.getY(), pos.getZ(), ownerUuid, ownerName);
        statues.add(rec);
        return rec;
    }

    public StatueRecord findStatueAt(String dimensionId, BlockPos pos) {
        for (StatueRecord s : statues) {
            if (s.dimensionId().equals(dimensionId)
                    && s.x() == pos.getX() && s.y() == pos.getY() && s.z() == pos.getZ()) {
                return s;
            }
        }
        return null;
    }

    public StatueRecord findStatueById(UUID id) {
        if (id == null) return null;
        for (StatueRecord s : statues) {
            if (s.id().equals(id)) return s;
        }
        return null;
    }

    public boolean renameStatue(UUID id, String newName) {
        if (id == null || newName == null || newName.isBlank()) return false;
        String clean = newName.trim();
        if (clean.length() > 32) clean = clean.substring(0, 32);
        for (int i = 0; i < statues.size(); i++) {
            StatueRecord s = statues.get(i);
            if (s.id().equals(id)) {
                statues.set(i, new StatueRecord(s.id(), clean, s.dimensionId(), s.x(), s.y(), s.z(), s.ownerUuid(), s.ownerName()));
                return true;
            }
        }
        return false;
    }

    public OculusRecord addOculus(String dimensionId, BlockPos pos, Element element) {
        if (!com.genshincraft.world.OculusWorldManager.isOculusSpawningAllowedDimId(dimensionId)) {
            return null;
        }
        OculusRecord rec = new OculusRecord(UUID.randomUUID(), dimensionId, pos.getX(), pos.getY(), pos.getZ(), element);
        oculi.add(rec);
        // Cap global stored list cleanly at 600 uncollected oculi so saves stay tiny forever
        if (oculi.size() > 600) {
            oculi.remove(0);
        }
        return rec;
    }

    public boolean removeOculiInDimension(String dimensionId) {
        if (dimensionId == null || dimensionId.isEmpty()) return false;
        return oculi.removeIf(o -> dimensionId.equals(o.dimensionId()));
    }

    public boolean removeOculus(UUID id) {
        if (id == null) return false;
        Iterator<OculusRecord> it = oculi.iterator();
        while (it.hasNext()) {
            if (it.next().id().equals(id)) {
                it.remove();
                return true;
            }
        }
        return false;
    }

    public int countOculiNear(String dimensionId, double x, double z, double radius) {
        double rSq = radius * radius;
        int count = 0;
        for (OculusRecord o : oculi) {
            if (!o.dimensionId().equals(dimensionId)) continue;
            double dx = o.x() - x;
            double dz = o.z() - z;
            if (dx * dx + dz * dz <= rSq) count++;
        }
        return count;
    }

    /**
     * Returns the closest uncollected Oculus in {@code dimensionId} to {@code (x, y, z)}
     * with ZERO distance limit!
     */
    public OculusRecord findClosestOculus(String dimensionId, double x, double y, double z) {
        return oculi.stream()
                .filter(o -> o.dimensionId().equals(dimensionId))
                .min(Comparator.comparingDouble(o -> {
                    double dx = (o.x() + 0.5) - x;
                    double dy = (o.y() + 0.5) - y;
                    double dz = (o.z() + 0.5) - z;
                    return dx * dx + dy * dy + dz * dz;
                }))
                .orElse(null);
    }

    public static String shortDimName(String dimId) {
        if (dimId == null || dimId.isEmpty()) return "World";
        if ("minecraft:overworld".equals(dimId)) return "Overworld";
        if ("minecraft:the_nether".equals(dimId)) return "Nether";
        if ("minecraft:the_end".equals(dimId)) return "The End";
        int colon = dimId.indexOf(':');
        String raw = colon >= 0 ? dimId.substring(colon + 1) : dimId;
        return raw.replace('_', ' ');
    }

    public CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        ListTag sList = new ListTag();
        for (StatueRecord s : statues) sList.add(s.toNbt());
        nbt.put("statues", sList);

        ListTag oList = new ListTag();
        for (OculusRecord o : oculi) oList.add(o.toNbt());
        nbt.put("oculi", oList);

        ListTag placedList = new ListTag();
        for (String pk : playerPlacedPlants) placedList.add(net.minecraft.nbt.StringTag.valueOf(pk));
        nbt.put("placedPlants", placedList);

        ListTag claimedList = new ListTag();
        for (String ck : claimedWorldGenPlants) claimedList.add(net.minecraft.nbt.StringTag.valueOf(ck));
        nbt.put("claimedPlants", claimedList);

        ListTag placedChestsList = new ListTag();
        for (String pck : playerPlacedChests) placedChestsList.add(net.minecraft.nbt.StringTag.valueOf(pck));
        nbt.put("placedChests", placedChestsList);
        nbt.putLong("abyssDomainCd", abyssalDomainCooldownUntilDayTime);
        nbt.putLong("stygianDomainCd", stygianDomainCooldownUntilDayTime);
        if (abyssalDomainState != null && !abyssalDomainState.isEmpty()) {
            nbt.put("abyssalDomainState", abyssalDomainState.copy());
        }
        if (stygianDomainState != null && !stygianDomainState.isEmpty()) {
            nbt.put("stygianDomainState", stygianDomainState.copy());
        }
        return nbt;
    }

    public static GenshinWorldData fromNbt(CompoundTag nbt) {
        GenshinWorldData data = new GenshinWorldData();
        ListTag sList = nbt.getListOrEmpty("statues");
        for (int i = 0; i < sList.size(); i++) {
            data.statues.add(StatueRecord.fromNbt(sList.getCompoundOrEmpty(i)));
        }
        ListTag oList = nbt.getListOrEmpty("oculi");
        for (int i = 0; i < oList.size(); i++) {
            OculusRecord rec = OculusRecord.fromNbt(oList.getCompoundOrEmpty(i));
            if (com.genshincraft.world.OculusWorldManager.isOculusSpawningAllowedDimId(rec.dimensionId())) {
                data.oculi.add(rec);
            }
        }
        ListTag placedList = nbt.getListOrEmpty("placedPlants");
        for (int i = 0; i < placedList.size(); i++) {
            String s = placedList.getStringOr(i, "");
            if (!s.isEmpty()) data.playerPlacedPlants.add(s);
        }
        ListTag claimedList = nbt.getListOrEmpty("claimedPlants");
        for (int i = 0; i < claimedList.size(); i++) {
            String s = claimedList.getStringOr(i, "");
            if (!s.isEmpty()) data.claimedWorldGenPlants.add(s);
        }
        ListTag placedChestsList = nbt.getListOrEmpty("placedChests");
        for (int i = 0; i < placedChestsList.size(); i++) {
            String s = placedChestsList.getStringOr(i, "");
            if (!s.isEmpty()) data.playerPlacedChests.add(s);
        }
        data.abyssalDomainCooldownUntilDayTime = Math.max(0L, nbt.getLongOr("abyssDomainCd", 0L));
        data.stygianDomainCooldownUntilDayTime = Math.max(0L, nbt.getLongOr("stygianDomainCd", 0L));
        data.abyssalDomainState = nbt.getCompoundOrEmpty("abyssalDomainState").copy();
        data.stygianDomainState = nbt.getCompoundOrEmpty("stygianDomainState").copy();
        return data;
    }
}
