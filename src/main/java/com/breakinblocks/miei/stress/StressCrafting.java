package com.breakinblocks.miei.stress;

import aztech.modern_industrialization.machines.MachineBlockEntity;
import aztech.modern_industrialization.machines.multiblocks.HatchBlockEntity;
import aztech.modern_industrialization.machines.multiblocks.MultiblockMachineBlockEntity;
import aztech.modern_industrialization.machines.multiblocks.ShapeMatcher;
import aztech.modern_industrialization.machines.recipe.MachineRecipe;
import aztech.modern_industrialization.machines.recipe.condition.MachineProcessCondition;
import com.breakinblocks.miei.MIEI;
import com.breakinblocks.miei.MIEIConfig;
import com.breakinblocks.miei.mixin.MultiblockMachineBlockEntityAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class StressCrafting {
    private StressCrafting() {}

    public static List<StressHatchBlockEntity> hatches(MachineBlockEntity machine) {
        if (!(machine instanceof MultiblockMachineBlockEntity multiblock)) {
            return List.of();
        }
        ShapeMatcher matcher = ((MultiblockMachineBlockEntityAccessor) multiblock).miei$getShapeMatcher();
        if (matcher == null) {
            return List.of();
        }
        List<StressHatchBlockEntity> out = new ArrayList<>();
        for (HatchBlockEntity hatch : matcher.getMatchedHatches()) {
            if (hatch instanceof StressHatchBlockEntity stressHatch) {
                out.add(stressHatch);
            }
        }
        return out;
    }

    public static boolean canRun(MachineBlockEntity machine, StressCondition condition) {
        List<StressHatchBlockEntity> hatches = hatches(machine);
        if (hatches.isEmpty()) {
            return false;
        }
        if (spare(hatches, condition) >= condition.su()) {
            return true;
        }
        for (StressHatchBlockEntity hatch : hatches) {
            hatch.noteUnmet(condition.su(), condition.rpm());
        }
        return false;
    }

    public static int maxCrafts(MachineBlockEntity machine, MachineRecipe recipe) {
        double max = Integer.MAX_VALUE;
        List<StressHatchBlockEntity> hatches = null;
        for (MachineProcessCondition condition : recipe.conditions) {
            if (condition instanceof StressCondition stress && stress.su() > 0) {
                if (hatches == null) {
                    hatches = hatches(machine);
                }
                max = Math.min(max, Math.floor(spare(hatches, stress) / stress.su()));
            }
        }
        return (int) max;
    }

    private static double spare(List<StressHatchBlockEntity> hatches, StressCondition condition) {
        if (!MIEIConfig.stackStressHatches()) {
            StressHatchBlockEntity primary = primary(hatches, condition.rpm());
            return primary == null ? 0 : primary.spare();
        }
        Map<Long, double[]> networks = new HashMap<>();
        for (StressHatchBlockEntity hatch : hatches) {
            if (!hatch.isLinked() || Math.abs(hatch.speed()) < Math.max(1, condition.rpm())) {
                continue;
            }
            double[] network = networks.computeIfAbsent(hatch.networkId(), k -> new double[] {hatch.networkSpare(), 0});
            network[1] += hatch.cap();
        }
        double spare = 0;
        for (double[] network : networks.values()) {
            spare += Math.min(network[0], network[1]);
        }
        return spare;
    }

    private static StressHatchBlockEntity primary(List<StressHatchBlockEntity> hatches, int rpm) {
        StressHatchBlockEntity best = null;
        for (StressHatchBlockEntity hatch : hatches) {
            if (!hatch.isLinked() || Math.abs(hatch.speed()) < Math.max(1, rpm)) {
                continue;
            }
            if (best == null || hatch.spare() > best.spare()) {
                best = hatch;
            }
        }
        return best;
    }

    public static void updateDemand(MachineBlockEntity machine, MachineRecipe recipe, int multiplier) {
        if (!MIEI.CREATE) {
            return;
        }
        List<StressHatchBlockEntity> hatches = hatches(machine);
        if (hatches.isEmpty()) {
            return;
        }
        double total = 0;
        int rpm = 0;
        if (recipe != null) {
            for (MachineProcessCondition condition : recipe.conditions) {
                if (condition instanceof StressCondition stress) {
                    total += stress.su();
                    rpm = Math.max(rpm, stress.rpm());
                }
            }
        }
        if (MIEIConfig.stackStressHatches()) {
            double[] weights = new double[hatches.size()];
            double sum = 0;
            for (int i = 0; i < weights.length; i++) {
                StressHatchBlockEntity hatch = hatches.get(i);
                if (hatch.isLinked() && Math.abs(hatch.speed()) >= Math.max(1, rpm)) {
                    weights[i] = hatch.spare();
                    sum += weights[i];
                }
            }
            for (int i = 0; i < weights.length; i++) {
                double share = sum > 0 ? weights[i] / sum : 1.0 / weights.length;
                hatches.get(i).setDemand(total * multiplier * share);
            }
            return;
        }
        StressHatchBlockEntity primary = primary(hatches, rpm);
        for (StressHatchBlockEntity hatch : hatches) {
            hatch.setDemand(hatch == primary ? total * multiplier : 0);
        }
    }
}
