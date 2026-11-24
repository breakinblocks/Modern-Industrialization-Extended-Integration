package com.breakinblocks.miei.dimension;

import aztech.modern_industrialization.machines.recipe.MachineRecipe;
import aztech.modern_industrialization.machines.recipe.condition.MachineProcessCondition;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.fml.ModList;

public record AtmosphereCondition(TagKey<LevelStem> tag) implements MachineProcessCondition {
    public static final MapCodec<AtmosphereCondition> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    TagKey.codec(Registries.LEVEL_STEM).fieldOf("tag").forGetter(AtmosphereCondition::tag))
            .apply(instance, AtmosphereCondition::new));

    public static final StreamCodec<ByteBuf, AtmosphereCondition> STREAM_CODEC = ResourceLocation.STREAM_CODEC.map(
            id -> new AtmosphereCondition(TagKey.create(Registries.LEVEL_STEM, id)),
            condition -> condition.tag().location());

    private static final MethodHandle ROCKETRY = rocketry();

    private static MethodHandle rocketry() {
        if (!ModList.get().isLoaded("adv_rocketry")) return null;
        try {
            return MethodHandles.publicLookup()
                    .findStatic(
                            Class.forName("advRocketry.api.AtmosphereApi"),
                            "hasAtmosphere",
                            MethodType.methodType(boolean.class, ServerLevel.class));
        } catch (ReflectiveOperationException exception) {
            return null;
        }
    }

    @Override
    public boolean canProcessRecipe(Context context, MachineRecipe recipe) {
        ServerLevel level = context.getLevel();
        boolean tagged = level.registryAccess()
                .registryOrThrow(Registries.LEVEL_STEM)
                .getHolder(ResourceKey.create(
                        Registries.LEVEL_STEM, level.dimension().location()))
                .map(holder -> holder.is(tag))
                .orElse(false);
        if (tagged || ROCKETRY == null) return tagged;
        try {
            return (boolean) ROCKETRY.invokeExact(level);
        } catch (Throwable throwable) {
            return false;
        }
    }

    @Override
    public void appendDescription(List<Component> list) {
        list.add(Component.translatable("miei.condition.atmosphere"));
    }

    @Override
    public ItemStack icon() {
        return new ItemStack(Items.GLASS_BOTTLE);
    }

    @Override
    public MapCodec<? extends MachineProcessCondition> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<? super RegistryFriendlyByteBuf, ? extends MachineProcessCondition> streamCodec() {
        return STREAM_CODEC;
    }
}
