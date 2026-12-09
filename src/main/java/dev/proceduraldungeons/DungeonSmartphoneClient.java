package dev.proceduraldungeons;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid = ProceduralDungeons.ID, value = Dist.CLIENT)
public final class DungeonSmartphoneClient {
    private static boolean blockedByServer;

    static boolean blocked(Player player) {
        return blockedByServer || (DungeonConfig.disableSmartphones() && DungeonSmartphone.inDungeon(player));
    }

    static void update(boolean blocked) {
        blockedByServer = blocked;
        Minecraft client = Minecraft.getInstance();
        if (blocked && isPhoneScreen(client.screen)) {
            client.setScreen(null);
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        blockedByServer = false;
    }

    @SubscribeEvent
    public static void openScreen(ScreenEvent.Opening event) {
        Player player = Minecraft.getInstance().player;
        if (player != null && isPhoneScreen(event.getNewScreen()) && blocked(player)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("procedural_dungeons.smartphone_disabled"), true);
        }
    }

    private static boolean isPhoneScreen(Screen screen) {
        return screen != null && screen.getClass().getName().startsWith("com.nbp.cobblemon_smartphone.");
    }
}
