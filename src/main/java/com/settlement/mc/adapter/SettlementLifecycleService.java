package com.settlement.mc.adapter;

import com.settlement.mc.ai.SettlementBrainInjector;
import com.settlement.mc.ai.SettlementMemories;
import com.settlement.mc.ai.SettlementProfessions;
import com.settlement.mc.persistence.WorldLedgerSavedData;
import com.settlement.sim.core.town.Household;
import com.settlement.sim.core.town.Settlement;
import com.settlement.sim.core.town.SettlementSite;
import com.settlement.sim.core.town.SettlementStage;
import com.settlement.sim.core.town.Stockpile;
import com.settlement.sim.core.town.WfcTownGrid;
import com.settlement.sim.core.town.WfcTownSolver;
import com.settlement.sim.core.world.SimClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Coordinates founding, concentric terrain-aware WFC evolution, live tick-driven growth,
 * dismantling, diverse citizen pods, iron golem protectors, and ephemeral particle feedback
 * for chartered settlements on an authoritative {@link ServerLevel}.
 */
public final class SettlementLifecycleService {

    /** Number of founder villagers in a newly established wool-tent outpost. */
    public static final int FOUNDER_POD_SIZE = 4;

    /** Maximum physical citizen villager entities maintained automatically per settlement. */
    public static final int MAX_POD_CITIZENS = 24;

    /** Minimum radius from an existing settlement center where right-clicking evolves it. */
    public static final int CHARTER_RADIUS = 20;

    /** Minimum radius searched when sneaking with the staff or running {@code /settlement remove}. */
    public static final int DISMANTLE_RADIUS = 40;

    /** Communal granary capacity supporting growth all the way through {@link SettlementStage#REGION}. */
    private static final long GRANARY_CAPACITY = 50_000L;

    /** Perimeter particle spacing in blocks. */
    private static final int PARTICLE_STEP = 3;

    private SettlementLifecycleService() {
    }

    /**
     * Right-click action: evolves the nearest settlement whose expanded footprint covers
     * {@code clickedPos}, or founds a new 4-villager {@code 15x15} wool-tent outpost centered on it.
     *
     * @param level      authoritative server level
     * @param clickedPos target ground block
     * @param player     interacting player (may be {@code null} from commands)
     */
    public static void foundOrEvolve(ServerLevel level, BlockPos clickedPos, Player player) {
        WorldLedgerSavedData ledger = WorldLedgerSavedData.getOrCreate(level.getServer());
        Optional<SettlementSite> existing = findSiteNear(ledger, clickedPos.getX(), clickedPos.getZ(), CHARTER_RADIUS);
        if (existing.isPresent()) {
            evolveSite(level, ledger, existing.get(), player);
            return;
        }
        foundOutpost(level, ledger, clickedPos, player);
    }

    /**
     * Finds the nearest chartered site within {@code max(minRadius, siteHalfWidth + 10)} blocks
     * so expanded {@code 45x45} cities and {@code 55x55} capitals remain easy to interact with.
     *
     * @param ledger    world ledger
     * @param x         query X
     * @param z         query Z
     * @param minRadius minimum search radius
     * @return nearest matching site, if any
     */
    public static Optional<SettlementSite> findSiteNear(
            WorldLedgerSavedData ledger, int x, int z, int minRadius) {
        SettlementSite best = null;
        long bestDistSq = Long.MAX_VALUE;
        for (SettlementSite site : ledger.getSites().values()) {
            int reach = Math.max(minRadius, site.grid().footprintBlocksWidth() / 2 + 12);
            long distSq = site.horizontalDistanceSquared(x, z);
            if (distSq <= (long) reach * reach && distSq < bestDistSq) {
                best = site;
                bestDistSq = distSq;
            }
        }
        return Optional.ofNullable(best);
    }

