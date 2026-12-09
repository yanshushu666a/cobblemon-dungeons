package dev.proceduraldungeons;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

final class DungeonMoveRewards {
    private final DungeonConfig.MoveRewards rules;
    private final List<CobblemonEncounters.MoveOffer> offers = new ArrayList<>();
    private int rounds;
    private int bonusRounds;
    private boolean bonus;
    private int picks;
    private UUID token = UUID.randomUUID();

    DungeonMoveRewards(DungeonConfig.MoveRewards rules) {
        this.rules = rules;
    }

    void earnFloor() {
        rounds = (int) Math.min(Integer.MAX_VALUE, (long) rounds + rules.rounds());
    }

    void earnDoubleBattle() {
        earnBonusRounds(1);
    }

    void earnBonusRounds(int count) {
        bonusRounds = (int) Math.min(Integer.MAX_VALUE, (long) bonusRounds + count);
    }

    boolean prepare(Function<DungeonConfig.MoveRewards, List<CobblemonEncounters.MoveOffer>> roll) {
        if (offers.isEmpty() && (rounds > 0 || bonusRounds > 0)) {
            bonus = bonusRounds > 0;
            var round = bonus ? new DungeonConfig.MoveRewards(1, 1, 6, rules.restrictLearnset()) : rules;
            offers.addAll(roll.apply(round));
            if (!offers.isEmpty()) {
                picks = Math.min(round.picks(), offers.size());
                token = UUID.randomUUID();
            }
        }
        return !offers.isEmpty();
    }

    int picks() {
        return picks;
    }

    DungeonMovePayloads.OfferMenu menu(boolean refresh) {
        int total = (int) Math.min(Integer.MAX_VALUE, (long) rounds + bonusRounds);
        return new DungeonMovePayloads.OfferMenu(token, total, picks, bonus ? 6 : rules.options(),
            bonus ? 1 : rules.picks(), bonus, refresh, offers.stream()
            .map(CobblemonEncounters::moveCard).toList());
    }

    CobblemonEncounters.MoveOffer pick(UUID requestedToken, int index, Predicate<CobblemonEncounters.MoveOffer> claim) {
        if (!token.equals(requestedToken) || index < 0 || index >= offers.size()) {
            return null;
        }
        CobblemonEncounters.MoveOffer offer = offers.remove(index);
        boolean learned = claim.test(offer);
        if (learned) {
            picks--;
        }
        picks = Math.min(picks, offers.size());
        if (picks == 0 || offers.isEmpty()) {
            offers.clear();
            if (bonus) {
                bonusRounds--;
            } else {
                rounds--;
            }
            picks = 0;
        }
        token = UUID.randomUUID();
        return learned ? offer : null;
    }

    CompoundTag save() {
        var data = new CompoundTag();
        data.putInt("rounds", rounds);
        data.putInt("bonusRounds", bonusRounds);
        data.putBoolean("bonus", bonus);
        data.putInt("picks", picks);
        var savedOffers = new ListTag();
        for (var offer : offers) {
            var tag = new CompoundTag();
            tag.putUUID("pokemon", offer.pokemon());
            tag.putString("move", offer.move());
            tag.putString("pokemonName", offer.pokemonName().getString());
            tag.putString("moveName", offer.moveName().getString());
            savedOffers.add(tag);
        }
        data.put("offers", savedOffers);
        return data;
    }

    void load(CompoundTag data) {
        rounds = Math.max(0, data.getInt("rounds"));
        bonusRounds = Math.max(0, data.getInt("bonusRounds"));
        bonus = data.getBoolean("bonus");
        if (bonus ? bonusRounds > 0 : rounds > 0) {
            for (Tag entry : data.getList("offers", Tag.TAG_COMPOUND)) {
                var tag = (CompoundTag) entry;
                if (tag.hasUUID("pokemon") && !tag.getString("move").isEmpty()) {
                    offers.add(new CobblemonEncounters.MoveOffer(tag.getUUID("pokemon"), tag.getString("move"),
                        Component.literal(tag.getString("pokemonName")), Component.literal(tag.getString("moveName"))));
                }
            }
            picks = Math.clamp(data.getInt("picks"), 0, offers.size());
            if (picks == 0) {
                offers.clear();
            }
        }
    }
}
