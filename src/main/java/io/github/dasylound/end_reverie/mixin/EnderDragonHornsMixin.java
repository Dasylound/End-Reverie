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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 末影龙立体造型强化：
 * 长弯龙角、眉骨脊、颊刺、下颌獠牙、背脊尖刺、翼尖骨棘与尾部箭簇。
 * 全部复用重绘后的黑紫红龙鳞贴图 UV，随原版骨骼一起摆动。
 */
@Mixin(EnderDragonModel.class)
public abstract class EnderDragonHornsMixin {

    @Shadow private ModelPart head;
    @Shadow private ModelPart jaw;
    @Shadow private ModelPart body;
    @Shadow private ModelPart[] neckParts;
    @Shadow private ModelPart[] tailParts;
    @Shadow private ModelPart leftWingTip;
    @Shadow private ModelPart rightWingTip;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void endReverie$attachDragonArmor(ModelPart root, CallbackInfo ci) {
        // 一对向后上方弯折的长龙角（多段收尖）
        this.endReverie$attach(this.head, "end_reverie_left_horn",
            CubeListBuilder.create()
                .texOffs(112, 30).addBox(-2.2F, -10.0F, -2.2F, 4.4F, 11.0F, 4.4F)
                .texOffs(112, 30).addBox(-1.8F, -17.0F, -0.5F, 3.6F, 8.0F, 3.6F)
                .texOffs(112, 30).addBox(-1.2F, -22.0F, 2.0F, 2.4F, 6.0F, 2.4F)
                .texOffs(112, 30).addBox(-0.6F, -25.0F, 4.0F, 1.2F, 4.0F, 1.2F),
            PartPose.offset(-5.5F, -7.0F, -4.0F));
        this.endReverie$attach(this.head, "end_reverie_right_horn",
            CubeListBuilder.create()
                .texOffs(112, 30).addBox(-2.2F, -10.0F, -2.2F, 4.4F, 11.0F, 4.4F)
                .texOffs(112, 30).addBox(-1.8F, -17.0F, -0.5F, 3.6F, 8.0F, 3.6F)
                .texOffs(112, 30).addBox(-1.2F, -22.0F, 2.0F, 2.4F, 6.0F, 2.4F)
                .texOffs(112, 30).addBox(-0.6F, -25.0F, 4.0F, 1.2F, 4.0F, 1.2F),
            PartPose.offset(5.5F, -7.0F, -4.0F));

        // 眉骨中央龙脊 + 左右颊刺
        this.endReverie$attach(this.head, "end_reverie_brow_spike",
            CubeListBuilder.create()
                .texOffs(176, 44).addBox(-1.0F, -6.0F, -1.5F, 2.0F, 7.0F, 3.0F),
            PartPose.offset(0.0F, -8.0F, -10.0F));
        this.endReverie$attach(this.head, "end_reverie_left_cheek",
            CubeListBuilder.create()
                .texOffs(176, 44).addBox(-4.0F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                .texOffs(176, 44).addBox(-7.0F, -1.0F, 0.5F, 3.5F, 1.5F, 1.5F),
            PartPose.offset(-7.0F, -3.0F, -6.0F));
        this.endReverie$attach(this.head, "end_reverie_right_cheek",
            CubeListBuilder.create()
                .texOffs(176, 44).addBox(0.0F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                .texOffs(176, 44).addBox(3.5F, -1.0F, 0.5F, 3.5F, 1.5F, 1.5F),
            PartPose.offset(7.0F, -3.0F, -6.0F));

        // 下颌两侧向前挑起的獠牙
        this.endReverie$attach(this.jaw, "end_reverie_left_fang",
            CubeListBuilder.create()
                .texOffs(176, 65).addBox(-0.8F, -6.0F, -1.0F, 1.6F, 7.0F, 1.8F),
            PartPose.offset(-4.5F, 0.0F, -14.0F));
        this.endReverie$attach(this.jaw, "end_reverie_right_fang",
            CubeListBuilder.create()
                .texOffs(176, 65).addBox(-0.8F, -6.0F, -1.0F, 1.6F, 7.0F, 1.8F),
            PartPose.offset(4.5F, 0.0F, -14.0F));

        // 躯干背脊一排尖刺
        for (int i = 0; i < 5; i++) {
            float z = -10.0F + i * 14.0F;
            float height = (i == 2) ? 9.0F : 7.0F;
            this.endReverie$attach(this.body, "end_reverie_back_spike_" + i,
                CubeListBuilder.create()
                    .texOffs(112, 30).addBox(-1.0F, -height, -1.5F, 2.0F, height, 3.0F)
                    .texOffs(176, 44).addBox(-0.5F, -height - 3.0F, -0.8F, 1.0F, 3.5F, 1.6F),
                PartPose.offset(0.0F, 1.0F, z));
        }

        // 颈椎背棘
        for (int i = 0; i < this.neckParts.length; i++) {
            this.endReverie$attach(this.neckParts[i], "end_reverie_neck_spike_" + i,
                CubeListBuilder.create()
                    .texOffs(112, 30).addBox(-0.9F, -5.0F, -1.2F, 1.8F, 5.5F, 2.4F),
                PartPose.offset(0.0F, -5.0F, 0.0F));
        }

        // 尾椎背棘 + 尾端箭簇鳍
        for (int i = 0; i < this.tailParts.length; i++) {
            this.endReverie$attach(this.tailParts[i], "end_reverie_tail_spike_" + i,
                CubeListBuilder.create()
                    .texOffs(112, 30).addBox(-0.8F, -4.5F, -1.0F, 1.6F, 5.0F, 2.0F),
                PartPose.offset(0.0F, -5.0F, 0.0F));
        }
        this.endReverie$attach(this.tailParts[this.tailParts.length - 1], "end_reverie_tail_fin",
            CubeListBuilder.create()
                .texOffs(176, 44).addBox(-0.8F, -6.0F, -3.0F, 1.6F, 8.0F, 6.0F)
                .texOffs(112, 30).addBox(-0.6F, -10.0F, -1.5F, 1.2F, 5.0F, 3.0F),
            PartPose.offset(0.0F, 0.0F, 3.0F));

        // 左右翼尖骨棘
        this.endReverie$attach(this.leftWingTip, "end_reverie_left_wing_claw",
            CubeListBuilder.create()
                .texOffs(176, 44).addBox(50.0F, -5.0F, -1.0F, 6.0F, 2.0F, 2.0F)
                .texOffs(112, 30).addBox(54.0F, -9.0F, -0.8F, 2.0F, 5.0F, 1.6F),
            PartPose.offset(0.0F, 0.0F, 0.0F));
        this.endReverie$attach(this.rightWingTip, "end_reverie_right_wing_claw",
            CubeListBuilder.create()
                .texOffs(176, 44).addBox(50.0F, -5.0F, -1.0F, 6.0F, 2.0F, 2.0F)
                .texOffs(112, 30).addBox(54.0F, -9.0F, -0.8F, 2.0F, 5.0F, 1.6F),
            PartPose.offset(0.0F, 0.0F, 0.0F));
    }

    @Unique
    private void endReverie$attach(ModelPart parent, String name, CubeListBuilder cubes, PartPose pose) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild(name, cubes, pose);
        ModelPart baked = LayerDefinition.create(mesh, 256, 256).bakeRoot();
        Map<String, ModelPart> children = ((ModelPartAccessor) (Object) parent).endReverie$getChildren();
        children.put(name, baked.getChild(name));
    }
}