    private static void foundOutpost(
            ServerLevel level, WorldLedgerSavedData ledger, BlockPos center, Player player) {
        int starterModules = WfcTownSolver.gridSizeForStage(SettlementStage.HAMLET);
        int size = starterModules * WfcTownGrid.MODULE_SIZE;
        int half = size / 2;

        TerrainHeightPlanner.ColumnProbe probe = TerrainHeightPlanner.probeNaturalSurface(
                level, center.getX(), center.getZ());
        int groundY = probe.valid() ? probe.surfaceY() : center.getY();

        if (!TerrainHeightPlanner.isScenicFoundingSite(level, new BlockPos(center.getX(), groundY, center.getZ()), half)) {
            spawnPerimeterParticles(level, center.getX(), groundY, center.getZ(), half, ParticleTypes.CRIT);
            sendFeedback(player, "Site at (" + center.getX() + ", " + center.getZ()
                    + ") is mostly water, cliff, or unloaded for a " + size + "x" + size + " outpost.");
            return;
        }

        UUID settlementId = UUID.randomUUID();
        long seed = Double.doubleToLongBits(center.getX() * 341873128712.0 + center.getZ() * 132897987541.0)
                ^ level.getSeed();

        TerrainHeightPlanner.SampledTerrain terrain = TerrainHeightPlanner.sampleGrid(
                level, center.getX(), groundY, center.getZ(),
                starterModules, starterModules, SettlementStage.HAMLET, null);
        WfcTownGrid grid = WfcTownSolver.solve(
                starterModules, starterModules, SettlementStage.HAMLET, seed, terrain.waterMask());

        Stockpile stockpile = new Stockpile(GRANARY_CAPACITY);
        stockpile.depositSeed(120L);
        stockpile.depositCalories(600L);
        Settlement settlement = new Settlement(
                settlementId,
                new SimClock(),
                stockpile,
                List.of(
                        new Household(UUID.randomUUID(), 2, 0, 160L, 20L),
                        new Household(UUID.randomUUID(), 2, 0, 160L, 20L)
                ),
                seed
        );
        SettlementSite site = new SettlementSite(
                settlementId, center.getX(), groundY, center.getZ(),
                grid, terrain.cellHeights(), terrain.waterCells());

        ledger.putSettlement(settlement);
        ledger.putSite(site);
        OutpostPlacer.placeInitial(level, site, ledger.getSites().values());

        int citizens = ensureCitizenPod(level, site, FOUNDER_POD_SIZE, 1);
        spawnPerimeterParticles(level, center.getX(), groundY, center.getZ(), half, ParticleTypes.HAPPY_VILLAGER);
        level.playSound(null, new BlockPos(center.getX(), groundY + 1, center.getZ()),
                SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.0F, 1.0F);
        sendFeedback(player, "Founded " + stageLabel(SettlementStage.HAMLET)
                + " (" + size + "x" + size + ", " + citizens + " villagers) at ("
                + center.getX() + ", " + center.getZ()
                + "). Right-click to evolve, Sneak+Right-click to dismantle, or speed ticks to watch it grow!");
    }

    /**
     * Evolves an existing {@link SettlementSite} by one stage via concentric terrain-aware WFC,
     * keeping the economic {@link Settlement} synchronized.
     *
     * @param level  authoritative server level
     * @param ledger world ledger
     * @param site   target site
     * @param player invoking player (optional)
     * @return {@code true} if the settlement advanced a stage
     */
    public static boolean evolveSite(
            ServerLevel level, WorldLedgerSavedData ledger, SettlementSite site, Player player) {
        SettlementStage current = site.grid().stage();
        Optional<SettlementStage> nextOpt = nextStage(current);
        int half = site.grid().footprintBlocksWidth() / 2;

        if (nextOpt.isEmpty()) {
            spawnPerimeterParticles(level, site.centerX(), site.centerY(), site.centerZ(), half, ParticleTypes.ENCHANT);
            sendFeedback(player, "Settlement at (" + site.centerX() + ", " + site.centerZ()
                    + ") is already at max stage (" + stageLabel(current) + ").");
            return false;
        }
        return evolveSiteToStage(level, ledger, site, nextOpt.get(), player);
    }

