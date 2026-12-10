package dev.proceduraldungeons;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(ProceduralDungeons.ID)
public final class ProceduralDungeons {
    public static final String ID = "procedural_dungeons";
    static final Logger LOGGER = LogUtils.getLogger();
    static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION,
        ResourceLocation.fromNamespaceAndPath(ID, "dungeon"));
    private static final ResourceKey<CreativeModeTab> TOOLS_TAB = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
        ResourceLocation.withDefaultNamespace("tools_and_utilities"));

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final String RETURN_KEY = "procedural_dungeons_return";
    static final DeferredItem<Item> KEY = ITEMS.registerItem("dungeon_key", DungeonKey::new, new Item.Properties());
    static final DeferredItem<Item> RESET = ITEMS.registerItem("dungeon_reset", DungeonReset::new, new Item.Properties().stacksTo(1));
    private static final Map<MinecraftServer, DungeonRuns> SERVERS = new HashMap<>();

    public ProceduralDungeons(IEventBus modBus, ModContainer container) {
        ITEMS.register(modBus);
        DungeonCrafting.register(modBus);
        modBus.addListener(ProceduralDungeons::addCreativeItem);
        modBus.addListener(DungeonMovePayloads::register);
        modBus.addListener(DungeonExitPayloads::register);
        modBus.addListener(DungeonSmartphone::register);
        container.registerConfig(ModConfig.Type.SERVER, DungeonConfig.SPEC);
        container.registerConfig(ModConfig.Type.STARTUP, DungeonCrafting.SPEC, ID + "-crafting.toml");
        NeoForge.EVENT_BUS.addListener(ProceduralDungeons::registerCommands);
        NeoForge.EVENT_BUS.addListener(ProceduralDungeons::tick);
        NeoForge.EVENT_BUS.addListener(ProceduralDungeons::clonePlayer);
        NeoForge.EVENT_BUS.addListener(ProceduralDungeons::interactTrainer);
        NeoForge.EVENT_BUS.addListener(ProceduralDungeons::interactStation);
        NeoForge.EVENT_BUS.addListener(ProceduralDungeons::protectArena);
        NeoForge.EVENT_BUS.addListener(ProceduralDungeons::serverStopped);
        NeoForge.EVENT_BUS.addListener(DungeonSmartphone::tick);
    }

    static DungeonRuns runs(MinecraftServer server) {
        return SERVERS.computeIfAbsent(server, DungeonRuns::new);
    }

    static boolean inDungeonTrainerArena(ServerPlayer player) {
        DungeonRuns runs = existingRuns(player);
        return runs != null && (runs.inTrainerArena(player) || runs.inGym(player));
    }

    static DungeonRuns existingRuns(ServerPlayer player) {
        return SERVERS.get(player.getServer());
    }

    public static void writeTrainerPp(ServerPlayer player, Map<UUID, ?> copies) {
        DungeonRuns runs = existingRuns(player);
        if (runs == null) {
            return;
        }
        if (runs.inTrainerArena(player)) {
            CobblemonEncounters.writeTrainerPp(player, copies);
        } else if (DungeonGym.preservesPp(player)) {
            CobblemonEncounters.saveGymRealtimePp(player, copies);
        }
    }

    public static void loadGymRealtimePp(ServerPlayer player, Map<UUID, ?> copies) {
        if (DungeonGym.preservesPp(player)) {
            existingRuns(player).flushGymPp(player);
            CobblemonEncounters.loadGymRealtimePp(player, copies);
        }
    }

    static ItemStack returnKey(UUID runId) {
        ItemStack key = new ItemStack(KEY.get());
        CustomData.update(DataComponents.CUSTOM_DATA, key, data -> data.putUUID(RETURN_KEY, runId));
        return key;
    }

    static UUID returnKeyRun(ItemStack stack) {
        if (!stack.is(KEY.get())) {
            return null;
        }
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return data.hasUUID(RETURN_KEY) ? data.getUUID(RETURN_KEY) : null;
    }

    private static void addCreativeItem(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(TOOLS_TAB)) {
            event.accept(KEY.get());
            event.accept(RESET.get());
        }
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("dungeon")
            .then(Commands.literal("leave").executes(context -> {
                ServerPlayer player = context.getSource().getPlayerOrException();
                return runs(context.getSource().getServer()).leave(player) ? 1 : 0;
            }))
            .then(Commands.literal("next").executes(context -> {
                ServerPlayer player = context.getSource().getPlayerOrException();
                return runs(context.getSource().getServer()).next(player) ? 1 : 0;
            }))
            .then(Commands.literal("moves").executes(context -> {
                ServerPlayer player = context.getSource().getPlayerOrException();
                return runs(context.getSource().getServer()).openMoves(player) ? 1 : 0;
            })));
    }

    private static void tick(ServerTickEvent.Post event) {
        runs(event.getServer()).tick();
    }

    private static void clonePlayer(PlayerEvent.Clone event) {
        DungeonRuns.copyReturnPosition(event.getOriginal(), event.getEntity());
    }

    private static void interactTrainer(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player
            && event.getLevel() instanceof ServerLevel level && level.dimension().equals(DIMENSION)
            && runs(level.getServer()).challengeTrainer(player, event.getTarget())) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    private static void interactStation(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player
            && event.getLevel() instanceof ServerLevel level && level.dimension().equals(DIMENSION)
            && runs(level.getServer()).useStation(player, event.getPos())) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    private static void protectArena(ExplosionEvent.Detonate event) {
        if (event.getLevel().dimension().equals(DIMENSION)) {
            event.getAffectedBlocks().clear();
        }
    }

    private static void serverStopped(ServerStoppedEvent event) {
        DungeonRuns closed = SERVERS.remove(event.getServer());
        if (closed != null) {
            closed.close();
        }
    }

    private static final class DungeonReset extends Item {
        DungeonReset(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer serverPlayer) {
                if (!player.isShiftKeyDown()) {
                    serverPlayer.displayClientMessage(Component.translatable("procedural_dungeons.reset_hint"), true);
                } else if (!runs(serverPlayer.serverLevel().getServer()).resetProgress(serverPlayer)) {
                    return InteractionResultHolder.fail(stack);
                }
            }
            return InteractionResultHolder.sidedSuccess(stack, world.isClientSide());
        }
    }

    private static final class DungeonKey extends Item {
        DungeonKey(Properties properties) {
            super(properties);
        }

        @Override
        public Component getName(ItemStack stack) {
            return returnKeyRun(stack) == null ? super.getName(stack) : Component.translatable("item.procedural_dungeons.return_key");
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer serverPlayer && world instanceof ServerLevel level) {
                DungeonRuns runs = runs(level.getServer());
                UUID bound = returnKeyRun(stack);
                if (level.dimension().equals(DIMENSION) || runs.inTrainerArena(serverPlayer) || runs.inGym(serverPlayer)) {
                    if (!runs.requestKeyExit(serverPlayer, bound)) {
                        return InteractionResultHolder.fail(stack);
                    }
                } else if (bound != null) {
                    stack.shrink(1);
                    serverPlayer.displayClientMessage(Component.translatable("procedural_dungeons.return_key_expired"), false);
                } else if (!runs.start(serverPlayer, hand)) {
                    return InteractionResultHolder.fail(stack);
                }
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), world.isClientSide());
        }
    }
}
