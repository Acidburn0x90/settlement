package com.settlement.sim.core.town;

/**
 * Symbolic {@code 5x5} architectural modules used by {@link WfcTownSolver} across
 * all {@link SettlementStage} tiers, from a 4-villager wool-tent outpost up to a
 * fortified stone-brick city with a 3x3-module gothic cathedral, bridges, and river docks.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public enum WfcModule {
    // Tier 0: HAMLET (4-villager wool-tent outpost)
    CAMPFIRE_PLAZA(WfcSocket.PLAZA, SettlementStage.HAMLET, SettlementStage.HAMLET, 1.0, false, false, false),
    WOOL_TENT(WfcSocket.BUILDING, SettlementStage.HAMLET, SettlementStage.HAMLET, 4.5, false, false, false),
    SUPPLY_CACHE(WfcSocket.BUILDING, SettlementStage.HAMLET, SettlementStage.HAMLET, 1.8, false, false, false),
    OUTPOST_PATH(WfcSocket.PATH, SettlementStage.HAMLET, SettlementStage.HAMLET, 2.4, true, false, false),
    PALISADE_WATCH(WfcSocket.PERIMETER, SettlementStage.HAMLET, SettlementStage.HAMLET, 2.0, false, true, false),
    OPEN_CLEAR(WfcSocket.OPEN, SettlementStage.HAMLET, SettlementStage.VILLAGE, 1.4, false, false, false),

    // Tier 1: VILLAGE (timber cottages, farms, granary)
    WELL_PLAZA(WfcSocket.PLAZA, SettlementStage.VILLAGE, SettlementStage.VILLAGE, 1.0, false, false, false),
    TIMBER_COTTAGE(WfcSocket.BUILDING, SettlementStage.VILLAGE, SettlementStage.VILLAGE, 4.5, false, false, false),
    GRANARY_BARN(WfcSocket.BUILDING, SettlementStage.VILLAGE, SettlementStage.VILLAGE, 1.8, false, false, false),
    FARM_PLOT(WfcSocket.OPEN, SettlementStage.VILLAGE, SettlementStage.TOWN, 2.6, false, true, false),
    VILLAGE_ROAD(WfcSocket.PATH, SettlementStage.VILLAGE, SettlementStage.VILLAGE, 2.4, true, false, false),

    // Tier 2: TOWN (2-story timber-stone halls, smithy, tavern/bakery, guildhall, market)
    MARKET_SQUARE(WfcSocket.PLAZA, SettlementStage.TOWN, SettlementStage.TOWN, 1.0, false, false, false),
    TOWNHOUSE_2F(WfcSocket.BUILDING, SettlementStage.TOWN, SettlementStage.TOWN, 4.2, false, false, false),
    SMITHY_WORKSHOP(WfcSocket.BUILDING, SettlementStage.TOWN, SettlementStage.REGION, 1.8, false, false, false),
    BAKERY_TAVERN(WfcSocket.BUILDING, SettlementStage.TOWN, SettlementStage.REGION, 1.9, false, false, false),
    GUILDHALL(WfcSocket.BUILDING, SettlementStage.TOWN, SettlementStage.REGION, 1.6, false, false, false),
    TOWN_ROAD(WfcSocket.PATH, SettlementStage.TOWN, SettlementStage.TOWN, 2.5, true, false, false),

    // Tier 3-4: CITY / REGION (3x3 stone-brick cathedral, stone manors, fountains, citadel walls)
    CATHEDRAL_NAVE(WfcSocket.PLAZA, SettlementStage.CITY, SettlementStage.REGION, 1.0, false, false, false),
    CATHEDRAL_WING(WfcSocket.PLAZA, SettlementStage.CITY, SettlementStage.REGION, 0.2, false, false, false),
    STONE_MANOR(WfcSocket.BUILDING, SettlementStage.CITY, SettlementStage.REGION, 4.4, false, false, false),
    CIVIC_FOUNTAIN(WfcSocket.PLAZA, SettlementStage.CITY, SettlementStage.REGION, 1.4, false, false, false),
    CITADEL_WALL(WfcSocket.PERIMETER, SettlementStage.CITY, SettlementStage.REGION, 3.5, false, true, false),
    GRAND_AVENUE(WfcSocket.PATH, SettlementStage.CITY, SettlementStage.REGION, 2.5, true, false, false),

    // Terrain water-crossing modules (pinned automatically over rivers/lakes)
    BRIDGE_TIMBER(WfcSocket.PATH, SettlementStage.HAMLET, SettlementStage.VILLAGE, 0.5, true, false, true),
    BRIDGE_STONE(WfcSocket.PATH, SettlementStage.TOWN, SettlementStage.REGION, 0.5, true, false, true),
    RIVERSIDE_DOCK(WfcSocket.WATER, SettlementStage.HAMLET, SettlementStage.REGION, 0.5, false, false, true);

    private final WfcSocket socket;
    private final SettlementStage minStage;
    private final SettlementStage maxStage;
    private final double baseWeight;
    private final boolean road;
    private final boolean perimeter;
    private final boolean waterOnly;

    WfcModule(
            WfcSocket socket,
            SettlementStage minStage,
            SettlementStage maxStage,
            double baseWeight,
            boolean road,
            boolean perimeter,
            boolean waterOnly
    ) {
        this.socket = socket;
        this.minStage = minStage;
        this.maxStage = maxStage;
        this.baseWeight = baseWeight;
        this.road = road;
        this.perimeter = perimeter;
        this.waterOnly = waterOnly;
    }

    /** @return edge compatibility socket */
    public WfcSocket socket() {
        return this.socket;
    }

    /** @return minimum settlement stage that can emit this module */
    public SettlementStage minStage() {
        return this.minStage;
    }

    /** @return maximum settlement stage that naturally retains this module */
    public SettlementStage maxStage() {
        return this.maxStage;
    }

    /** @return base selection weight for entropy collapse */
    public double baseWeight() {
        return this.baseWeight;
    }

    /** @return {@code true} when this module forms a road, avenue, or bridge */
    public boolean isRoad() {
        return this.road;
    }

    /** @return {@code true} when this module is preferred on outer fringe cells */
    public boolean isPerimeter() {
        return this.perimeter;
    }

    /** @return {@code true} when this module is reserved for water-crossing parcels */
    public boolean isWaterOnly() {
        return this.waterOnly;
    }

    /** @return {@code true} when this module is a timber or stone river bridge */
    public boolean isBridge() {
        return this == BRIDGE_TIMBER || this == BRIDGE_STONE;
    }

    /**
     * Returns whether this module is permitted in {@code stage}.
     *
     * @param stage target hierarchy stage
     * @return {@code true} if {@code stage} lies within {@code [minStage, maxStage]}
     */
    public boolean isAllowedIn(SettlementStage stage) {
        if (stage == null) {
            throw new IllegalArgumentException("stage must not be null");
        }
        return stage.ordinal() >= this.minStage.ordinal()
                && stage.ordinal() <= this.maxStage.ordinal();
    }

    /**
     * Resolves the in-place upgrade target for this module when advancing to {@code targetStage}.
     *
     * @param targetStage next hierarchy stage
     * @return upgraded module permitted in {@code targetStage}
     */
    public WfcModule upgradeTarget(SettlementStage targetStage) {
        if (targetStage == null) {
            throw new IllegalArgumentException("targetStage must not be null");
        }
        WfcModule cursor = this;
        while (!cursor.isAllowedIn(targetStage)) {
            WfcModule next = cursor.nextStep();
            if (next == cursor) {
                break;
            }
            cursor = next;
        }
        return cursor;
    }

    private WfcModule nextStep() {
        return switch (this) {
            case CAMPFIRE_PLAZA -> WELL_PLAZA;
            case WOOL_TENT -> TIMBER_COTTAGE;
            case SUPPLY_CACHE -> GRANARY_BARN;
            case OUTPOST_PATH -> VILLAGE_ROAD;
            case PALISADE_WATCH, OPEN_CLEAR -> FARM_PLOT;
            case WELL_PLAZA -> MARKET_SQUARE;
            case TIMBER_COTTAGE -> TOWNHOUSE_2F;
            case GRANARY_BARN -> SMITHY_WORKSHOP;
            case FARM_PLOT -> TOWNHOUSE_2F;
            case VILLAGE_ROAD -> TOWN_ROAD;
            case MARKET_SQUARE -> CATHEDRAL_NAVE;
            case TOWNHOUSE_2F -> STONE_MANOR;
            case TOWN_ROAD -> GRAND_AVENUE;
            case BRIDGE_TIMBER -> BRIDGE_STONE;
            case SMITHY_WORKSHOP, BAKERY_TAVERN, GUILDHALL,
                    CATHEDRAL_NAVE, CATHEDRAL_WING, STONE_MANOR,
                    CIVIC_FOUNTAIN, CITADEL_WALL, GRAND_AVENUE,
                    BRIDGE_STONE, RIVERSIDE_DOCK -> this;
        };
    }

    /**
     * Returns the central landmark module for {@code stage}.
     *
     * @param stage settlement hierarchy stage
     * @return center module
     */
    public static WfcModule centerpieceFor(SettlementStage stage) {
        if (stage == null) {
            throw new IllegalArgumentException("stage must not be null");
        }
        return switch (stage) {
            case HAMLET -> CAMPFIRE_PLAZA;
            case VILLAGE -> WELL_PLAZA;
            case TOWN -> MARKET_SQUARE;
            case CITY, REGION -> CATHEDRAL_NAVE;
        };
    }

    /**
     * Returns the primary dry-land road module for {@code stage}.
     *
     * @param stage settlement hierarchy stage
     * @return road module
     */
    public static WfcModule roadFor(SettlementStage stage) {
        if (stage == null) {
            throw new IllegalArgumentException("stage must not be null");
        }
        return switch (stage) {
            case HAMLET -> OUTPOST_PATH;
            case VILLAGE -> VILLAGE_ROAD;
            case TOWN -> TOWN_ROAD;
            case CITY, REGION -> GRAND_AVENUE;
        };
    }

    /**
     * Returns the water-crossing bridge module for {@code stage}.
     *
     * @param stage settlement hierarchy stage
     * @return timber or arched stone bridge module
     */
    public static WfcModule bridgeFor(SettlementStage stage) {
        if (stage == null) {
            throw new IllegalArgumentException("stage must not be null");
        }
        return switch (stage) {
            case HAMLET, VILLAGE -> BRIDGE_TIMBER;
            case TOWN, CITY, REGION -> BRIDGE_STONE;
        };
    }
}
