package cn.aca.ultraman.registry;

import cn.aca.ultraman.world.SolarPlanetChunkGenerator;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModWorldgen {
    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, "aca_ultraman");

    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<SolarPlanetChunkGenerator>> SOLAR_PLANET =
            CHUNK_GENERATORS.register("solar_planet", () -> SolarPlanetChunkGenerator.CODEC);

    private ModWorldgen() {}
}
