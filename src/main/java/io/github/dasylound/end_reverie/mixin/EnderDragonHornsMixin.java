package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.accessor.ModelPartAccessor;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.monster.dragon.EnderDragonModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 给原版末影龙加上一对向后上方弯曲的龙角。
 * 角作为 head 的子部件随头部一起转动，复用原版 dragon.png 的深色龙鳞区域，不新增贴图。
 */
@Mixin(EnderDragonModel.class)
public abstract class EnderDragonHornsMixin {

    @Shadow
    private ModelPart head;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void endReverie$attachDragonHorns(ModelPart root, CallbackInfo ci) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();

        // 左角：根部从头顶后侧伸出，两段向后上方弯折，末端收尖
        PartDefinition leftHorn = parts.addOrReplaceChild("end_reverie_left_horn",
            CubeListBuilder.create()
                .texOffs(112, 30).addBox(-2.0F, -9.0F, -2.0F, 4.0F, 10.0F, 4.0F)
                .texOffs(112, 30).addBox(-1.5F, -16.0F, -3.0F, 3.0F, 8.0F, 3.0F)
                .texOffs(112, 30).addBox(-1.0F, -19.0F, -4.0F, 2.0F, 4.0F, 2.0F),
            PartPose.offset(-5.5F, -6.0F, -5.0F));
        leftHorn.addOrReplaceChild("tip",
            CubeListBuilder.create()
                .texOffs(112, 30).addBox(-0.8F, -4.0F, -1.5F, 1.6F, 5.0F, 1.6F),
            PartPose.offset(0.0F, -16.0F, -3.0F));

        // 右角镜像
        PartDefinition rightHorn = parts.addOrReplaceChild("end_reverie_right_horn",
            CubeListBuilder.create()
                .texOffs(112, 30).addBox(-2.0F, -9.0F, -2.0F, 4.0F, 10.0F, 4.0F)
                .texOffs(112, 30).addBox(-1.5F, -16.0F, -3.0F, 3.0F, 8.0F, 3.0F)
                .texOffs(112, 30).addBox(-1.0F, -19.0F, -4.0F, 2.0F, 4.0F, 2.0F),
            PartPose.offset(5.5F, -6.0F, -5.0F));
        rightHorn.addOrReplaceChild("tip",
            CubeListBuilder.create()
                .texOffs(112, 30).addBox(-0.8F, -4.0F, -1.5F, 1.6F, 5.0F, 1.6F),
            PartPose.offset(0.0F, -16.0F, -3.0F));

        ModelPart baked = LayerDefinition.create(mesh, 256, 256).bakeRoot();
        Map<String, ModelPart> children = ((ModelPartAccessor) (Object) this.head).endReverie$getChildren();
        children.put("end_reverie_left_horn", baked.getChild("end_reverie_left_horn"));
        children.put("end_reverie_right_horn", baked.getChild("end_reverie_right_horn"));
    }
}
