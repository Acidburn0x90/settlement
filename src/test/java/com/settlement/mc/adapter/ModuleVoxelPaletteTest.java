package com.settlement.mc.adapter;

import com.settlement.sim.core.IntPos;
import com.settlement.sim.core.town.SettlementSite;
import com.settlement.sim.core.town.SettlementStage;
import com.settlement.sim.core.town.WfcTownGrid;
import com.settlement.sim.core.town.WfcTownSolver;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleVoxelPaletteTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    @DisplayName("projected towns across every stage contain zero BARREL blocks and keep every lantern, bell, and water basin structurally valid")
    void zeroBarrelsAndAllFixturesStructurallySupported() {
        for (SettlementStage stage : SettlementStage.values()) {
            int dim = WfcTownSolver.gridSizeForStage(stage);
            boolean[] waterMask = new boolean[dim * dim];
            if (dim >= 5) {
                for (int gz = 0; gz < dim; gz++) {
                    waterMask[gz * dim + (dim - 1)] = (gz != 0 && gz != dim - 1);
                }
            }
            WfcTownGrid grid = WfcTownSolver.solve(dim, dim, stage, 4242L, waterMask);
            List<Integer> heights = new ArrayList<>(dim * dim);
            List<Boolean> waterList = new ArrayList<>(dim * dim);
            for (int i = 0; i < dim * dim; i++) {
                heights.add(64 + ((i % dim == 0) ? 1 : 0));
                waterList.add(waterMask[i]);
            }
            SettlementSite site = new SettlementSite(UUID.randomUUID(), 0, 64, 0, grid, heights, waterList);
            Map<IntPos, BlockState> blocks = ModuleVoxelPalette.projectSite(site);

            assertFalse(blocks.isEmpty());
            for (Map.Entry<IntPos, BlockState> entry : blocks.entrySet()) {
                IntPos pos = entry.getKey();
                BlockState state = entry.getValue();

                assertFalse(state.is(Blocks.BARREL),
                        "Stage " + stage + " must never place BARREL blocks (Fisherman POI conflict)");

                if (state.getBlock() instanceof LanternBlock) {
                    boolean hanging = state.getValue(LanternBlock.HANGING);
                    IntPos supportPos = hanging
                            ? new IntPos(pos.x(), pos.y() + 1, pos.z())
                            : new IntPos(pos.x(), pos.y() - 1, pos.z());
                    BlockState support = blocks.get(supportPos);
                    assertNotNull(support,
                            "Lantern at " + pos + " (hanging=" + hanging + ") in " + stage + " has no support block");
                    assertFalse(support.isAir(),
                            "Lantern at " + pos + " (hanging=" + hanging + ") in " + stage + " rests on AIR");
                }

                if (state.getBlock() instanceof BellBlock) {
                    BellAttachType attach = state.getValue(BellBlock.ATTACHMENT);
                    IntPos supportPos = (attach == BellAttachType.CEILING)
                            ? new IntPos(pos.x(), pos.y() + 1, pos.z())
                            : new IntPos(pos.x(), pos.y() - 1, pos.z());
                    BlockState support = blocks.get(supportPos);
                    assertNotNull(support, "Bell at " + pos + " in " + stage + " has no support block");
                    assertFalse(support.isAir(), "Bell at " + pos + " in " + stage + " rests on AIR");
                }

                if (state.is(Blocks.WATER)) {
                    // Every water block inside a blueprint (wells, fountains) must be surrounded on all 4 horizontal sides
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        BlockState neighbor = blocks.get(new IntPos(pos.x() + d[0], pos.y(), pos.z() + d[1]));
                        assertNotNull(neighbor, "Water at " + pos + " in " + stage + " lacks enclosing wall!");
                        assertFalse(neighbor.isAir(), "Water at " + pos + " in " + stage + " leaks into AIR!");
                    }
                }
            }

            if (stage.ordinal() >= SettlementStage.VILLAGE.ordinal()) {
                assertTrue(blocks.values().stream().anyMatch(s -> s.is(Blocks.CHEST)),
                        "Stage " + stage + " should include granary chests");
            }
        }
    }
}
