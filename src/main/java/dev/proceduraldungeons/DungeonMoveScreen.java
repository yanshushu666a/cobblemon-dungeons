package dev.proceduraldungeons;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class DungeonMoveScreen extends Screen {
    private static final int PAGE_SIZE = 6;
    private final DungeonMovePayloads.OfferMenu menu;
    private final Map<UUID, DungeonMoveArt.Portrait> portraits = new HashMap<>();
    private int page;
    private int selected = -1;
    private Button confirm;
    private boolean waiting;

    private DungeonMoveScreen(DungeonMovePayloads.OfferMenu menu, int page) {
        super(rewardTitle(menu));
        this.menu = menu;
        this.page = Math.min(page, lastPage());
    }

    static Component rewardTitle(DungeonMovePayloads.OfferMenu menu) {
        String kind = menu.bonus() ? "bonus" : "floor";
        if (menu.options() == 6 && menu.roundPicks() == (menu.bonus() ? 1 : 3)) {
            return Component.translatable("procedural_dungeons.moves_" + kind + "_title_six");
        }
        return Component.translatable("procedural_dungeons.moves_" + kind + "_title",
            menu.options(), menu.roundPicks());
    }

    static void receive(DungeonMovePayloads.OfferMenu menu) {
        Minecraft minecraft = Minecraft.getInstance();
        if (menu.refresh() && !(minecraft.screen instanceof DungeonMoveScreen)) {
            return;
        }
        if (menu.cards().isEmpty()) {
            if (minecraft.screen instanceof DungeonMoveScreen) {
                minecraft.setScreen(null);
            }
        } else {
            int page = minecraft.screen instanceof DungeonMoveScreen current ? current.page : 0;
            minecraft.setScreen(new DungeonMoveScreen(menu, page));
        }
    }

    @Override
    protected void init() {
        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, menu.cards().size());
        for (int index = start; index < end; index++) {
            var card = menu.cards().get(index);
            int choice = index;
            var button = addRenderableWidget(new MoveButton(choice, card));
            button.setTooltip(Tooltip.create(learner(card).copy().append("\n").append(stats(card))
                .append("\n\n").append(card.description())));
            button.setTooltipDelay(Duration.ofMillis(750));
        }
        int controls = footerY();
        int left = panelLeft() + 8;
        if (lastPage() > 0) {
            addRenderableWidget(Button.builder(Component.literal("<"), button -> changePage(-1))
                .bounds(left, controls, 20, 20).build()).active = page > 0;
            addRenderableWidget(Button.builder(Component.literal(">"), button -> changePage(1))
                .bounds(left + 54, controls, 20, 20).build()).active = page < lastPage();
        }
        int actionWidth = Math.min(102, (panelWidth() - 90) / 2);
        int right = panelLeft() + panelWidth() - 8;
        confirm = addRenderableWidget(Button.builder(Component.translatable("procedural_dungeons.moves_confirm"),
            button -> pick(selected)).bounds(right - 2 * actionWidth - 4, controls, actionWidth, 20).build());
        confirm.active = selected >= 0 && !waiting;
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
            .bounds(right - actionWidth, controls, actionWidth, 20).build());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        int left = panelLeft();
        int right = left + panelWidth();
        graphics.fill(left, top(), right, footerY() + 26, 0xF0192630);
        graphics.fill(left, top(), right, top() + 2, 0xFF75C9AC);
        graphics.drawCenteredString(font, title, width / 2, top() + 6, menu.bonus() ? 0xFFE3AA : 0xFFFFFF);
        graphics.drawCenteredString(font, Component.translatable("procedural_dungeons.moves_remaining", menu.picks(), menu.rounds()),
            width / 2, top() + 19, 0xA8C5CE);
        int preview = selected;
        for (int index = page * PAGE_SIZE; index < Math.min((page + 1) * PAGE_SIZE, menu.cards().size()); index++) {
            int x = cardX(index), y = cardY(index);
            if (mouseX >= x && mouseX < x + cardWidth() && mouseY >= y && mouseY < y + 29) {
                preview = index;
            }
        }
        renderDetails(graphics, preview, left + 8, right - 8, mouseX, mouseY);
        if (lastPage() > 0) {
            graphics.drawCenteredString(font, (page + 1) + "/" + (lastPage() + 1), left + 45, footerY() + 6, 0xD3E5EC);
        }
    }

    private void renderDetails(GuiGraphics graphics, int index, int left, int right, int mouseX, int mouseY) {
        int y = top() + 130;
        graphics.fill(left, y, right, footerY() - 4, 0xFF101B23);
        if (index < 0) {
            graphics.drawString(font, Component.translatable("procedural_dungeons.moves_preview"), left + 6, y + 8, 0xA8C5CE);
            return;
        }
        var card = menu.cards().get(index);
        var portrait = portrait(card);
        int x = left + 6;
        if (portrait != null) {
            DungeonMoveArt.drawPortrait(graphics, portrait, x, y + 7, 44);
            x += 50;
        }
        int textWidth = right - x - 6;
        graphics.drawString(font, font.plainSubstrByWidth(learner(card).getString(), textWidth), x, y + 4, 0xFFE3AA);
        graphics.drawString(font, font.plainSubstrByWidth(card.move().getString(), textWidth), x, y + 15, 0xFFFFFF);
        boolean icons = DungeonMoveArt.drawIcons(graphics, card.moveId(), x, y + 25);
        Component lineStats = icons ? Component.translatable("procedural_dungeons.moves_numbers", power(card), card.pp())
            : stats(card);
        graphics.drawString(font, lineStats, x + (icons ? 50 : 0), y + 29, 0x8DDEC0);
        int lineY = y + 45;
        for (var line : font.split(card.description(), textWidth)) {
            if (lineY + font.lineHeight > footerY() - 4) {
                break;
            }
            graphics.drawString(font, line, x, lineY, 0xD3E5EC);
            lineY += 10;
        }
        if (icons && mouseX >= x && mouseX < x + 46 && mouseY >= y + 25 && mouseY < y + 43) {
            graphics.renderTooltip(font, mouseX < x + 20 ? card.type() : card.category(), mouseX, mouseY);
        }
    }

    private DungeonMoveArt.Portrait portrait(DungeonMovePayloads.Card card) {
        return portraits.computeIfAbsent(card.learner(), DungeonMoveArt::portrait);
    }

    private Component learner(DungeonMovePayloads.Card card) {
        return Component.translatable("procedural_dungeons.moves_learner", card.pokemon());
    }

    private static Object power(DungeonMovePayloads.Card card) {
        return card.power() > 0 ? card.power() : "—";
    }

    private static Component stats(DungeonMovePayloads.Card card) {
        return Component.translatable("procedural_dungeons.moves_stats", card.type(), card.category(),
            power(card), card.pp() > 0 ? card.pp() : "—");
    }

    private final class MoveButton extends Button {
        private final int index;
        private final DungeonMovePayloads.Card card;

        MoveButton(int index, DungeonMovePayloads.Card card) {
            super(cardX(index), cardY(index), cardWidth(), 29,
                Component.translatable("procedural_dungeons.moves_for_pokemon", card.pokemon(), card.move()),
                button -> {
                    DungeonMoveScreen.this.selected = index;
                    confirm.active = !waiting;
                }, DEFAULT_NARRATION);
            this.index = index;
            this.card = card;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            int x = getX();
            int y = getY();
            boolean chosen = index == DungeonMoveScreen.this.selected;
            graphics.fill(x, y, x + getWidth(), y + getHeight(),
                chosen ? 0xFF31584E : isHoveredOrFocused() ? 0xFF294657 : 0xFF1E3542);
            graphics.fill(x, y, x + 2, y + getHeight(), chosen ? 0xFF75C9AC : 0xFF456575);
            var portrait = portrait(card);
            int padding = 6;
            if (portrait != null) {
                DungeonMoveArt.drawPortrait(graphics, portrait, x + 3, y + 3, 23);
                padding = 29;
            }
            Component name = portrait != null && portrait.slot() > 0
                ? Component.translatable("procedural_dungeons.moves_party_slot", portrait.slot(), card.pokemon())
                : card.pokemon();
            int textWidth = getWidth() - padding - 4;
            graphics.drawString(font, font.plainSubstrByWidth(name.getString(), textWidth), x + padding, y + 5, 0xFFE3AA);
            graphics.drawString(font, font.plainSubstrByWidth(card.move().getString(), textWidth), x + padding, y + 16, 0xFFFFFF);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void pick(int index) {
        if (!waiting && index >= 0) {
            waiting = true;
            confirm.active = false;
            PacketDistributor.sendToServer(new DungeonMovePayloads.Pick(menu.token(), index));
        }
    }

    private void changePage(int direction) {
        page += direction;
        selected = -1;
        rebuildWidgets();
    }

    private int lastPage() {
        return (menu.cards().size() - 1) / PAGE_SIZE;
    }

    private int top() { return Math.max(2, (height - 225) / 2); }
    private int footerY() { return Math.min(top() + 199, height - 24); }
    private int panelWidth() { return Math.min(442, width - 16); }
    private int panelLeft() { return (width - panelWidth()) / 2; }
    private int cardWidth() { return (panelWidth() - 26) / 2; }

    private int cardX(int index) {
        return index % 2 == 0 ? width / 2 - cardWidth() - 5 : width / 2 + 5;
    }

    private int cardY(int index) {
        return top() + 32 + (index % PAGE_SIZE) / 2 * 32;
    }
}
