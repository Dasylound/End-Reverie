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
 *   "result": { "id": "...", "count": 1 }
 * }
 * 空格用 '.' 表示，表示该格必须为空。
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

    /** 5×5 有序图案，同时保存原始 rows+key 用于 JSON 编码。 */
    public static class Pattern {
        private final int width;
        private final int height;
        private final List<Optional<Ingredient>> ingredients;
        private final int ingredientCount;
        private final Data data;

        public Pattern(int width, int height, List<Optional<Ingredient>> ingredients, Data data) {
            this.width = width;
            this.height = height;
            this.ingredients = ingredients;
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
                    Optional<Ingredient> want = ingredients.get(x + y * width);
                    ItemStack got = input.getItem(x, y);
                    if (!Ingredient.testOptionalIngredient(want, got)) return false;
                }
            }
            return true;
        }

        public Data data() { return data; }
        public List<Optional<Ingredient>> ingredients() { return ingredients; }
        public int width() { return width; }
        public int height() { return height; }

        /** 原始 JSON 数据：key 表 + pattern 行。 */
        public record Data(Map<Character, Ingredient> key, List<String> rows) {}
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
            ROWS.fieldOf("pattern").forGetter(p -> p.data().rows())
        ).apply(inst, (key, rows) -> {
            int h = rows.size();
            int w = rows.getFirst().length();
            List<Optional<Ingredient>> list = new ArrayList<>(w * h);
            for (String row : rows) {
                for (int x = 0; x < w; x++) {
                    char c = row.charAt(x);
                    if (c == '.' || c == ' ') {
                        list.add(Optional.empty());
                    } else {
                        Ingredient ing = key.get(c);
                        if (ing == null) throw new IllegalArgumentException("reverie_terminal: undefined symbol '" + c + "'");
                        list.add(Optional.of(ing));
                    }
                }
            }
            return new Pattern(w, h, list, new Pattern.Data(key, rows));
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
