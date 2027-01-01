package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dasylound.end_reverie.item.AccessoryItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 玩家饰品渲染层：按玩家饰品槽（BODY 装备位，已由 {@code AccessoryNetwork} 同步到客户端）里的饰品类别，
 * 把饰品模型画在人物对应的身体部位上。当前只实现了项链：挂在身体骨骼的颈环 + 胸前吊坠。
 * 第三视角、F5 看自己与其他玩家都会显示（由 AvatarRenderer 的两个模型类型各自挂载）。
 */
public class AccessoryRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {

    private final NecklaceAccessoryModel necklace;

    public AccessoryRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, EntityModelSet modelSet) {
        super(parent);
        this.necklace = new NecklaceAccessoryModel(modelSet.bakeLayer(NecklaceAccessoryModel.LAYER_LOCATION));
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       AvatarRenderState state, float limbSwing, float limbSwingAmount) {
        if (state.isInvisible) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Entity entity = level.getEntity(state.id);
        if (!(entity instanceof Player player)) return;
        ItemStack stack = Accessories.getAccessory(player);
        if (!(stack.getItem() instanceof AccessoryItem accessory)) return;
        if (accessory.getAccessoryType() != AccessoryType.NECKLACE) return;

        this.necklace.setupAnim(state);
        collector.submitModel(this.necklace, state, poseStack,
            RenderTypes.entityCutoutNoCull(NecklaceAccessoryModel.TEXTURE),
            packedLight, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
    }
}
