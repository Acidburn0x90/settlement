package com.settlement.sim.core.town;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Bitmask-based Wave Function Collapse (WFC) solver for concentric, terrain-aware Conzenian
 * town layouts.
 * <p>
 * Expands concentrically across hierarchy stages ({@code 3x3} HAMLET → {@code 5x5} VILLAGE →
 * {@code 7x7} TOWN → {@code 9x9} CITY → {@code 11x11} REGION), preserving road axes and inner
 * plots in place, forming a monumental {@code 3x3}-module cathedral complex in cities, and
 * routing timber/stone bridges and riverside docks automatically over water parcels.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class WfcTownSolver {

    /** Legacy default grid size ({@code 5x5} modules = {@code 25x25} blocks). */
    public static final int DEFAULT_GRID_SIZE = 5;

    private static final WfcModule[] MODULES = WfcModule.values();
    private static final int[] COMPATIBLE_MASKS = buildCompatibleMasks();
    private static final int[] DX = {1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 1, -1};
    private static final int MAX_ATTEMPTS = 12;

    private WfcTownSolver() {
    }

    /**
     * Returns the canonical odd module grid dimension for {@code stage}, enabling outward
     * concentric growth as a settlement matures.
     *
     * @param stage settlement hierarchy stage
     * @return square grid dimension in {@code 5x5}-block modules ({@code 3..11})
     */
    public static int gridSizeForStage(SettlementStage stage) {
        if (stage == null) {
            throw new IllegalArgumentException("stage must not be null");
        }
        return switch (stage) {
            case HAMLET -> 3;   // 15x15 blocks (4-villager wool-tent outpost)
            case VILLAGE -> 5;  // 25x25 blocks (well, timber cottages, granary, farms)
            case TOWN -> 7;     // 35x35 blocks (market, 2F townhouses, smithy, tavern, guildhall)
            case CITY -> 9;     // 45x45 blocks (3x3 gothic cathedral, fountains, manors, citadel walls)
            case REGION -> 11;  // 55x55 blocks (regional capital + expanded outer districts)
        };
    }

    private static int[] buildCompatibleMasks() {
        int[] masks = new int[MODULES.length];
        for (int i = 0; i < MODULES.length; i++) {
            int mask = 0;
            WfcSocket socket = MODULES[i].socket();
            for (int j = 0; j < MODULES.length; j++) {
                if (socket.compatibleWith(MODULES[j].socket())) {
                    mask |= 1 << j;
                }
            }
            masks[i] = mask;
        }
        return masks;
    }

    /**
     * Solves a deterministic dry-land WFC town layout for {@code stage}.
     *
     * @param width grid width in modules ({@code >= 3})
     * @param depth grid depth in modules ({@code >= 3})
     * @param stage target hierarchy stage
     * @param seed  deterministic RNG seed
     * @return solved immutable {@link WfcTownGrid}
     */
    public static WfcTownGrid solve(int width, int depth, SettlementStage stage, long seed) {
        return solve(width, depth, stage, seed, null);
    }

    /**
     * Solves a deterministic terrain-aware WFC town layout for {@code stage}, pinning bridges
     * and riverside docks automatically onto parcels flagged in {@code waterMask}.
     *
     * @param width     grid width in modules ({@code >= 3})
     * @param depth     grid depth in modules ({@code >= 3})
     * @param stage     target hierarchy stage
     * @param seed      deterministic RNG seed
     * @param waterMask optional row-major water flags ({@code null} means all dry)
     * @return solved immutable {@link WfcTownGrid}
     */
    public static WfcTownGrid solve(
            int width, int depth, SettlementStage stage, long seed, boolean[] waterMask) {
        if (width < 3 || depth < 3) {
            throw new IllegalArgumentException("width and depth must be >= 3");
        }
        if (stage == null) {
            throw new IllegalArgumentException("stage must not be null");
        }
        int total = Math.multiplyExact(width, depth);
        if (waterMask != null && waterMask.length != total) {
            throw new IllegalArgumentException("waterMask length must equal width * depth (" + total + ")");
        }

        int baseMask = dryStageMask(stage);
        int[] pinned = new int[total];
        Arrays.fill(pinned, -1);

        int cx = width / 2;
        int cz = depth / 2;
        pinCoreAndAvenues(pinned, width, depth, cx, cz, stage, waterMask);
        pinStageAnchors(pinned, width, depth, cx, cz, stage, waterMask);
        pinWaterFeatures(pinned, width, depth, cx, cz, stage, waterMask);

        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            WfcTownGrid solved = tryCollapse(
                    width, depth, stage, seed, seed + attempt * 0x9E3779B97F4A7C15L, baseMask, pinned);
            if (solved != null) {
                return solved;
            }
        }
        return deterministicFallback(width, depth, stage, seed, pinned);
    }

    /**
     * Evolves an existing {@link WfcTownGrid} to {@code nextStage}, expanding concentrically
     * whenever {@link #gridSizeForStage(SettlementStage)} exceeds the previous dimensions.
     *
     * @param previous  existing solved town grid
     * @param nextStage target hierarchy stage ({@code ordinal >= previous.stage().ordinal()})
     * @return evolved immutable {@link WfcTownGrid}
     */
    public static WfcTownGrid evolve(WfcTownGrid previous, SettlementStage nextStage) {
        return evolve(previous, nextStage, null);
    }

    /**
     * Evolves an existing {@link WfcTownGrid} concentrically to {@code nextStage} with terrain
     * water awareness so newly claimed outer rings form bridges and docks over rivers.
     *
     * @param previous      existing solved town grid
     * @param nextStage     target hierarchy stage ({@code ordinal >= previous.stage().ordinal()})
     * @param nextWaterMask optional row-major water flags for the evolved grid size
     * @return evolved immutable {@link WfcTownGrid}
     */
    public static WfcTownGrid evolve(
            WfcTownGrid previous, SettlementStage nextStage, boolean[] nextWaterMask) {
        if (previous == null || nextStage == null) {
            throw new IllegalArgumentException("previous and nextStage must not be null");
        }
        if (nextStage.ordinal() < previous.stage().ordinal()) {
            throw new IllegalArgumentException("cannot downgrade stage from " + previous.stage() + " to " + nextStage);
        }
        if (nextStage == previous.stage()) {
            return previous;
        }

        int targetDim = gridSizeForStage(nextStage);
        int width = Math.max(previous.width(), targetDim);
        int depth = Math.max(previous.depth(), targetDim);
        int total = Math.multiplyExact(width, depth);
        if (nextWaterMask != null && nextWaterMask.length != total) {
            throw new IllegalArgumentException("nextWaterMask length must equal evolved width * depth (" + total + ")");
        }

        int cx = width / 2;
        int cz = depth / 2;
        int offsetX = cx - previous.centerX();
        int offsetZ = cz - previous.centerZ();

        int baseMask = dryStageMask(nextStage);
        int[] pinned = new int[total];
        Arrays.fill(pinned, -1);

        pinCoreAndAvenues(pinned, width, depth, cx, cz, nextStage, nextWaterMask);

        // Preserve & monotonically upgrade previously built inner plots around the center.
        for (int pz = 0; pz < previous.depth(); pz++) {
            for (int px = 0; px < previous.width(); px++) {
                int gx = px + offsetX;
                int gz = pz + offsetZ;
                if (gx < 0 || gx >= width || gz < 0 || gz >= depth) {
                    continue;
                }
                int idx = gz * width + gx;
                if (pinned[idx] >= 0) {
                    continue;
                }
                boolean isWater = nextWaterMask != null && nextWaterMask[idx];
                WfcModule prevModule = previous.moduleAt(px, pz);
                if (prevModule.isRoad()) {
                    pinned[idx] = isWater
                            ? WfcModule.bridgeFor(nextStage).ordinal()
                            : WfcModule.roadFor(nextStage).ordinal();
                    continue;
                }
                if (isWater) {
                    pinned[idx] = WfcModule.RIVERSIDE_DOCK.ordinal();
                    continue;
                }
                // Upgrade inner built cells in place; let outer ring & old perimeter re-collapse organically.
                boolean wasInner = !prevModule.isPerimeter()
                        && Math.abs(gx - cx) <= Math.max(1, previous.width() / 2);
                if (wasInner) {
                    WfcModule upgraded = prevModule.upgradeTarget(nextStage);
                    if (!upgraded.isWaterOnly()
                            && upgraded != WfcModule.CATHEDRAL_NAVE
                            && upgraded != WfcModule.CATHEDRAL_WING) {
                        pinned[idx] = upgraded.ordinal();
                    }
                }
            }
        }

        pinStageAnchors(pinned, width, depth, cx, cz, nextStage, nextWaterMask);
        pinWaterFeatures(pinned, width, depth, cx, cz, nextStage, nextWaterMask);

        long evolveSeed = previous.seed() ^ ((long) nextStage.ordinal() * 0xBF58476D1CE4E5B9L);
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            WfcTownGrid solved = tryCollapse(
                    width, depth, nextStage, previous.seed(), evolveSeed + attempt, baseMask, pinned);
            if (solved != null) {
                return solved;
            }
        }
        return deterministicFallback(width, depth, nextStage, previous.seed(), pinned);
    }

    private static void pinCoreAndAvenues(
            int[] pinned, int width, int depth, int cx, int cz, SettlementStage stage, boolean[] waterMask) {
        pinned[cz * width + cx] = WfcModule.centerpieceFor(stage).ordinal();

        boolean monumentCathedral = stage.ordinal() >= SettlementStage.CITY.ordinal()
                && width >= 7 && depth >= 7;
        if (monumentCathedral) {
            // 3x3-module (15x15 block) monumental Gothic Stone-Brick Cathedral complex!
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    pinned[(cz + dz) * width + (cx + dx)] = WfcModule.CATHEDRAL_WING.ordinal();
                }
            }
        }

        // Pin continuous cardinal avenues from core out to all 4 perimeter gates (using bridges on water).
        int startDist = monumentCathedral ? 2 : 1;
        for (int dir = 0; dir < 4; dir++) {
            int step = startDist;
            while (true) {
                int nx = cx + DX[dir] * step;
                int nz = cz + DZ[dir] * step;
                if (nx < 0 || nx >= width || nz < 0 || nz >= depth) {
                    break;
                }
                int idx = nz * width + nx;
                boolean isWater = waterMask != null && waterMask[idx];
                pinned[idx] = isWater
                        ? WfcModule.bridgeFor(stage).ordinal()
                        : WfcModule.roadFor(stage).ordinal();
                step++;
            }
        }

        // In CITY and REGION, add an inner ring road around the cathedral/plaza and fortified citadel walls.
        if (stage.ordinal() >= SettlementStage.CITY.ordinal() && width >= 9 && depth >= 9) {
            int ringDist = 2;
            for (int gx = cx - ringDist; gx <= cx + ringDist; gx++) {
                pinRoadIfUnpinned(pinned, width, gx, cz - ringDist, stage, waterMask);
                pinRoadIfUnpinned(pinned, width, gx, cz + ringDist, stage, waterMask);
            }
            for (int gz = cz - ringDist; gz <= cz + ringDist; gz++) {
                pinRoadIfUnpinned(pinned, width, cx - ringDist, gz, stage, waterMask);
                pinRoadIfUnpinned(pinned, width, cx + ringDist, gz, stage, waterMask);
            }
            // Crenellated perimeter citadel walls along the outer boundary (leaving cardinal gates & water open).
            for (int gx = 0; gx < width; gx++) {
                pinWallIfDryUnpinned(pinned, width, gx, 0, waterMask);
                pinWallIfDryUnpinned(pinned, width, gx, depth - 1, waterMask);
            }
            for (int gz = 0; gz < depth; gz++) {
                pinWallIfDryUnpinned(pinned, width, 0, gz, waterMask);
                pinWallIfDryUnpinned(pinned, width, width - 1, gz, waterMask);
            }
        }
    }

    private static void pinRoadIfUnpinned(
            int[] pinned, int width, int gx, int gz, SettlementStage stage, boolean[] waterMask) {
        int idx = gz * width + gx;
        if (pinned[idx] >= 0) {
            return;
        }
        boolean isWater = waterMask != null && waterMask[idx];
        pinned[idx] = isWater
                ? WfcModule.bridgeFor(stage).ordinal()
                : WfcModule.roadFor(stage).ordinal();
    }

    private static void pinWallIfDryUnpinned(
            int[] pinned, int width, int gx, int gz, boolean[] waterMask) {
        int idx = gz * width + gx;
        if (pinned[idx] >= 0) {
            return;
        }
        if (waterMask != null && waterMask[idx]) {
            return;
        }
        pinned[idx] = WfcModule.CITADEL_WALL.ordinal();
    }

    private static void pinStageAnchors(
            int[] pinned, int width, int depth, int cx, int cz, SettlementStage stage, boolean[] waterMask) {
        switch (stage) {
            case HAMLET -> {
                pinIfDryOpen(pinned, width, depth, cx - 1, cz - 1, WfcModule.SUPPLY_CACHE, waterMask);
                pinIfDryOpen(pinned, width, depth, cx + 1, cz - 1, WfcModule.WOOL_TENT, waterMask);
                pinIfDryOpen(pinned, width, depth, cx - 1, cz + 1, WfcModule.WOOL_TENT, waterMask);
            }
            case VILLAGE -> {
                pinIfDryOpen(pinned, width, depth, cx - 1, cz - 1, WfcModule.GRANARY_BARN, waterMask);
                pinIfDryOpen(pinned, width, depth, cx + 1, cz + 1, WfcModule.FARM_PLOT, waterMask);
                pinIfDryOpen(pinned, width, depth, cx - 2, cz + 1, WfcModule.FARM_PLOT, waterMask);
            }
            case TOWN -> {
                pinIfDryOpen(pinned, width, depth, cx - 1, cz - 1, WfcModule.SMITHY_WORKSHOP, waterMask);
                pinIfDryOpen(pinned, width, depth, cx + 1, cz - 1, WfcModule.BAKERY_TAVERN, waterMask);
                pinIfDryOpen(pinned, width, depth, cx - 1, cz + 1, WfcModule.GUILDHALL, waterMask);
                pinIfDryOpen(pinned, width, depth, cx + 2, cz + 1, WfcModule.FARM_PLOT, waterMask);
            }
            case CITY, REGION -> {
                if (width >= 9 && depth >= 9) {
                    // Frame the 3x3 Gothic Cathedral plaza with twin diagonal civic fountains
                    forceDryAnchor(pinned, width, depth, cx - 2, cz - 2, WfcModule.CIVIC_FOUNTAIN, waterMask);
                    forceDryAnchor(pinned, width, depth, cx + 2, cz + 2, WfcModule.CIVIC_FOUNTAIN, waterMask);
                    pinIfDryOpen(pinned, width, depth, cx - 3, cz + 1, WfcModule.SMITHY_WORKSHOP, waterMask);
                    pinIfDryOpen(pinned, width, depth, cx + 3, cz + 1, WfcModule.GUILDHALL, waterMask);
                    pinIfDryOpen(pinned, width, depth, cx - 1, cz + 3, WfcModule.BAKERY_TAVERN, waterMask);
                } else {
                    pinIfDryOpen(pinned, width, depth, cx - 1, cz - 1, WfcModule.SMITHY_WORKSHOP, waterMask);
                    pinIfDryOpen(pinned, width, depth, cx + 1, cz - 1, WfcModule.GUILDHALL, waterMask);
                    pinIfDryOpen(pinned, width, depth, cx - 1, cz + 1, WfcModule.BAKERY_TAVERN, waterMask);
                }
            }
        }
    }

    private static void forceDryAnchor(
            int[] pinned, int width, int depth, int gx, int gz, WfcModule module, boolean[] waterMask) {
        if (gx <= 0 || gx >= width - 1 || gz <= 0 || gz >= depth - 1) {
            return;
        }
        int idx = gz * width + gx;
        if (waterMask != null && waterMask[idx]) {
            return;
        }
        pinned[idx] = module.ordinal();
    }

    private static void pinIfDryOpen(
            int[] pinned, int width, int depth, int gx, int gz, WfcModule module, boolean[] waterMask) {
        if (gx < 0 || gx >= width || gz < 0 || gz >= depth) {
            return;
        }
        int idx = gz * width + gx;
        if (pinned[idx] >= 0) {
            return;
        }
        if (waterMask != null && waterMask[idx]) {
            return;
        }
        pinned[idx] = module.ordinal();
    }

    private static void pinWaterFeatures(
            int[] pinned, int width, int depth, int cx, int cz, SettlementStage stage, boolean[] waterMask) {
        if (waterMask == null) {
            return;
        }
        for (int gz = 0; gz < depth; gz++) {
            for (int gx = 0; gx < width; gx++) {
                int idx = gz * width + gx;
                if (!waterMask[idx] || pinned[idx] >= 0) {
                    continue;
                }
                if (gx == cx || gz == cz) {
                    pinned[idx] = WfcModule.bridgeFor(stage).ordinal();
                } else {
                    pinned[idx] = WfcModule.RIVERSIDE_DOCK.ordinal();
                }
            }
        }
    }

    private static WfcTownGrid tryCollapse(
            int width,
            int depth,
            SettlementStage stage,
            long gridSeed,
            long rngSeed,
            int baseMask,
            int[] pinned
    ) {
        int total = width * depth;
        int[] domains = new int[total];
        int[] queue = new int[total * 4];
        boolean[] inQueue = new boolean[total];
        int cx = width / 2;
        int cz = depth / 2;

        int excludedCore = (1 << WfcModule.centerpieceFor(stage).ordinal())
                | (1 << WfcModule.CATHEDRAL_NAVE.ordinal())
                | (1 << WfcModule.CATHEDRAL_WING.ordinal());

        for (int gz = 0; gz < depth; gz++) {
            for (int gx = 0; gx < width; gx++) {
                int idx = gz * width + gx;
                if (pinned[idx] >= 0) {
                    domains[idx] = 1 << pinned[idx];
                } else {
                    int mask = baseMask & ~excludedCore;
                    if (Math.abs(gx - cx) <= 1 && Math.abs(gz - cz) <= 1) {
                        mask = maskWithoutPerimeter(mask);
                    }
                    domains[idx] = mask != 0 ? mask : baseMask;
                }
            }
        }

        if (!propagateAll(domains, width, depth, queue, inQueue)) {
            return null;
        }

        SplittableRandom rng = new SplittableRandom(rngSeed);
        while (true) {
            int nextCell = pickLowestEntropyCell(domains, width, depth, cx, cz, stage, rng);
            if (nextCell < 0) {
                break;
            }
            int gx = nextCell % width;
            int gz = nextCell / width;
            int chosen = pickWeightedModule(domains[nextCell], gx, gz, width, depth, cx, cz, stage, rng);
            domains[nextCell] = 1 << chosen;
            if (!propagateFrom(nextCell, domains, width, depth, queue, inQueue)) {
                return null;
            }
        }

        List<WfcModule> result = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            int mask = domains[i];
            if (Integer.bitCount(mask) != 1) {
                return null;
            }
            result.add(MODULES[Integer.numberOfTrailingZeros(mask)]);
        }
        return new WfcTownGrid(width, depth, stage, gridSeed, result);
    }

    private static int dryStageMask(SettlementStage stage) {
        int mask = 0;
        for (int i = 0; i < MODULES.length; i++) {
            if (MODULES[i].isAllowedIn(stage) && !MODULES[i].isWaterOnly()) {
                mask |= 1 << i;
            }
        }
        return mask;
    }

    private static int maskWithoutPerimeter(int mask) {
        int filtered = mask;
        for (int i = 0; i < MODULES.length; i++) {
            if (MODULES[i].isPerimeter()) {
                filtered &= ~(1 << i);
            }
        }
        return filtered;
    }

    private static boolean propagateAll(int[] domains, int width, int depth, int[] queue, boolean[] inQueue) {
        int tail = 0;
        Arrays.fill(inQueue, true);
        for (int i = 0; i < domains.length; i++) {
            queue[tail++] = i;
        }
        return runPropagation(domains, width, depth, queue, 0, tail, inQueue);
    }

    private static boolean propagateFrom(
            int startCell, int[] domains, int width, int depth, int[] queue, boolean[] inQueue) {
        Arrays.fill(inQueue, false);
        queue[0] = startCell;
        inQueue[startCell] = true;
        return runPropagation(domains, width, depth, queue, 0, 1, inQueue);
    }

    private static boolean runPropagation(
            int[] domains, int width, int depth, int[] queue, int head, int tail, boolean[] inQueue) {
        while (head < tail) {
            int idx = queue[head++];
            inQueue[idx] = false;
            int mask = domains[idx];
            if (mask == 0) {
                return false;
            }
            int allowedNeighbors = unionCompatible(mask);
            int gx = idx % width;
            int gz = idx / width;

            for (int dir = 0; dir < 4; dir++) {
                int nx = gx + DX[dir];
                int nz = gz + DZ[dir];
                if (nx < 0 || nx >= width || nz < 0 || nz >= depth) {
                    continue;
                }
                int nIdx = nz * width + nx;
                int before = domains[nIdx];
                int after = before & allowedNeighbors;
                if (after == 0) {
                    return false;
                }
                if (after != before) {
                    domains[nIdx] = after;
                    if (!inQueue[nIdx]) {
                        queue[tail++] = nIdx;
                        inQueue[nIdx] = true;
                    }
                }
            }
        }
        return true;
    }

    private static int unionCompatible(int mask) {
        int union = 0;
        int m = mask;
        while (m != 0) {
            int bit = Integer.numberOfTrailingZeros(m);
            union |= COMPATIBLE_MASKS[bit];
            m &= m - 1;
        }
        return union;
    }

    private static int pickLowestEntropyCell(
            int[] domains, int width, int depth, int cx, int cz, SettlementStage stage, SplittableRandom rng) {
        int bestCell = -1;
        double bestEntropy = Double.POSITIVE_INFINITY;
        for (int i = 0; i < domains.length; i++) {
            int mask = domains[i];
            int count = Integer.bitCount(mask);
            if (count <= 1) {
                continue;
            }
            int gx = i % width;
            int gz = i / width;
            double entropy = shannonEntropy(mask, gx, gz, width, depth, cx, cz, stage) + rng.nextDouble() * 1.0e-5;
            if (entropy < bestEntropy) {
                bestEntropy = entropy;
                bestCell = i;
            }
        }
        return bestCell;
    }

    private static double shannonEntropy(
            int mask, int gx, int gz, int width, int depth, int cx, int cz, SettlementStage stage) {
        double sumW = 0.0;
        double sumWLogW = 0.0;
        int m = mask;
        while (m != 0) {
            int bit = Integer.numberOfTrailingZeros(m);
            double w = contextualWeight(MODULES[bit], gx, gz, width, depth, cx, cz, stage);
            sumW += w;
            sumWLogW += w * Math.log(w);
            m &= m - 1;
        }
        if (sumW <= 0.0) {
            return 0.0;
        }
        return Math.log(sumW) - sumWLogW / sumW;
    }

    private static int pickWeightedModule(
            int mask, int gx, int gz, int width, int depth, int cx, int cz, SettlementStage stage, SplittableRandom rng) {
        double totalWeight = 0.0;
        int m = mask;
        while (m != 0) {
            int bit = Integer.numberOfTrailingZeros(m);
            totalWeight += contextualWeight(MODULES[bit], gx, gz, width, depth, cx, cz, stage);
            m &= m - 1;
        }
        double roll = rng.nextDouble() * totalWeight;
        double cumulative = 0.0;
        int last = Integer.numberOfTrailingZeros(mask);
        m = mask;
        while (m != 0) {
            int bit = Integer.numberOfTrailingZeros(m);
            last = bit;
            cumulative += contextualWeight(MODULES[bit], gx, gz, width, depth, cx, cz, stage);
            if (cumulative >= roll) {
                return bit;
            }
            m &= m - 1;
        }
        return last;
    }

    private static double contextualWeight(
            WfcModule module, int gx, int gz, int width, int depth, int cx, int cz, SettlementStage stage) {
        double w = module.baseWeight();
        boolean isPerimeterCell = gx == 0 || gx == width - 1 || gz == 0 || gz == depth - 1;
        boolean isInnerRing = Math.abs(gx - cx) <= 1 && Math.abs(gz - cz) <= 1;

        if (isPerimeterCell) {
            if (module.isPerimeter()) {
                w *= 4.0;
            } else if (module.socket() == WfcSocket.BUILDING) {
                w *= stage.ordinal() >= SettlementStage.CITY.ordinal() ? 0.45 : 0.4;
            }
        } else if (isInnerRing && module.socket() == WfcSocket.BUILDING) {
            w *= 3.0;
        }
        return Math.max(1.0e-4, w);
    }

    private static WfcTownGrid deterministicFallback(
            int width, int depth, SettlementStage stage, long seed, int[] pinned) {
        int total = width * depth;
        WfcModule filler = switch (stage) {
            case HAMLET -> WfcModule.WOOL_TENT;
            case VILLAGE -> WfcModule.TIMBER_COTTAGE;
            case TOWN -> WfcModule.TOWNHOUSE_2F;
            case CITY, REGION -> WfcModule.STONE_MANOR;
        };
        List<WfcModule> cells = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            cells.add(pinned[i] >= 0 ? MODULES[pinned[i]] : filler);
        }
        return new WfcTownGrid(width, depth, stage, seed, cells);
    }
}
