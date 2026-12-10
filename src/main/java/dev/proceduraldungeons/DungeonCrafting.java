package dev.proceduraldungeons;

import com.mojang.serialization.MapCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

enum DungeonCrafting implements ICondition {
    KEY, RESET;

    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue ALLOW_KEY;
    private static final ModConfigSpec.BooleanValue ALLOW_RESET;
    private final MapCodec<DungeonCrafting> codec = MapCodec.unit(this);

    static {
        var builder = new ModConfigSpec.Builder();
        ALLOW_KEY = builder.comment("Allow crafting the dungeon key.").define("allowKeyCrafting", true);
        ALLOW_RESET = builder.comment("Allow crafting the dungeon progress reset item.").define("allowResetCrafting", true);
        SPEC = builder.build();
    }

    static void register(IEventBus bus) {
        var codecs = DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, ProceduralDungeons.ID);
        codecs.register("crafting_key_enabled", KEY::codec);
        codecs.register("crafting_reset_enabled", RESET::codec);
        codecs.register(bus);
    }

    @Override
    public boolean test(IContext context) {
        return switch (this) {
            case KEY -> ALLOW_KEY.get();
            case RESET -> ALLOW_RESET.get();
        };
    }

    @Override
    public MapCodec<DungeonCrafting> codec() {
        return codec;
    }
}