    /**
     * Evolves an existing {@link SettlementSite} concentrically to {@code targetStage} (used by
     * both manual charter upgrades and automatic live tick-driven growth).
     *
     * @param level       authoritative server level
     * @param ledger      world ledger
     * @param site        current spatial site
     * @param targetStage desired higher stage
     * @param player      invoking player (when {@code null}, broadcasts milestone to nearby players)
     * @return {@code true} if the site evolved
     */
    public static boolean evolveSiteToStage(
            ServerLevel level,
            WorldLedgerSavedData ledger,
            SettlementSite site,
            SettlementStage targetStage,
            Player player
    ) {
        if (targetStage.ordinal() <= site.grid().stage().ordinal()) {
            return false;
        }
        int nextDim = Math.max(site.grid().width(), WfcTownSolver.gridSizeForStage(targetStage));
        TerrainHeightPlanner.SampledTerrain terrain = TerrainHeightPlanner.sampleGrid(
                level, site.centerX(), site.centerY(), site.centerZ(),
                nextDim, nextDim, targetStage, site);

        WfcTownGrid upgradedGrid = WfcTownSolver.evolve(site.grid(), targetStage, terrain.waterMask());
        SettlementSite upgradedSite = site.withGridAndTerrain(
                upgradedGrid, terrain.cellHeights(), terrain.waterCells());

        Settlement model = ledger.getSettlements().get(site.settlementId());
        if (model != null) {
            model.ensureStageAtLeast(targetStage);
            ledger.markUpdated();
        }
        ledger.putSite(upgradedSite);
        OutpostPlacer.applyEvolution(level, site, upgradedSite, ledger.getSites().values());

        int targetCitizens = citizenPodSizeFor(targetStage);
        int keepers = targetStage.ordinal() >= SettlementStage.CITY.ordinal() ? 2 : 1;
        int citizens = ensureCitizenPod(level, upgradedSite, targetCitizens, keepers);
        if (targetStage.ordinal() >= SettlementStage.TOWN.ordinal()) {
            ensureProtectorGolems(level, upgradedSite, targetStage.ordinal() >= SettlementStage.CITY.ordinal() ? 2 : 1);
        }

        int newHalf = upgradedGrid.footprintBlocksWidth() / 2;
        spawnPerimeterParticles(level, upgradedSite.centerX(), upgradedSite.centerY(), upgradedSite.centerZ(),
                newHalf, ParticleTypes.HAPPY_VILLAGER);
        level.playSound(null, new BlockPos(upgradedSite.centerX(), upgradedSite.centerY() + 2, upgradedSite.centerZ()),
                SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.4F, 1.0F);

        String message = "Evolved settlement to " + stageLabel(targetStage)
                + " (" + upgradedGrid.footprintBlocksWidth() + "x" + upgradedGrid.footprintBlocksDepth()
                + ", " + citizens + " citizens)!";
        if (player != null) {
            sendFeedback(player, message);
        } else {
            notifyNearbyPlayers(level, upgradedSite, message);
        }
        return true;
    }

    /**
     * Sneak+Right-click / command action: dismantles the nearest settlement, cancels pending
     * construction, clears structures, un-charters citizens, and deletes its ledger entry.
     *
     * @param level   authoritative server level
     * @param nearPos reference block position
     * @param player  invoking player (optional)
     * @return {@code true} if a settlement was found and removed
     */
    public static boolean dismantleNearest(ServerLevel level, BlockPos nearPos, Player player) {
        WorldLedgerSavedData ledger = WorldLedgerSavedData.getOrCreate(level.getServer());
        Optional<SettlementSite> found = findSiteNear(ledger, nearPos.getX(), nearPos.getZ(), DISMANTLE_RADIUS);
        if (found.isEmpty()) {
            sendFeedback(player, "No chartered settlement nearby to dismantle.");
            return false;
        }
        SettlementSite site = found.get();
        int half = site.grid().footprintBlocksWidth() / 2;

        OutpostPlacer.dismantle(level, site);
        uncharterCitizens(level, site);
        ledger.removeSettlementAndSite(site.settlementId());

        spawnPerimeterParticles(level, site.centerX(), site.centerY(), site.centerZ(), half, ParticleTypes.CLOUD);
        sendFeedback(player, "Dismantled " + stageLabel(site.grid().stage())
                + " at (" + site.centerX() + ", " + site.centerZ() + ").");
        return true;
    }

