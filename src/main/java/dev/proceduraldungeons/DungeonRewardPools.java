package dev.proceduraldungeons;

import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class DungeonRewardPools {
    private static final ResourceLocation MASTER_BALL = ResourceLocation.parse("cobblemon:master_ball");
    private static final ResourceLocation ORIGIN_BALL = ResourceLocation.parse("cobblemon:ancient_origin_ball");
    private static final Set<ResourceLocation> EXCLUDED_BALLS = Set.of(
        ResourceLocation.parse("cobblemon_dreamweaving_prism_ball:prism_ball"),
        ResourceLocation.parse("cobblemon_dreamweaving_prism_ball:dreamweaving_prism_ball"));

    enum Pool {
        EFFORT("effortVitaminChance", "effort_vitamins", 35, 1, 3),
        EXPERIENCE("experienceCandyChance", "experience_candy", 50, 1, 3),
        RARE_CANDY("rareCandyChance", "rare_candy", 20, 1, 2),
        MINT("mintChance", "mints", 25, 1, 2),
        STONE("evolutionStoneChance", "evolution_stones", 25, 1, 1),
        BALL("pokeBallChance", "poke_balls", 65, 1, 4),
        HELD("heldItemChance", "cobblemon_held_items", 10, 1, 1),
        CAPSULE("abilityCapsuleChance", "ability_capsule", 10, 1, 1),
        PATCH("abilityPatchChance", "ability_patch", 4, 1, 1),
        CAP("bottleCapChance", "bottle_caps", 5, 1, 1),
        BERRY("berryChance", "berries", 45, 2, 6),
        APRICORN("apricornChance", "apricorns", 35, 2, 6),
        EVOLUTION("evolutionItemChance", "evolution_items", 20, 1, 1),
        FORM("formChangeChance", "form_change", 10, 1, 1),
        TERA("teraShardChance", "tera_shards", 8, 1, 4);

        private final String configKey;
        private final TagKey<Item> tag;
        private final int defaultChance, minimum, maximum;

        Pool(String configKey, String poolName, int defaultChance, int minimum, int maximum) {
            this.configKey = configKey;
            this.tag = tag(poolName);
            this.defaultChance = defaultChance;
            this.minimum = minimum;
            this.maximum = maximum;
        }

        String configKey() { return configKey; }
        int defaultChance() { return defaultChance; }
    }

    private static TagKey<Item> tag(String poolName) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(ProceduralDungeons.ID, "rewards/" + poolName));
    }

    static void add(Deque<ItemStack> loot, DungeonConfig.ChestRewards settings, RandomSource random) {
        int supplyStacks = 0;
        for (int slot = 0; slot < 27; slot++) {
            if (random.nextInt(4) == 0) {
                supplyStacks++;
            }
        }
        draw(loot, items(tag("vanilla_supplies"), settings.allowHealing()), random, supplyStacks, 2, 8);
        for (Pool pool : Pool.values()) {
            if (random.nextInt(100) >= settings.poolChances().getOrDefault(pool, pool.defaultChance)) {
                continue;
            }
            TagKey<Item> source = pool == Pool.HELD ? TagKey.create(Registries.ITEM, settings.heldItemTag()) : pool.tag;
            List<Item> choices = items(source, settings.allowHealing());
            if (pool == Pool.EVOLUTION || pool == Pool.HELD) {
                choices.removeIf(item -> overlapsAnotherPool(new ItemStack(item), pool));
            }
            if (pool == Pool.BALL) {
                drawBall(loot, choices, random);
            } else if (pool == Pool.EXPERIENCE) {
                var weighted = SimpleWeightedRandomList.<Item>builder();
                for (Item candy : choices) {
                    weighted.add(candy, experienceCandyWeight(BuiltInRegistries.ITEM.getKey(candy)));
                }
                weighted.build().getRandomValue(random).ifPresent(candy ->
                    loot.add(new ItemStack(candy, random.nextInt(pool.minimum, pool.maximum + 1))));
            } else {
                draw(loot, choices, random, pool == Pool.HELD ? settings.heldItemRolls() : 1, pool.minimum, pool.maximum);
            }
        }
    }

    static int experienceCandyWeight(ResourceLocation id) {
        return switch (id.toString()) {
            case "cobblemon:exp_candy_xs" -> 50;
            case "cobblemon:exp_candy_s" -> 29;
            case "cobblemon:exp_candy_m" -> 15;
            case "cobblemon:exp_candy_l" -> 5;
            case "cobblemon:exp_candy_xl" -> 1;
            default -> 1;
        };
    }

    private static void drawBall(Deque<ItemStack> loot, List<Item> choices, RandomSource random) {
        var weighted = SimpleWeightedRandomList.<Item>builder();
        for (Item item : choices) {
            int weight = ballWeight(BuiltInRegistries.ITEM.getKey(item));
            if (weight > 0) {
                weighted.add(item, weight);
            }
        }
        weighted.build().getRandomValue(random).ifPresent(item ->
            loot.add(new ItemStack(item, BuiltInRegistries.ITEM.getKey(item).equals(MASTER_BALL) ? 1 : random.nextInt(1, 5))));
    }

    static int ballWeight(ResourceLocation id) {
        if (EXCLUDED_BALLS.contains(id)) {
            return 0;
        }
        return id.equals(MASTER_BALL) || id.equals(ORIGIN_BALL) ? 1 : 20;
    }

    static boolean excludedBall(ItemStack stack) {
        return ballWeight(BuiltInRegistries.ITEM.getKey(stack.getItem())) == 0;
    }

    private static boolean overlapsAnotherPool(ItemStack stack, Pool pool) {
        return stack.is(Pool.STONE.tag) || pool == Pool.HELD && (stack.is(Pool.EVOLUTION.tag)
            || stack.is(Pool.FORM.tag) || stack.is(Pool.BERRY.tag));
    }

    static void limitVitamins(Deque<ItemStack> loot) {
        boolean found = false;
        for (var iterator = loot.iterator(); iterator.hasNext();) {
            if (iterator.next().is(Pool.EFFORT.tag)) {
                if (found) {
                    iterator.remove();
                }
                found = true;
            }
        }
    }

    private static List<Item> items(TagKey<Item> tag, boolean allowHealing) {
        var choices = new ArrayList<Item>();
        BuiltInRegistries.ITEM.getTag(tag).ifPresent(pool -> pool.stream().map(Holder::value)
            .filter(item -> allowHealing || !DungeonRuns.isHealingConsumable(new ItemStack(item)))
            .forEach(choices::add));
        return choices;
    }

    private static void draw(Deque<ItemStack> loot, List<Item> choices, RandomSource random, int rolls, int minimum, int maximum) {
        for (int i = 0; i < rolls && !choices.isEmpty(); i++) {
            Item item = choices.remove(random.nextInt(choices.size()));
            loot.add(new ItemStack(item, random.nextInt(minimum, maximum + 1)));
        }
    }
}
