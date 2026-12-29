package com.example;

import com.mojang.datafixers.util.Pair;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ExampleMod implements ModInitializer {
    public static final String MOD_ID = "modid";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final int HALF_SIZE = 37;
    private static final int BORDER = 14;
    private static final int VILLAGE_OFFSET_X = 95;

    @Override
    public void onInitialize() {
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            if (world.getRegistryKey() != World.OVERWORLD) return;

            PlatformState state = world.getPersistentStateManager().getOrCreate(
                    PlatformState.TYPE, "village_flat_platform"
            );

            if (!state.generated) {
                state.generated = true;
                state.markDirty();
                generateNearPlainsVillage(world);
            }
        });
    }

    private void generateNearPlainsVillage(ServerWorld world) {
        BlockPos spawnPos = world.getSpawnPos();
package com.example;

import com.mojang.datafixers.util.Pair;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ExampleMod implements ModInitializer {
    public static final String MOD_ID = "modid";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final int HALF_SIZE = 37;
    private static final int BORDER = 14;
    private static final int VILLAGE_OFFSET_X = 95;

    @Override
    public void onInitialize() {
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            if (world.getRegistryKey() != World.OVERWORLD) return;

            PlatformState state = world.getPersistentStateManager().getOrCreate(
                    PlatformState.TYPE, "village_flat_platform"
            );

            if (!state.generated) {
                state.generated = true;
                state.markDirty();
                generateNearPlainsVillage(world);
            }
        });
    }

    private void generateNearPlainsVillage(ServerWorld world) {
        BlockPos spawnPos = world.getSpawnPos();

        Registry<Structure> structureRegistry = world.getRegistryManager().get(RegistryKeys.STRUCTURE);
        RegistryEntry.Reference<Structure> plainsVillage = structureRegistry.entryOf(StructureKeys.VILLAGE_PLAINS);
        RegistryEntryList<Structure> list = RegistryEntryList.of(plainsVillage);

        Pair<BlockPos, RegistryEntry<Structure>> result = world.getChunkManager()
                .getChunkGenerator()
                .locateStructure(world, list, spawnPos, 100, false);

        if (result == null) {
            LOGGER.info("Равнинная деревня поблизости не найдена.");
            return;
        }

        BlockPos villagePos = result.getFirst();
        int centerX = villagePos.getX() + VILLAGE_OFFSET_X;
        int centerZ = villagePos.getZ();

        // Принудительно прогружаем центральный чанк ДО замера высоты
        world.getChunk(centerX >> 4, centerZ >> 4);
        int targetY = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, centerX, centerZ) - 1;
        if (targetY < 63) {
            targetY = 64;
        }

        long seed = world.getSeed();
        int totalRadius = HALF_SIZE + BORDER;
        BlockPos.Mutable pos = new BlockPos.Mutable();

        for (int x = centerX - totalRadius; x <= centerX + totalRadius; x++) {
            for (int z = centerZ - totalRadius; z <= centerZ + totalRadius; z++) {
                int dx = Math.max(0, Math.abs(x - centerX) - HALF_SIZE);
                int dz = Math.max(0, Math.abs(z - centerZ) - HALF_SIZE);
                double dist = Math.sqrt(dx * dx + dz * dz);

                if (dist > BORDER) continue;

                // Прогружаем чанк для каждого столба, чтобы получить реальную высоту рельефа
                world.getChunk(x >> 4, z >> 4);
                int naturalY = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                if (naturalY < 63) {
                    naturalY = targetY;
                }

                int finalY;
                if (dist == 0) {
                    finalY = targetY;
                } else {
                    double t = dist / BORDER;
                    double smooth = t * t * (3.0 - 2.0 * t);
                    double noise = (valueNoise(x * 0.12, z * 0.12, seed) - 0.5) * 5.0;
                    double edgeNoise = noise * Math.sin(t * Math.PI);
                    finalY = (int) Math.round(targetY * (1.0 - smooth) + naturalY * smooth + edgeNoise);
                }

                // 1. Очищаем всё выше finalY (холмы, деревья, траву)
                int clearTop = Math.max(naturalY + 20, finalY + 25);
                for (int y = finalY + 1; y <= clearTop; y++) {
                    pos.set(x, y, z);
                    if (!world.getBlockState(pos).isAir()) {
                        world.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
                    }
                }

                // 2. Ставим дёрн и 3 слоя земли
                pos.set(x, finalY, z);
                world.setBlockState(pos, Blocks.GRASS_BLOCK.getDefaultState(), Block.NOTIFY_LISTENERS);

                for (int y = finalY - 1; y >= finalY - 3; y--) {
                    pos.set(x, y, z);
                    world.setBlockState(pos, Blocks.DIRT.getDefaultState(), Block.NOTIFY_LISTENERS);
                }

                // 3. Заполняем пещеры, воду, лаву и шахты снизу камнем
                int fillBottom = Math.max(world.getBottomY() + 1, finalY - 50);
                for (int y = finalY - 4; y >= fillBottom; y--) {
                    pos.set(x, y, z);
                    BlockState current = world.getBlockState(pos);
                    if (shouldFillWithStone(current)) {
                        world.setBlockState(pos, Blocks.STONE.getDefaultState(), Block.NOTIFY_LISTENERS);
                    }
                }
            }
        }

        // Переносим точку спавна прямо в центр площадки
        BlockPos newSpawn = new BlockPos(centerX, targetY + 1, centerZ);
        world.setSpawnPos(newSpawn, 0.0f);

        // Если игрок уже в мире — сразу телепортируем его на площадку
        for (ServerPlayerEntity player : world.getPlayers()) {
            player.requestTeleport(centerX + 0.5, targetY + 1, centerZ + 0.5);
        }

        LOGGER.info("Ровная площадка 75x75 создана рядом с деревней: X={}, Y={}, Z={}", centerX, targetY, centerZ);
    }

    private boolean shouldFillWithStone(BlockState state) {
        return state.isAir()
                || state.isLiquid()
                || state.isOf(Blocks.OAK_PLANKS)
                || state.isOf(Blocks.OAK_FENCE)
                || state.isOf(Blocks.COBWEB)
                || state.isOf(Blocks.RAIL)
                || state.isOf(Blocks.TORCH)
                || state.isOf(Blocks.WALL_TORCH);
    }

    private double valueNoise(double x, double z, long seed) {
        int x0 = (int) Math.floor(x);
        int z0 = (int) Math.floor(z);
        double fx = x - x0;
        double fz = z - z0;
        double u = fx * fx * (3.0 - 2.0 * fx);
        double v = fz * fz * (3.0 - 2.0 * fz);

        double n00 = hash(x0, z0, seed);
        double n10 = hash(x0 + 1, z0, seed);
        double n01 = hash(x0, z0 + 1, seed);
        double n11 = hash(x0 + 1, z0 + 1, seed);

        double nx0 = n00 * (1.0 - u) + n10 * u;
        double nx1 = n01 * (1.0 - u) + n11 * u;
        return nx0 * (1.0 - v) + nx1 * v;
    }

    private double hash(int x, int z, long seed) {
        long h = seed ^ (x * 374761393L) ^ (z * 668265263L);
        h = (h ^ (h >> 13)) * 1274126177L;
        return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0;
    }

    public static class PlatformState extends PersistentState {
        public boolean generated = false;

        public static final Type<PlatformState> TYPE = new Type<>(
                PlatformState::new,
                PlatformState::fromNbt,
                null
        );

        @Override
        public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            nbt.putBoolean("generated", generated);
            return nbt;
        }

        public static PlatformState fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            PlatformState state = new PlatformState();
            state.generated = nbt.getBoolean("generated");
            return state;
        }
    }
}


        Registry<Structure> structureRegistry = world.getRegistryManager().get(RegistryKeys.STRUCTURE);
        RegistryEntry.Reference<Structure> plainsVillage = structureRegistry.entryOf(StructureKeys.VILLAGE_PLAINS);
        RegistryEntryList<Structure> list = RegistryEntryList.of(plainsVillage);

        Pair<BlockPos, RegistryEntry<Structure>> result = world.getChunkManager()
                .getChunkGenerator()
                .locateStructure(world, list, spawnPos, 100, false);

        if (result == null) {
            LOGGER.info("Равнинная деревня поблизости не найдена.");
            return;
        }

        BlockPos villagePos = result.getFirst();
        int centerX = villagePos.getX() + VILLAGE_OFFSET_X;
        int centerZ = villagePos.getZ();

        int targetY = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, centerX, centerZ) - 1;
        long seed = world.getSeed();

        int totalRadius = HALF_SIZE + BORDER;
        BlockPos.Mutable pos = new BlockPos.Mutable();

        for (int x = centerX - totalRadius; x <= centerX + totalRadius; x++) {
            for (int z = centerZ - totalRadius; z <= centerZ + totalRadius; z++) {
package com.example;

import com.mojang.datafixers.util.Pair;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ExampleMod implements ModInitializer {
    public static final String MOD_ID = "modid";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final int HALF_SIZE = 37;
    private static final int BORDER = 14;
    private static final int VILLAGE_OFFSET_X = 95;

    @Override
    public void onInitialize() {
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            if (world.getRegistryKey() != World.OVERWORLD) return;

            PlatformState state = world.getPersistentStateManager().getOrCreate(
                    PlatformState.TYPE, "village_flat_platform"
            );

            if (!state.generated) {
                state.generated = true;
                state.markDirty();
                generateNearPlainsVillage(world);
            }
        });
    }

    private void generateNearPlainsVillage(ServerWorld world) {
        BlockPos spawnPos = world.getSpawnPos();

        Registry<Structure> structureRegistry = world.getRegistryManager().get(RegistryKeys.STRUCTURE);
        RegistryEntry.Reference<Structure> plainsVillage = structureRegistry.entryOf(StructureKeys.VILLAGE_PLAINS);
        RegistryEntryList<Structure> list = RegistryEntryList.of(plainsVillage);

        Pair<BlockPos, RegistryEntry<Structure>> result = world.getChunkManager()
                .getChunkGenerator()
                .locateStructure(world, list, spawnPos, 100, false);

        if (result == null) {
            LOGGER.info("Равнинная деревня поблизости не найдена.");
            return;
        }

        BlockPos villagePos = result.getFirst();
        int centerX = villagePos.getX() + VILLAGE_OFFSET_X;
        int centerZ = villagePos.getZ();

        // Принудительно прогружаем центральный чанк ДО замера высоты
        world.getChunk(centerX >> 4, centerZ >> 4);
        int targetY = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, centerX, centerZ) - 1;
        if (targetY < 63) {
            targetY = 64;
        }

        long seed = world.getSeed();
        int totalRadius = HALF_SIZE + BORDER;
        BlockPos.Mutable pos = new BlockPos.Mutable();

        for (int x = centerX - totalRadius; x <= centerX + totalRadius; x++) {
            for (int z = centerZ - totalRadius; z <= centerZ + totalRadius; z++) {
                int dx = Math.max(0, Math.abs(x - centerX) - HALF_SIZE);
                int dz = Math.max(0, Math.abs(z - centerZ) - HALF_SIZE);
                double dist = Math.sqrt(dx * dx + dz * dz);

                if (dist > BORDER) continue;

                // Прогружаем чанк для каждого столба, чтобы получить реальную высоту рельефа
                world.getChunk(x >> 4, z >> 4);
                int naturalY = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                if (naturalY < 63) {
                    naturalY = targetY;
                }

                int finalY;
                if (dist == 0) {
                    finalY = targetY;
                } else {
                    double t = dist / BORDER;
     }
    }
}

