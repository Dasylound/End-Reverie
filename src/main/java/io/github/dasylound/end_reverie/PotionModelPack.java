package io.github.dasylound.end_reverie;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.util.InclusiveRange;
import net.minecraftforge.event.AddPackFindersEvent;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;

/**
 * Forge 61 的客户端资源包顺序为 mod_resources, vanilla，且 vanilla 优先级更高，
 * 因此 mod  jar 内直接放 assets/minecraft/items/potion.json 会被原版覆盖。
 * 这里通过 AddPackFindersEvent 注册一个 required + TOP 的虚拟资源包，
 * 只提供这一份物品模型定义：三种新末药水用专属贴图，其余药水保持原版外观。
 */
public final class PotionModelPack {
    private static final String ID = "end_reverie:potion_models";
    private static final Identifier POTION_ITEMS = Identifier.fromNamespaceAndPath("minecraft", "items/potion.json");
    private static final byte[] PACK_MCMETA = (
        "{\"pack\":{\"description\":\"End Reverie Potion Models\",\"min_format\":[94,1],\"max_format\":94}}"
    ).getBytes(StandardCharsets.UTF_8);

    private static byte[] potionJson = new byte[0];

    private PotionModelPack() {}

    public static void init() {
        try (InputStream in = PotionModelPack.class.getResourceAsStream("/assets/minecraft/items/potion.json")) {
            if (in != null) {
                potionJson = in.readAllBytes();
                EndReverie.logInfo("[PotionModelPack] loaded potion item model override (" + potionJson.length + " bytes)");
            } else {
                EndReverie.logInfo("[PotionModelPack] WARNING: /assets/minecraft/items/potion.json not found in jar");
            }
        } catch (IOException e) {
            EndReverie.logInfo("[PotionModelPack] WARNING: failed to read potion.json: " + e);
        }
        AddPackFindersEvent.BUS.addListener(PotionModelPack::onAddPackFinders);
    }

    private static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        event.addRepositorySource(repo -> {
            PackLocationInfo info = new PackLocationInfo(ID,
                Component.literal("End Reverie Potion Models"), PackSource.BUILT_IN, Optional.empty());
            Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
                @Override
                public PackResources openPrimary(PackLocationInfo location) {
                    return new OverridePack(location);
                }

                @Override
                public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                    return new OverridePack(location);
                }
            };
            PackSelectionConfig config = new PackSelectionConfig(true, Pack.Position.TOP, true);
            Pack pack = Pack.readMetaAndCreate(info, supplier, event.getPackType(), config);
            if (pack != null) repo.accept(pack);
            else EndReverie.logInfo("[PotionModelPack] WARNING: failed to create override pack");
        });
    }

    private static final class OverridePack implements PackResources {
        private final PackLocationInfo location;

        private OverridePack(PackLocationInfo location) {
            this.location = location;
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... path) {
            if (path.length == 1 && "pack.mcmeta".equals(path[0])) {
                return () -> new ByteArrayInputStream(PACK_MCMETA);
            }
            return null;
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
            if (type == PackType.CLIENT_RESOURCES && POTION_ITEMS.equals(id)) {
                return () -> new ByteArrayInputStream(potionJson);
            }
            return null;
        }

        @Override
        public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
            if (type == PackType.CLIENT_RESOURCES && "minecraft".equals(namespace)
                && (path.isEmpty() || "items".equals(path) || path.startsWith("items/"))) {
                output.accept(POTION_ITEMS, () -> new ByteArrayInputStream(potionJson));
            }
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            return type == PackType.CLIENT_RESOURCES ? Set.of("minecraft") : Set.of();
        }

        @Override
        public <T> T getMetadataSection(MetadataSectionType<T> type) throws IOException {
            if (type.equals(PackMetadataSection.CLIENT_TYPE) || type.equals(PackMetadataSection.FALLBACK_TYPE)) {
                PackFormat fmt = PackFormat.of(94);
                @SuppressWarnings("unchecked")
                T result = (T) new PackMetadataSection(Component.literal("End Reverie Potion Models"),
                    new InclusiveRange<>(fmt, fmt));
                return result;
            }
            return null;
        }

        @Override
        public PackLocationInfo location() {
            return location;
        }

        @Override
        public void close() {}
    }
}