    private static int citizenPodSizeFor(SettlementStage stage) {
        return switch (stage) {
            case HAMLET -> FOUNDER_POD_SIZE;
            case VILLAGE -> 8;
            case TOWN -> 14;
            case CITY -> 20;
            case REGION -> MAX_POD_CITIZENS;
        };
    }

    private static int ensureCitizenPod(
            ServerLevel level, SettlementSite site, int desiredCount, int desiredGranaryKeepers) {
        int half = site.grid().footprintBlocksWidth() / 2 + 10;
        AABB area = new AABB(
                site.centerX() - half, site.centerY() - 12.0, site.centerZ() - half,
                site.centerX() + half, site.centerY() + 24.0, site.centerZ() + half
        );
        List<Villager> nearby = level.getEntitiesOfClass(Villager.class, area);
        int count = 0;
        int keeperCount = 0;
        for (int i = 0, n = nearby.size(); i < n; i++) {
            Villager villager = nearby.get(i);
            villager.setData(SettlementMemories.CITIZEN_ATTACHMENT, true);
            SettlementBrainInjector.inject(villager);
            villager.getBrain().setMemory(SettlementMemories.SETTLEMENT_CITIZEN.get(), true);
            if (villager.getVillagerData().profession().is(SettlementProfessions.GRANARY_KEEPER.getKey())) {
                keeperCount++;
            }
            count++;
        }

        // Spawn additional citizens along cardinal road squares outside the center landmark
        int[][] spawnOffsets = {{3, 0}, {-3, 0}, {0, 3}, {0, -3}, {6, 0}, {-6, 0}, {0, 6}, {0, -6}};
        int attempt = 0;
        while (count < desiredCount) {
            Villager spawned = EntityType.VILLAGER.create(level, EntitySpawnReason.EVENT);
            if (spawned == null) {
                break;
            }
            int[] offset = spawnOffsets[attempt % spawnOffsets.length];
            int ring = 1 + (attempt / spawnOffsets.length);
            int sx = site.centerX() + offset[0] * ring;
            int sz = site.centerZ() + offset[1] * ring;
            TerrainHeightPlanner.ColumnProbe p = TerrainHeightPlanner.probeNaturalSurface(level, sx, sz);
            int sy = p.valid() ? p.surfaceY() + 1 : site.centerY() + 1;

            spawned.setPos(sx + 0.5, sy, sz + 0.5);
            spawned.setData(SettlementMemories.CITIZEN_ATTACHMENT, true);
            SettlementBrainInjector.inject(spawned);
            spawned.getBrain().setMemory(SettlementMemories.SETTLEMENT_CITIZEN.get(), true);
            if (keeperCount < desiredGranaryKeepers
                    && spawned.getVillagerData().profession().is(VillagerProfession.NONE)) {
                SettlementProfessions.assignGranaryKeeper(spawned);
                keeperCount++;
            }
            if (level.addFreshEntity(spawned)) {
                count++;
            }
            attempt++;
        }
        return count;
    }

    private static void ensureProtectorGolems(ServerLevel level, SettlementSite site, int desiredGolems) {
        int half = site.grid().footprintBlocksWidth() / 2 + 10;
        AABB area = new AABB(
                site.centerX() - half, site.centerY() - 12.0, site.centerZ() - half,
                site.centerX() + half, site.centerY() + 24.0, site.centerZ() + half
        );
        int existing = level.getEntitiesOfClass(IronGolem.class, area).size();
        int[][] offsets = {{8, 0}, {-8, 0}, {0, 8}, {0, -8}};
        int idx = 0;
        while (existing < desiredGolems && idx < offsets.length) {
            IronGolem golem = EntityType.IRON_GOLEM.create(level, EntitySpawnReason.EVENT);
            if (golem == null) {
                break;
            }
            int gx = site.centerX() + offsets[idx][0];
            int gz = site.centerZ() + offsets[idx][1];
            TerrainHeightPlanner.ColumnProbe p = TerrainHeightPlanner.probeNaturalSurface(level, gx, gz);
            int gy = p.valid() ? p.surfaceY() + 1 : site.centerY() + 1;
            golem.setPos(gx + 0.5, gy, gz + 0.5);
            golem.setPlayerCreated(false);
            if (level.addFreshEntity(golem)) {
                existing++;
            }
            idx++;
        }
    }

