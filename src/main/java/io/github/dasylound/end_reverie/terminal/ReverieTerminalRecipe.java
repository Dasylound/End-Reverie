package io.github.dasylound.end_reverie.terminal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * 新末终端专用配方：和原版有序合成一样，但网格最大 5×5。
 * 数据驱动，JSON 放在 data/end_reverie/reverie_terminal/ 下。
 *
 * JSON 格式：
 * {
 *   "type": "end_reverie:reverie_terminal",
 *   "pattern": ["XXXXX", "..X..", "..."],  最多 5 行、每行最多 5 列
 *   "key": { "X": "minecraft:..." },
 *   "counts": { "X": 64 },                 可选：每格需要放入的数量，默认 1
 *   "result": { "id": "...", "count": 1 }
 * }
 * 空格用 '.' 表示，表示该格必须为空。
 * 图案会按非空内容自动裁边，和原版有序合成一样匹配 5×5 网格中的任意位置。
 */
public class ReverieTerminalRecipe implements CraftingRecipe {
    public static final int MAX_SIZE = 5;

    private final String group;
    private final CraftingBookCategory category;
    private final Pattern pattern;
    private final ItemStack result;
    private final boolean showNotification;

    public ReverieTerminalRecipe(String group, CraftingBookCategory category, Pattern pattern,
                                 ItemStack result, boolean showNotification) {
        this.group = group;
        this.category = category;
        this.pattern = pattern;
        this.result = result;
        this.showNotification = showNotification;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return pattern.matches(input);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        return CraftingRecipe.defaultCraftingReminder(input);
    }

    @Override
    public boolean showNotification() { return showNotification; }

    @Override
    public String group() { return group; }

