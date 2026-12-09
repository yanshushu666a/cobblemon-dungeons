package dev.proceduraldungeons;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

final class DungeonMoveArt {
    record Portrait(ItemStack model, int slot) {}

    private static final String COBBLEMON = "com.cobblemon.mod.common.";
    private static final Api API = resolve();

    private static Api resolve() {
        if (!ModList.get().isLoaded("cobblemon")) {
            return null;
        }
        try {
            return new Api();
        } catch (ReflectiveOperationException | LinkageError error) {
            ProceduralDungeons.LOGGER.warn("Could not load Cobblemon move reward graphics", error);
            return null;
        }
    }

    static Portrait portrait(UUID id) {
        if (API == null) {
            return null;
        }
        try {
            Object party = API.party.invoke(API.storage);
            if (party == null) {
                return null;
            }
            Object learner = API.findByUuid.invoke(party, id);
            if (learner == null) {
                return null;
            }
            int slot = ((List<?>) API.slots.invoke(party)).indexOf(learner) + 1;
            return new Portrait((ItemStack) API.model.invoke(null, learner), slot);
        } catch (ReflectiveOperationException | LinkageError error) {
            return null;
        }
    }

    static void drawPortrait(GuiGraphics graphics, Portrait portrait, int x, int y, int size) {
        if (portrait == null || portrait.model().isEmpty()) {
            return;
        }
        var pose = graphics.pose();
        pose.pushPose();
        try {
            float scale = size / 16.0f;
            pose.translate(x, y, 0);
            pose.scale(scale, scale, 1);
            graphics.renderItem(portrait.model(), 0, 0);
        } finally {
            pose.popPose();
        }
    }

    static boolean drawIcons(GuiGraphics graphics, String moveId, int x, int y) {
        if (API == null) {
            return false;
        }
        try {
            Object template = API.moveByName.invoke(null, moveId);
            if (template == null) {
                return false;
            }
            Object type = API.typeIcon.newInstance(x, y, API.moveType.invoke(template), null, false, true, 0f, 0f, 1f);
            Object category = API.categoryIcon.newInstance(x + 22, y, API.moveCategory.invoke(template), 1f);
            API.drawType.invoke(type, graphics);
            API.drawCategory.invoke(category, graphics);
            return true;
        } catch (ReflectiveOperationException | LinkageError error) {
            return false;
        }
    }

    private static final class Api {
        final Object storage;
        final Method party, findByUuid, slots, model, moveByName, moveType, moveCategory, drawType, drawCategory;
        final Constructor<?> typeIcon, categoryIcon;

        Api() throws ReflectiveOperationException {
            Class<?> client = Class.forName(COBBLEMON + "client.CobblemonClient");
            storage = client.getMethod("getStorage").invoke(client.getField("INSTANCE").get(null));
            party = storage.getClass().getMethod("getParty");
            findByUuid = party.getReturnType().getMethod("findByUUID", UUID.class);
            slots = party.getReturnType().getMethod("getSlots");
            Class<?> item = Class.forName(COBBLEMON + "item.PokemonItem");
            model = item.getMethod("from", Class.forName(COBBLEMON + "pokemon.Pokemon"));
            moveByName = Class.forName(COBBLEMON + "api.moves.Moves").getMethod("getByName", String.class);
            moveType = moveByName.getReturnType().getMethod("getElementalType");
            moveCategory = moveByName.getReturnType().getMethod("getDamageCategory");
            Class<?> typeWidget = Class.forName(COBBLEMON + "client.gui.TypeIcon");
            Class<?> categoryWidget = Class.forName(COBBLEMON + "client.gui.MoveCategoryIcon");
            typeIcon = typeWidget.getConstructor(Number.class, Number.class, moveType.getReturnType(),
                moveType.getReturnType(), boolean.class, boolean.class, float.class, float.class, float.class);
            categoryIcon = categoryWidget.getConstructor(Number.class, Number.class, moveCategory.getReturnType(), float.class);
            drawType = typeWidget.getMethod("render", GuiGraphics.class);
            drawCategory = categoryWidget.getMethod("render", GuiGraphics.class);
        }
    }
}
