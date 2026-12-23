package io.github.dasylound.end_reverie;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

/**
 * 「该隐墓地」群系资源键。放在普通类中供各 Mixin 引用，
 * 因为 Mixin 类不允许声明非 private 的 static 字段。
 */
public final class CainGraveyard {

    public static final ResourceKey<Biome> BIOME_KEY = ResourceKey.create(
        Registries.BIOME,
        Identifier.fromNamespaceAndPath("end_reverie", "cain_graveyard")
    );

    private CainGraveyard() {
    }
}