    @Override
    public CraftingBookCategory category() { return category; }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.createFromOptionals(pattern.ingredients);
    }

    @Override
    public RecipeSerializer<? extends CraftingRecipe> getSerializer() {
        return EndReverieTerminalRegisters.REVERIE_TERMINAL_SERIALIZER.get();
    }

    @Override
    public RecipeType<CraftingRecipe> getType() {
        @SuppressWarnings("unchecked")
        RecipeType<CraftingRecipe> t = (RecipeType<CraftingRecipe>) (RecipeType<?>) EndReverieTerminalRegisters.REVERIE_TERMINAL_RECIPE_TYPE.get();
        return t;
    }

    public ItemStack getResult() { return result; }

    /** 取裁边后图案中 (x, y) 格所需数量；空格或越界返回 0。 */
    public int requiredCount(int x, int y) { return pattern.requiredCount(x, y); }

    /** 5×5 有序图案，同时保存原始 rows+key+counts 用于 JSON 编码。 */
    public static class Pattern {
        private final int width;
        private final int height;
        private final List<Optional<Ingredient>> ingredients;
        private final List<Integer> counts;
        private final int ingredientCount;
        private final Data data;

        public Pattern(int width, int height, List<Optional<Ingredient>> ingredients,
                       List<Integer> counts, Data data) {
            this.width = width;
            this.height = height;
            this.ingredients = ingredients;
            this.counts = counts;
            this.data = data;
            int n = 0;
            for (Optional<Ingredient> o : ingredients) if (o.isPresent()) n++;
            this.ingredientCount = n;
        }

        public boolean matches(CraftingInput input) {
            if (input.ingredientCount() != ingredientCount) return false;
            if (input.width() != width || input.height() != height) return false;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int idx = x + y * width;
                    Optional<Ingredient> want = ingredients.get(idx);
                    ItemStack got = input.getItem(x, y);
                    if (!Ingredient.testOptionalIngredient(want, got)) return false;
                    if (got.getCount() < counts.get(idx)) return false;
                }
            }
            return true;
        }

        public int requiredCount(int x, int y) {
            if (x < 0 || y < 0 || x >= width || y >= height) return 0;
            return counts.get(x + y * width);
        }

        public Data data() { return data; }
        public List<Optional<Ingredient>> ingredients() { return ingredients; }
        public List<Integer> counts() { return counts; }
        public int width() { return width; }
        public int height() { return height; }

        /** 原始 JSON 数据：key 表、counts 表、pattern 行。 */
        public record Data(Map<Character, Ingredient> key, Map<Character, Integer> counts, List<String> rows) {}
    }

    /** pattern 的 JSON 编解码。 */
    public static class PatternCodec {
        private static final Codec<List<String>> ROWS = Codec.STRING.listOf().comapFlatMap(rows -> {
            if (rows.isEmpty()) return DataResult.error(() -> "reverie_terminal: empty pattern");
            if (rows.size() > MAX_SIZE) return DataResult.error(() -> "reverie_terminal: too many rows (max 5)");
            int w = rows.getFirst().length();
            if (w == 0 || w > MAX_SIZE) return DataResult.error(() -> "reverie_terminal: invalid row width (max 5)");
            for (String r : rows) {
                if (r.length() != w) return DataResult.error(() -> "reverie_terminal: rows must have equal width");
            }
            return DataResult.success(rows);
        }, Function.identity());

        private static final Codec<Character> SYMBOL = Codec.STRING.comapFlatMap(s -> {
            if (s.length() != 1) return DataResult.error(() -> "reverie_terminal: key must be single char");
            char c = s.charAt(0);
            if (c == '.') return DataResult.error(() -> "reverie_terminal: '.' is reserved (empty slot)");
            return DataResult.success(c);
        }, String::valueOf);

        public static final MapCodec<Pattern> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Codec.unboundedMap(SYMBOL, Ingredient.CODEC).fieldOf("key").forGetter(p -> p.data().key()),
            Codec.unboundedMap(SYMBOL, Codec.intRange(1, 64)).optionalFieldOf("counts", Map.of())
                .forGetter(p -> p.data().counts()),
            ROWS.fieldOf("pattern").forGetter(p -> p.data().rows())
        ).apply(inst, (key, counts, rows) -> {
            int rawH = rows.size();
            int rawW = rows.getFirst().length();
            // 按非空格裁边，和原版有序合成一致
            int minX = rawW, maxX = -1, minY = rawH, maxY = -1;
            for (int y = 0; y < rawH; y++) {
                String row = rows.get(y);
                for (int x = 0; x < rawW; x++) {
                    char c = row.charAt(x);
                    if (c != '.' && c != ' ') {
                        minX = Math.min(minX, x);
                        maxX = Math.max(maxX, x);
                        minY = Math.min(minY, y);
                        maxY = Math.max(maxY, y);
                    }
                }
            }
            if (maxX < 0) throw new IllegalArgumentException("reverie_terminal: empty pattern contents");
            int w = maxX - minX + 1;
            int h = maxY - minY + 1;
            List<Optional<Ingredient>> list = new ArrayList<>(w * h);
            List<Integer> slotCounts = new ArrayList<>(w * h);
            for (int y = minY; y <= maxY; y++) {
                String row = rows.get(y);
                for (int x = minX; x <= maxX; x++) {
                    char c = row.charAt(x);
                    if (c == '.' || c == ' ') {
                        list.add(Optional.empty());
                        slotCounts.add(0);
                    } else {
                        Ingredient ing = key.get(c);
                        if (ing == null) throw new IllegalArgumentException("reverie_terminal: undefined symbol '" + c + "'");
                        list.add(Optional.of(ing));
                        slotCounts.add(counts.getOrDefault(c, 1));
                    }
                }
            }
            return new Pattern(w, h, list, slotCounts, new Pattern.Data(key, counts, rows));
        }));
    }

    /** 序列化器：JSON 编解码 + 网络同步编解码。 */
    public static class Serializer implements RecipeSerializer<ReverieTerminalRecipe> {
        public static final MapCodec<ReverieTerminalRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Codec.STRING.optionalFieldOf("group", "").forGetter(r -> r.group),
            CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(r -> r.category),
            PatternCodec.CODEC.forGetter(r -> r.pattern),
            ItemStack.CODEC.fieldOf("result").forGetter(r -> r.result),
            Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(r -> r.showNotification)
        ).apply(inst, ReverieTerminalRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, ReverieTerminalRecipe> STREAM =
            ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<ReverieTerminalRecipe> codec() { return CODEC; }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ReverieTerminalRecipe> streamCodec() { return STREAM; }
    }
}