    private static void uncharterCitizens(ServerLevel level, SettlementSite site) {
        int half = site.grid().footprintBlocksWidth() / 2 + 12;
        AABB area = new AABB(
                site.centerX() - half, site.centerY() - 12.0, site.centerZ() - half,
                site.centerX() + half, site.centerY() + 24.0, site.centerZ() + half
        );
        for (Villager villager : level.getEntitiesOfClass(Villager.class, area)) {
            villager.setData(SettlementMemories.CITIZEN_ATTACHMENT, false);
            villager.getBrain().eraseMemory(SettlementMemories.SETTLEMENT_CITIZEN.get());
            villager.getBrain().eraseMemory(SettlementMemories.SETTLEMENT_TASK_TARGET.get());
            villager.getBrain().eraseMemory(SettlementMemories.SETTLEMENT_BUILD_TARGET.get());
            SettlementBrainInjector.taskBoard(level).releaseAll(villager.getUUID());
        }
    }

    private static void spawnPerimeterParticles(
            ServerLevel level, int centerX, int baseY, int centerZ, int half, ParticleOptions particle) {
        int minX = centerX - half;
        int minZ = centerZ - half;
        int maxX = centerX + half;
        int maxZ = centerZ + half;

        for (int x = minX; x <= maxX; x += PARTICLE_STEP) {
            level.sendParticles(particle, x + 0.5, baseY + 1.5, minZ + 0.5, 2, 0.1, 0.3, 0.1, 0.01);
            level.sendParticles(particle, x + 0.5, baseY + 1.5, maxZ + 0.5, 2, 0.1, 0.3, 0.1, 0.01);
        }
        for (int z = minZ; z <= maxZ; z += PARTICLE_STEP) {
            level.sendParticles(particle, minX + 0.5, baseY + 1.5, z + 0.5, 2, 0.1, 0.3, 0.1, 0.01);
            level.sendParticles(particle, maxX + 0.5, baseY + 1.5, z + 0.5, 2, 0.1, 0.3, 0.1, 0.01);
        }
    }

    private static void notifyNearbyPlayers(ServerLevel level, SettlementSite site, String message) {
        int radius = site.grid().footprintBlocksWidth() + 64;
        long maxDistSq = (long) radius * radius;
        Component component = Component.literal("[Settlement] " + message);
        for (ServerPlayer p : level.players()) {
            if (site.horizontalDistanceSquared(p.blockPosition().getX(), p.blockPosition().getZ()) <= maxDistSq) {
                p.sendSystemMessage(component);
            }
        }
    }

    private static Optional<SettlementStage> nextStage(SettlementStage current) {
        SettlementStage[] all = SettlementStage.values();
        int nextIdx = current.ordinal() + 1;
        return nextIdx < all.length ? Optional.of(all[nextIdx]) : Optional.empty();
    }

    /**
     * Human-readable stage title for chat feedback and commands.
     *
     * @param stage hierarchy stage
     * @return display name
     */
    public static String stageLabel(SettlementStage stage) {
        return switch (stage) {
            case HAMLET -> "Hamlet Outpost";
            case VILLAGE -> "Village";
            case TOWN -> "Market Town";
            case CITY -> "Cathedral City";
            case REGION -> "Regional Capital";
        };
    }

    private static void sendFeedback(Player player, String message) {
        if (player != null) {
            player.sendSystemMessage(Component.literal("[Settlement] " + message));
        }
    }
}
