package com.breakinblocks.miei.stress;

import aztech.modern_industrialization.MI;
import aztech.modern_industrialization.datagen.model.MachineModelProperties;
import aztech.modern_industrialization.datagen.model.MachineModelsToGenerate;
import aztech.modern_industrialization.machines.init.MachineDefinition;
import aztech.modern_industrialization.machines.init.MachineRegistrationHelper;
import aztech.modern_industrialization.machines.models.MachineCasings;
import aztech.modern_industrialization.machines.multiblocks.HatchType;
import aztech.modern_industrialization.machines.multiblocks.HatchTypes;
import com.breakinblocks.miei.MIEI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class StressHatches {
    public static final String[] TIERS = {"bronze", "steel", "lv", "mv", "hv", "ev", "iv", "superconductor"};
    public static final String[] TIER_NAMES = {"Bronze", "Steel", "LV", "MV", "HV", "EV", "IV", "SV"};
    public static final double[] CAPS = {128, 256, 512, 1024, 2048, 4096, 8192, Double.POSITIVE_INFINITY};

    public static final HatchType TYPE =
            HatchTypes.register(MIEI.id("stress_input"), Component.translatable("miei.hatch_type.stress_input"));

    private static final List<MachineDefinition<StressHatchBlockEntity>> DEFINITIONS = new ArrayList<>();
    private static final Map<Item, Double> ITEM_CAPS = new HashMap<>();

    private StressHatches() {}

    public static void register() {
        for (int i = 0; i < TIERS.length; i++) {
            String tier = TIERS[i];
            if (!MIEI.hasCasing(tier)) {
                continue;
            }
            String id = tier + "_stress_input_hatch";
            double cap = CAPS[i];
            DEFINITIONS.add(MachineRegistrationHelper.registerMachine(
                    TIER_NAMES[i] + " Stress Input Hatch", id, bep -> new StressHatchBlockEntity(bep, id, cap)));
            MachineModelsToGenerate.register(
                    id,
                    new MachineModelProperties.Builder(MachineCasings.get(tier))
                            .addOverlay("side", MI.id("block/machines/hatch_stress/overlay_side"))
                            .build());
        }
    }

    public static Double capOf(Item item) {
        if (ITEM_CAPS.isEmpty() && !DEFINITIONS.isEmpty()) {
            for (int i = 0, d = 0; i < TIERS.length; i++) {
                if (!MIEI.hasCasing(TIERS[i])) {
                    continue;
                }
                ITEM_CAPS.put(DEFINITIONS.get(d++).asBlock().asItem(), CAPS[i]);
            }
        }
        return ITEM_CAPS.get(item);
    }

    public static Component capText(double cap) {
        return Double.isInfinite(cap)
                ? Component.translatable("miei.stress.cap_unlimited")
                : Component.translatable("miei.stress.cap", String.format(Locale.ROOT, "%,d", (long) cap));
    }

    public static List<ItemStack> stacks() {
        List<ItemStack> out = new ArrayList<>();
        for (MachineDefinition<StressHatchBlockEntity> definition : DEFINITIONS) {
            out.add(new ItemStack(definition.asBlock()));
        }
        return out;
    }
}
