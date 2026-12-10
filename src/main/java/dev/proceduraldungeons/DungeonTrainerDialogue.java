package dev.proceduraldungeons;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public final class DungeonTrainerDialogue {
    private static final String PREFIX = "com.cobblemon.mod.common.api.dialogue.";
    private static final String KEY = "procedural_dungeons.trainer_dialogue_";
    private static final ResourceLocation BACKGROUND =
        ResourceLocation.fromNamespaceAndPath("cobblemon", "textures/gui/dialogue/dialogue_box.png");

    static boolean open(ServerPlayer player, Component name, Consumer<Boolean> choose) {
        try {
            Api api = Api.INSTANCE;
            Object close = api.closeAction(ignored -> {});
            Object speaker = api.speaker.newInstance(api.text.newInstance(name.copy()), null, null);
            Object prompt = api.text.newInstance(Component.translatable(KEY + "prompt"));
            Object page = api.page.newInstance("choose", "trainer", List.of(prompt), null,
                api.choices(choose, "doubles_reward"), null, null, List.of(), close);
            Object dialogue = api.dialogue.newInstance(List.of(page), BACKGROUND, close,
                Map.of("trainer", speaker), api.noop);
            api.start.invoke(null, player, dialogue);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            ProceduralDungeons.LOGGER.warn("Could not open the dungeon trainer dialogue", error);
            return false;
        }
    }

    static void replaceOptions(Object dialogue, Consumer<Boolean> choose) {
        try {
            Api api = Api.INSTANCE;
            List<?> pages = (List<?>) api.pages.invoke(dialogue);
            if (!pages.isEmpty()) {
                api.setInput.invoke(pages.getFirst(), api.choices(choose, "doubles"));
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            ProceduralDungeons.LOGGER.warn("Could not add format choices to the gym dialogue", error);
        }
    }

    private static Object function(Class<?> type, InvocationHandler action) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
            switch (method.getName()) {
                case "invoke" -> action.invoke(proxy, method, args);
                case "equals" -> proxy == args[0];
                case "hashCode" -> System.identityHashCode(proxy);
                case "toString" -> type.getSimpleName();
                default -> InvocationHandler.invokeDefault(proxy, method, args);
            });
    }

    private static final class Api {
        static final Api INSTANCE = resolve();
        final Class<?> action;
        final Constructor<?> text, option, options, speaker, page, dialogue;
        final Method close, start, pages, setInput;
        final Object always, noop;

        private static Api resolve() {
            try {
                return new Api();
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Could not resolve the Cobblemon dialogue API", error);
            }
        }

        Api() throws ReflectiveOperationException {
            action = type("DialogueAction");
            Class<?> predicate = type("DialoguePredicate");
            Class<?> textType = type("DialogueText");
            Class<?> input = type("input.DialogueInput");
            Class<?> pageType = type("DialoguePage");
            Class<?> dialogueType = type("Dialogue");
            Class<?> gibber = type("DialogueGibber");
            text = type("WrappedDialogueText").getConstructor(MutableComponent.class);
            option = type("input.DialogueOption").getConstructor(textType, String.class, action, predicate, predicate);
            options = type("input.DialogueOptionSetInput").getConstructor(List.class, type("input.DialogueTimeout"), boolean.class);
            speaker = type("DialogueSpeaker").getConstructor(textType, type("DialogueFaceProvider"), gibber);
            page = pageType.getConstructor(String.class, String.class, List.class, String.class, input,
                ResourceLocation.class, gibber, List.class, action);
            dialogue = dialogueType.getConstructor(List.class, ResourceLocation.class, action, Map.class, action);
            close = type("ActiveDialogue").getMethod("close");
            start = type("DialogueManager").getMethod("startDialogue", ServerPlayer.class, dialogueType);
            pages = dialogueType.getMethod("getPages");
            setInput = pageType.getMethod("setInput", input);
            always = function(predicate, (proxy, method, args) -> true);
            noop = function(action, (proxy, method, args) -> null);
        }

        private Object choices(Consumer<Boolean> choose, String doublesLabel) throws ReflectiveOperationException {
            return options.newInstance(List.of(
                option("singles", "singles", closeAction(ignored -> choose.accept(false))),
                option("doubles", doublesLabel, closeAction(ignored -> choose.accept(true))),
                option("cancel", "cancel", closeAction(ignored -> {}))), null, true);
        }

        private Object option(String id, String label, Object handler) throws ReflectiveOperationException {
            return option.newInstance(text.newInstance(Component.translatable(KEY + label)), id, handler, always, always);
        }

        private Object closeAction(Consumer<Object> next) {
            return function(action, (proxy, method, args) -> {
                close.invoke(args[0]);
                next.accept(args[0]);
                return null;
            });
        }

        private static Class<?> type(String name) throws ClassNotFoundException {
            return Class.forName(PREFIX + name);
        }
    }
}
