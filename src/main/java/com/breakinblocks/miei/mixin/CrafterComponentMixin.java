package com.breakinblocks.miei.mixin;

import aztech.modern_industrialization.inventory.ConfigurableItemStack;
import aztech.modern_industrialization.machines.components.CrafterComponent;
import aztech.modern_industrialization.machines.components.CrafterComponent.Behavior;
import aztech.modern_industrialization.machines.recipe.MachineRecipe;
import aztech.modern_industrialization.machines.recipe.MachineRecipeType;
import aztech.modern_industrialization.machines.recipe.condition.MachineProcessCondition;
import aztech.modern_industrialization.util.Simulation;
import com.breakinblocks.miei.RecipeResources;
import com.breakinblocks.miei.RunningCheck;
import com.breakinblocks.miei.energy.NoEnergyCrafting;
import com.breakinblocks.miei.stress.StressCrafting;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CrafterComponent.class, remap = false)
public abstract class CrafterComponentMixin {
    @Shadow
    @Final
    private MachineProcessCondition.Context conditionContext;

    @Shadow
    @Final
    private Behavior behavior;

    @Shadow
    private RecipeHolder<MachineRecipe> activeRecipe;

    @Inject(
            method =
                    "getRecipes(Lnet/minecraft/server/level/ServerLevel;Laztech/modern_industrialization/machines/recipe/MachineRecipeType;Ljava/util/List;)Ljava/util/Collection;",
            at = @At("RETURN"),
            cancellable = true)
    private static void miei$preferConditionedRecipes(
            ServerLevel level,
            MachineRecipeType type,
            List<ConfigurableItemStack> inputs,
            CallbackInfoReturnable<Collection<RecipeHolder<MachineRecipe>>> cir) {
        Collection<RecipeHolder<MachineRecipe>> recipes = cir.getReturnValue();
        if (recipes.size() < 2) {
            return;
        }
        List<RecipeHolder<MachineRecipe>> sorted = new ArrayList<>(recipes);
        sorted.sort(Comparator.comparingInt((RecipeHolder<MachineRecipe> holder) ->
                        holder.value().conditions.size())
                .thenComparingInt(holder -> miei$inputCount(holder.value()))
                .reversed());
        cir.setReturnValue(sorted);
    }

    @WrapOperation(
            method = "updateActiveRecipe()Z",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Laztech/modern_industrialization/machines/components/CrafterComponent;overlaps(Laztech/modern_industrialization/machines/recipe/MachineRecipe;Laztech/modern_industrialization/machines/recipe/MachineRecipe;)Z"))
    private boolean miei$conditionedRecipeWins(
            CrafterComponent self, MachineRecipe first, MachineRecipe second, Operation<Boolean> original) {
        if (first.conditions.size() != second.conditions.size() || miei$inputCount(first) != miei$inputCount(second)) {
            return false;
        }
        return original.call(self, first, second);
    }

    @Unique
    private static int miei$inputCount(MachineRecipe recipe) {
        return recipe.itemInputs.size() + recipe.fluidInputs.size();
    }

    @Inject(
            method = "takeItemInputs(Laztech/modern_industrialization/machines/recipe/MachineRecipe;Z)Z",
            at = @At("RETURN"),
            cancellable = true)
    private void miei$takeResources(MachineRecipe recipe, boolean simulate, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !RecipeResources.take(conditionContext.getBlockEntity(), recipe, simulate, 1)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(
            method = "putItemOutputs(Laztech/modern_industrialization/machines/recipe/MachineRecipe;ZZ)Z",
            at = @At("RETURN"),
            cancellable = true)
    private void miei$putResources(
            MachineRecipe recipe, boolean simulate, boolean toRegister, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !RecipeResources.put(conditionContext.getBlockEntity(), recipe, simulate, 1)) {
            cir.setReturnValue(false);
        }
    }

    @ModifyExpressionValue(
            method = "tickRecipe()Z",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Laztech/modern_industrialization/machines/components/CrafterComponent;getRecipeMaxEu(JJI)J"))
    private long miei$freeRecipeRate(long rate) {
        if (activeRecipe == null || !NoEnergyCrafting.isFree(activeRecipe.value())) {
            return rate;
        }
        MachineRecipe recipe = activeRecipe.value();
        return Math.min(recipe.getTotalEu(), Math.max(rate, Math.max(behavior.getBaseRecipeEu(), recipe.eu)));
    }

    @Inject(method = "tickRecipe()Z", at = @At("RETURN"))
    private void miei$tickStress(CallbackInfoReturnable<Boolean> cir) {
        MachineRecipe running = cir.getReturnValueZ() && activeRecipe != null ? activeRecipe.value() : null;
        StressCrafting.updateDemand(conditionContext.getBlockEntity(), running, 1);
    }

    @WrapOperation(
            method = "tickRecipe()Z",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Laztech/modern_industrialization/machines/recipe/MachineRecipe;conditionsMatch(Laztech/modern_industrialization/machines/recipe/condition/MachineProcessCondition$Context;)Z"))
    private boolean miei$conditionsWhileRunning(
            MachineRecipe recipe, MachineProcessCondition.Context context, Operation<Boolean> original) {
        return RunningCheck.run(() -> original.call(recipe, context));
    }

    @Redirect(
            method = "tickRecipe()Z",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Laztech/modern_industrialization/machines/components/CrafterComponent$Behavior;consumeEu(JLaztech/modern_industrialization/util/Simulation;)J"))
    private long miei$consumeEu(Behavior target, long amount, Simulation simulation) {
        if (simulation == Simulation.SIMULATE) {
            long available = target.consumeEu(amount, simulation);
            if (available >= amount) {
                return available;
            }
            return NoEnergyCrafting.hasFreeRecipe(target.getCrafterWorld(), target.recipeType()) ? amount : available;
        }
        if (activeRecipe != null && NoEnergyCrafting.isFree(activeRecipe.value())) {
            return amount;
        }
        return target.consumeEu(amount, simulation);
    }

    @Inject(
            method = "canStartRecipe(Laztech/modern_industrialization/machines/recipe/MachineRecipe;)Z",
            at = @At("RETURN"),
            cancellable = true)
    private void miei$requireEnergy(MachineRecipe recipe, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()
                && !NoEnergyCrafting.isFree(recipe)
                && behavior.consumeEu(1, Simulation.SIMULATE) < 1) {
            cir.setReturnValue(false);
        }
    }
}
