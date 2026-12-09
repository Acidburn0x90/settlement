package com.settlement.sim.core.agent;

/**
 * Economic actions a settlement villager can choose between each AI shift.
 */
public enum UtilityAction {
    /** Consume carried food to restore hunger. */
    EAT,
    /** Harvest ripe crops in the surrounding plots. */
    TEND_CROP,
    /** Deposit carried harvest into the communal granary. */
    STORE_HARVEST
}
