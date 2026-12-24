package io.github.dasylound.end_reverie;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 海怪图洛美罗模型：烘焙自桌面「model图洛美罗·德拉希·霍路波东.bbmodel」（22 cube、64×64 UV，
 * 使用 bbmodel 内嵌的最终完整贴图 texture4），并按用户要求整体放大 10 倍（初版 5 倍，再增大 2 倍）。
 *
 * 1.21.11 LivingEntityRenderer 提交模型前执行 scale(-1,-1,1) 与 translate(0,-1.501,0)，
 * 即模型局部 y=24（1.5 格）对应实体脚底。本模型 bb_main 偏移 (0,143,0) 并 withScale(10.0F)，
 * 使 10 倍放大后的触手尖端仍恰好落在实体脚底附近，头部位于实体脚上方约 16~22 格，口器约 15.1 格。
 *
 * 分组：head（头盖）、mouth（口器四瓣）、tentacle_0..15（16 根独立可动触手），
 * 由 {@link TulomeroRenderer.TulomeroRenderState} 驱动挥触手 / 咀嚼 / 喷墨三种动画。
 */
@OnlyIn(Dist.CLIENT)
public class TulomeroModel extends EntityModel<TulomeroRenderer.TulomeroRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "tulomero"), "main");

    private static final float[] BASE_X = {
        0.2581F, 0.3491F, 0.2401F, 0.2295F, 0.1840F, 0.0113F, -3.0758F, -0.2224F,
        -0.2182F, -2.8318F, -0.3605F, -0.0149F, 0.2052F, 0.2572F, 0.0968F, -0.2295F
    };
    private static final float[] BASE_Y = {
        0.0466F, 0.0436F, -0.0847F, 0.0421F, 0.0426F, 0.0421F, -0.9142F, -0.0054F,
        0.0436F, -0.0740F, -0.0189F, 0.0410F, 0.0704F, 0.0660F, 0.1264F, 0.0421F
    };
    private static final float[] BASE_Z = {
        -0.0506F, 0.0F, 0.1371F, 0.2620F, 0.2184F, 0.2620F, -2.8194F, 0.1704F,
        0.0F, 2.9317F, -0.3817F, -0.3494F, -0.2593F, -0.0845F, -0.2640F, -0.2620F
    };

    private final ModelPart head;
    private final ModelPart mouth;
    private final ModelPart[] tentacles = new ModelPart[16];

    public TulomeroModel(ModelPart root) {
        super(root);
        ModelPart bbMain = root.getChild("bb_main");
        this.head = bbMain.getChild("head");
        this.mouth = this.head.getChild("mouth");
        for (int i = 0; i < 16; i++) {
            this.tentacles[i] = bbMain.getChild("tentacle_" + i);
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        // 10 倍放大 + 贴脚底（见类注释）
        PartDefinition bbMain = partdefinition.addOrReplaceChild("bb_main",
            CubeListBuilder.create(), PartPose.offset(0.0F, 143.0F, 0.0F).withScale(10.0F));

        // 头盖（element 0）
        PartDefinition head = bbMain.addOrReplaceChild("head",
            CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4.0F, -47.0F, -1.0F, 10.0F, 11.0F, 10.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, 0.0F, 0.0F));

        // 口器四瓣（element 1..5）：咀嚼 / 喷墨时张开，露出贴图上的红色口部
        PartDefinition mouth = head.addOrReplaceChild("mouth", CubeListBuilder.create(),
            PartPose.offset(0.0F, 0.0F, 0.0F));
        mouth.addOrReplaceChild("mouth_core", CubeListBuilder.create().texOffs(0, 21)
            .addBox(-3.0F, -36.0F, 0.0F, 8.0F, 2.0F, 8.0F, CubeDeformation.NONE), PartPose.ZERO);
        mouth.addOrReplaceChild("mouth_z_p", CubeListBuilder.create().texOffs(12, 31)
            .addBox(-5.0F, -36.0F, 8.0F, 12.0F, 2.0F, 3.0F, CubeDeformation.NONE), PartPose.ZERO);
        mouth.addOrReplaceChild("mouth_z_n", CubeListBuilder.create().texOffs(12, 31)
            .addBox(-5.0F, -36.0F, -3.0F, 12.0F, 2.0F, 3.0F, CubeDeformation.NONE), PartPose.ZERO);
        mouth.addOrReplaceChild("mouth_x_n", CubeListBuilder.create().texOffs(32, 21)
            .addBox(-5.0F, -36.0F, 0.0F, 2.0F, 2.0F, 8.0F, CubeDeformation.NONE), PartPose.ZERO);
        mouth.addOrReplaceChild("mouth_x_p", CubeListBuilder.create().texOffs(32, 21)
            .addBox(5.0F, -36.0F, 0.0F, 2.0F, 2.0F, 8.0F, CubeDeformation.NONE), PartPose.ZERO);

        // 16 根触手（element 6..21），严格保留 bbmodel 导出的姿态与旋转
        float[][] offsets = {
            {2.0F, -13.0F, 17.0F}, {5.0F, -13.0F, 17.0F}, {-4.0F, -12.0F, 16.0F}, {-7.0F, -12.0F, 14.0F},
            {-8.0F, -13.0F, 10.0F}, {-10.0F, -13.0F, 3.0F}, {-12.0F, -13.0F, -1.0F}, {-7.0F, -12.0F, -7.0F},
            {-1.0F, -12.0F, -8.0F}, {5.0F, -13.0F, -9.0F}, {12.0F, -15.0F, -11.0F}, {14.0F, -14.0F, 0.0F},
            {14.0F, -14.0F, 11.0F}, {10.0F, -13.0F, 15.0F}, {13.0F, -13.0F, 6.0F}, {13.0F, -14.0F, -6.0F}
        };
        CubeDeformation[] deformations = {
            CubeDeformation.NONE, CubeDeformation.NONE, CubeDeformation.NONE, CubeDeformation.NONE,
            CubeDeformation.NONE, CubeDeformation.NONE, CubeDeformation.NONE, CubeDeformation.NONE,
            CubeDeformation.NONE, CubeDeformation.NONE, new CubeDeformation(1.0F), CubeDeformation.NONE,
            CubeDeformation.NONE, CubeDeformation.NONE, CubeDeformation.NONE, new CubeDeformation(1.0F)
        };
        for (int i = 0; i < 16; i++) {
            bbMain.addOrReplaceChild("tentacle_" + i,
                CubeListBuilder.create().texOffs(0, 31)
                    .addBox(-2.0F, -22.0F, -1.0F, 3.0F, 22.0F, 3.0F, deformations[i]),
                PartPose.offsetAndRotation(offsets[i][0], offsets[i][1], offsets[i][2],
                    BASE_X[i], BASE_Y[i], BASE_Z[i]));
        }

        return LayerDefinition.create(meshdefinition, 64, 64);
    }

    @Override
    public void setupAnim(TulomeroRenderer.TulomeroRenderState state) {
        super.setupAnim(state);
        float age = state.ageInTicks;
        float strike = state.tentacleStrike;   // 0~1，0 表示未挥击
        int mask = state.strikeMask;           // 选中的 1~5 根触手位掩码
        float chew = state.chewOpen;           // 0~1 张嘴咀嚼
        float spray = state.inkSpray;          // 0~1 喷射墨汁

        // 平时触手随水流缓慢起伏；挥击时选中的触手高高扬起再狠狠砸下
        for (int i = 0; i < 16; i++) {
            ModelPart part = this.tentacles[i];
            float idle = Mth.sin(age * 0.075F + i * 0.62F) * 0.14F;
            float idleZ = Mth.cos(age * 0.06F + i * 0.85F) * 0.10F;
            float dx = idle;
            float dy = 0.0F;
            float dz = idleZ;
            if (strike > 0.0F && (mask & (1 << i)) != 0) {
                float lift;
                if (strike < 0.30F) {
                    lift = Mth.sin(strike / 0.30F * (float) Math.PI * 0.5F) * 1.15F;
                } else if (strike < 0.62F) {
                    float t = (strike - 0.30F) / 0.32F;
                    lift = (1.0F - 2.0F * t) * 1.15F;
                } else {
                    float t = (strike - 0.62F) / 0.38F;
                    lift = -Mth.sin(t * (float) Math.PI * 0.5F) * 0.42F * (1.0F - t);
                }
                dx += lift;
                dy += Mth.sin(strike * (float) Math.PI) * 0.22F * ((i & 1) == 0 ? 1.0F : -1.0F);
            }
            part.xRot = BASE_X[i] + dx;
            part.yRot = BASE_Y[i] + dy;
            part.zRot = BASE_Z[i] + dz;
        }

        // 头部随游动轻微起伏；喷墨时略微后仰蓄力
        float headBob = Mth.sin(age * 0.055F) * 0.035F;
        this.head.xRot = headBob - spray * 0.18F;
        this.head.yRot = Mth.sin(age * 0.035F) * 0.06F;

        // 口器：平时收拢，咀嚼时四瓣交替外扩，喷墨时全张露出黑色喷口
        float open = Math.max(chew, spray);
        this.mouth.xRot = -open * 0.20F;
        this.mouth.y = open * 1.4F;
        float pulse = chew > 0.0F ? (0.65F + 0.35F * Mth.sin(age * 0.65F)) : 1.0F;
        ModelPart core = this.mouth.getChild("mouth_core");
        ModelPart zP = this.mouth.getChild("mouth_z_p");
        ModelPart zN = this.mouth.getChild("mouth_z_n");
        ModelPart xN = this.mouth.getChild("mouth_x_n");
        ModelPart xP = this.mouth.getChild("mouth_x_p");
        core.y = open * 0.6F * pulse;
        zP.z = open * 1.8F * pulse;
        zN.z = -open * 1.8F * pulse;
        xN.x = -open * 1.8F * pulse;
        xP.x = open * 1.8F * pulse;
    }
}
