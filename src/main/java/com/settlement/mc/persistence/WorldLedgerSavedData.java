package com.settlement.mc.persistence;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.settlement.mc.SettlementMod;
import com.settlement.sim.core.town.Household;
import com.settlement.sim.core.town.Settlement;
import com.settlement.sim.core.town.SettlementSite;
import com.settlement.sim.core.town.SettlementStage;
import com.settlement.sim.core.town.Stockpile;
import com.settlement.sim.core.town.WfcModule;
import com.settlement.sim.core.town.WfcTownGrid;
import com.settlement.sim.core.world.SimClock;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Tier 2 persistence bridge storing all {@link Settlement} aggregates server-wide
 * via NeoForge 26.1 {@link SavedDataType} and Mojang DataFixerUpper {@link Codec}s.
 * <p>
 * <b>Engine Safeguard:</b> Always call {@link #setDirty()} immediately after mutating
 * settlement records in place so Minecraft flushes the updated ledger to disk on save.
 */
public class WorldLedgerSavedData extends SavedData {

    /** Current on-disk schema version for forward-compatible migrations. */
    public static final long CURRENT_SCHEMA_VERSION = 1L;

    /** Codec constraint rejecting negative {@code int} values cleanly via {@link DataResult#error}. */
    private static final Codec<Integer> NON_NEGATIVE_INT = Codec.intRange(0, Integer.MAX_VALUE);

    /** Codec constraint rejecting negative {@code long} values cleanly via {@link DataResult#error}. */
    private static final Codec<Long> NON_NEGATIVE_LONG = Codec.LONG.validate(
            value -> value >= 0L
                    ? DataResult.success(value)
                    : DataResult.error(() -> "Value must be >= 0: " + value)
    );

    /**
     * Codec serializing a single {@link Household} (id, workers, dependents, domestic reserves).
     */
    public static final Codec<Household> HOUSEHOLD_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(Household::getId),
            NON_NEGATIVE_INT.fieldOf("workers").forGetter(Household::getWorkers),
            NON_NEGATIVE_INT.fieldOf("dependents").forGetter(Household::getDependents),
            NON_NEGATIVE_LONG.fieldOf("domestic_calories").forGetter(Household::getDomesticCalories),
            NON_NEGATIVE_LONG.fieldOf("domestic_seed").forGetter(Household::getDomesticSeed)
    ).apply(instance, Household::new));

    /**
     * Codec serializing a {@link Stockpile} (capacity, consumable calories, ring-fenced seed).
     */
    public static final Codec<Stockpile> STOCKPILE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            NON_NEGATIVE_LONG.fieldOf("capacity").forGetter(Stockpile::getCapacity),
            NON_NEGATIVE_LONG.fieldOf("calorie_units").forGetter(Stockpile::getCalorieUnits),
            NON_NEGATIVE_LONG.fieldOf("seed_units").forGetter(Stockpile::getSeedUnits)
    ).apply(instance, (capacity, calories, seed) -> {
        Stockpile stockpile = new Stockpile(capacity);
        // Deposit seed first so ring-fenced planting reserves are always restored intact
        stockpile.depositSeed(seed);
        stockpile.depositCalories(calories);
        return stockpile;
    }));

    /**
     * Codec serializing a full {@link Settlement} aggregate (id, elapsed shifts, stockpile, households, seed).
     */
    public static final Codec<Settlement> SETTLEMENT_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(Settlement::getId),
            NON_NEGATIVE_LONG.fieldOf("total_shifts").forGetter(s -> s.getClock().getTotalShifts()),
            STOCKPILE_CODEC.fieldOf("stockpile").forGetter(Settlement::getStockpile),
            HOUSEHOLD_CODEC.listOf().fieldOf("households").forGetter(Settlement::getHouseholds),
            Codec.LONG.fieldOf("seed").forGetter(Settlement::getSeed)
    ).apply(instance, (id, totalShifts, stockpile, households, seed) ->
            new Settlement(id, new SimClock(totalShifts), stockpile, households, seed)
    ));

    /**
     * Codec serializing a solved {@link WfcTownGrid}.
     */
    public static final Codec<WfcTownGrid> WFC_GRID_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(3, 64).fieldOf("width").forGetter(WfcTownGrid::width),
            Codec.intRange(3, 64).fieldOf("depth").forGetter(WfcTownGrid::depth),
            Codec.STRING.comapFlatMap(
                    name -> {
                        try {
                            return DataResult.success(SettlementStage.valueOf(name));
                        } catch (IllegalArgumentException ex) {
                            return DataResult.error(() -> "Unknown settlement stage: " + name);
                        }
                    },
                    SettlementStage::name
            ).fieldOf("stage").forGetter(WfcTownGrid::stage),
            Codec.LONG.fieldOf("seed").forGetter(WfcTownGrid::seed),
            Codec.STRING.comapFlatMap(
                    name -> {
                        try {
                            return DataResult.success(WfcModule.valueOf(name));
                        } catch (IllegalArgumentException ex) {
                            return DataResult.error(() -> "Unknown WFC module: " + name);
                        }
                    },
                    WfcModule::name
            ).listOf().fieldOf("cells").forGetter(WfcTownGrid::cells)
    ).apply(instance, WfcTownGrid::new));

    /**
     * Codec serializing a physical {@link SettlementSite}.
     */
    public static final Codec<SettlementSite> SITE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("settlement_id").forGetter(SettlementSite::settlementId),
            Codec.INT.fieldOf("center_x").forGetter(SettlementSite::centerX),
            Codec.INT.fieldOf("center_y").forGetter(SettlementSite::centerY),
            Codec.INT.fieldOf("center_z").forGetter(SettlementSite::centerZ),
            WFC_GRID_CODEC.fieldOf("grid").forGetter(SettlementSite::grid),
            Codec.INT.listOf().optionalFieldOf("cell_heights", List.of()).forGetter(SettlementSite::cellHeights),
            Codec.BOOL.listOf().optionalFieldOf("water_cells", List.of()).forGetter(SettlementSite::waterCells)
    ).apply(instance, SettlementSite::new));

    /**
     * Root codec for {@link WorldLedgerSavedData} stored under {@code data/settlement/world_ledger.dat}.
     */
    public static final Codec<WorldLedgerSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.optionalFieldOf("schema_version", CURRENT_SCHEMA_VERSION).forGetter(sd -> sd.schemaVersion),
            NON_NEGATIVE_LONG.optionalFieldOf("last_simulated_tick", 0L)
                    .forGetter(sd -> sd.lastSimulatedTick),
            SETTLEMENT_CODEC.listOf().optionalFieldOf("settlements", List.of())
                    .forGetter(sd -> new ArrayList<>(sd.settlements.values())),
            SITE_CODEC.listOf().optionalFieldOf("sites", List.of())
                    .forGetter(sd -> new ArrayList<>(sd.sites.values()))
    ).apply(instance, WorldLedgerSavedData::new));

    /**
     * World-wide {@link SavedDataType} registered under {@code data/settlement/world_ledger.dat}.
     */
    public static final SavedDataType<WorldLedgerSavedData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(SettlementMod.MODID, "world_ledger"),
            WorldLedgerSavedData::new,
            CODEC
    );

    private final long schemaVersion;
    private final Map<UUID, Settlement> settlements = new LinkedHashMap<>();
    private final Map<UUID, SettlementSite> sites = new LinkedHashMap<>();
    private long lastSimulatedTick;

    /**
     * Default constructor invoked by {@link SavedDataType} when no ledger file exists yet.
     */
    public WorldLedgerSavedData() {
        this(CURRENT_SCHEMA_VERSION, 0L, List.of(), List.of());
    }

    /**
     * Deserialization constructor invoked by {@link #CODEC}.
     *
     * @param schemaVersion     persisted ledger schema version
     * @param lastSimulatedTick last fully simulated game tick
     * @param loaded            deserialized settlements to index by {@link UUID}
     * @param loadedSites       deserialized spatial WFC sites
     */
    private WorldLedgerSavedData(
            long schemaVersion,
            long lastSimulatedTick,
            List<Settlement> loaded,
            List<SettlementSite> loadedSites
    ) {
        this.schemaVersion = schemaVersion;
        this.lastSimulatedTick = Math.max(0L, lastSimulatedTick);
        for (int i = 0, n = loaded.size(); i < n; i++) {
            Settlement settlement = loaded.get(i);
            this.settlements.put(settlement.getId(), settlement);
        }
        for (int i = 0, n = loadedSites.size(); i < n; i++) {
            SettlementSite site = loadedSites.get(i);
            this.sites.put(site.settlementId(), site);
        }
    }

    /**
     * Retrieves or creates the server-wide {@link WorldLedgerSavedData} attached to {@link MinecraftServer}.
     *
     * @param server active dedicated or integrated {@link MinecraftServer}
     * @return loaded or newly created {@link WorldLedgerSavedData}
     */
    public static WorldLedgerSavedData getOrCreate(MinecraftServer server) {
        if (server == null) {
            throw new IllegalArgumentException("server must not be null");
        }
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    /**
     * Registers or updates a settlement in the ledger and marks data dirty for disk save.
     *
     * @param settlement non-null settlement aggregate
     * @throws IllegalArgumentException if {@code settlement} is {@code null}
     */
    public void putSettlement(Settlement settlement) {
        if (settlement == null) {
            throw new IllegalArgumentException("settlement must not be null");
        }
        this.settlements.put(settlement.getId(), settlement);
        // Critical Engine Safeguard: tell Minecraft's SavedDataStorage to flush to disk
        this.setDirty();
    }

    /**
     * Marks the ledger dirty after mutating a retrieved {@link Settlement} in place.
     */
    public void markUpdated() {
        this.setDirty();
    }

    /**
     * Returns an unmodifiable view of all persisted settlements keyed by {@link UUID}.
     *
     * @return map of settlement ID to {@link Settlement}
     */
    public Map<UUID, Settlement> getSettlements() {
        return Collections.unmodifiableMap(this.settlements);
    }

    /**
     * Registers or updates a spatial {@link SettlementSite} and marks the ledger dirty.
     *
     * @param site non-null settlement site
     * @throws IllegalArgumentException if {@code site} is {@code null}
     */
    public void putSite(SettlementSite site) {
        if (site == null) {
            throw new IllegalArgumentException("site must not be null");
        }
        this.sites.put(site.settlementId(), site);
        this.setDirty();
    }

    /**
     * Removes both the simulation record and spatial site for {@code settlementId}.
     *
     * @param settlementId settlement UUID to remove
     * @return {@code true} if at least one record was removed
     * @throws IllegalArgumentException if {@code settlementId} is {@code null}
     */
    public boolean removeSettlementAndSite(UUID settlementId) {
        if (settlementId == null) {
            throw new IllegalArgumentException("settlementId must not be null");
        }
        boolean removedSettlement = this.settlements.remove(settlementId) != null;
        boolean removedSite = this.sites.remove(settlementId) != null;
        if (removedSettlement || removedSite) {
            this.setDirty();
            return true;
        }
        return false;
    }

    /**
     * Returns the spatial site for {@code settlementId}, if chartered.
     *
     * @param settlementId settlement identifier
     * @return optional site
     */
    public Optional<SettlementSite> getSite(UUID settlementId) {
        return settlementId == null ? Optional.empty() : Optional.ofNullable(this.sites.get(settlementId));
    }

    /**
     * Returns an unmodifiable view of all chartered {@link SettlementSite}s keyed by UUID.
     *
     * @return map of settlement ID to site
     */
    public Map<UUID, SettlementSite> getSites() {
        return Collections.unmodifiableMap(this.sites);
    }

    /**
     * Finds the closest chartered site whose center is within {@code maxRadius} blocks of {@code (x, z)}.
     *
     * @param x         query world X
     * @param z         query world Z
     * @param maxRadius inclusive horizontal search radius ({@code >= 0})
     * @return nearest site within radius, or empty
     */
    public Optional<SettlementSite> findNearestSite(int x, int z, int maxRadius) {
        if (maxRadius < 0) {
            throw new IllegalArgumentException("maxRadius must be >= 0");
        }
        long maxDistSq = (long) maxRadius * maxRadius;
        SettlementSite best = null;
        long bestDistSq = Long.MAX_VALUE;
        for (SettlementSite site : this.sites.values()) {
            long distSq = site.horizontalDistanceSquared(x, z);
            if (distSq <= maxDistSq && distSq < bestDistSq) {
                best = site;
                bestDistSq = distSq;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * @return persisted schema version of this ledger
     */
    public long getSchemaVersion() {
        return this.schemaVersion;
    }

    /**
     * Returns the last game tick for which every settlement was simulated.
     *
     * @return non-negative tick
     */
    public long getLastSimulatedTick() {
        return this.lastSimulatedTick;
    }

    /**
     * Advances the catch-up watermark without ever moving it backwards.
     * <p>
     * Marks the ledger dirty only when the tick actually changes.
     *
     * @param tick current game tick ({@code >= 0})
     */
    public void setLastSimulatedTick(long tick) {
        if (tick < 0L) {
            throw new IllegalArgumentException("tick must be >= 0");
        }
        if (tick > this.lastSimulatedTick) {
            this.lastSimulatedTick = tick;
            this.setDirty();
        }
    }
}
