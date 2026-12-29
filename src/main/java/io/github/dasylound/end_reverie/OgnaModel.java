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
 * 海龙欧格娜·古希法路莎：烘焙自桌面「model 欧格娜·古希法路莎.bbmodel」（65 cube、128×128 UV，
 * 使用内嵌最终贴图 texture4）。Blockbench (X右,Y上,Z前) 按 (x,y,z)->(-x,-y,z) 转换到
 * Minecraft 实体模型坐标系，bb_main 整体 withScale(4.0F) 实现 4 倍体积，并绕 Y 轴旋转 +90°
 * 让头部（局部 +X，约 33 格高、12 格前）对准实体正前方 -Z；平移补偿使模型底部贴脚底。
 *
 * 按用户指定的运动分组：
 * - head_neck：上颚、下颚鳞列（c_35/36/37 一体）、角、颈及该段鬃毛（38 cube），绕身体弧底枢轴俯首；
 * - tail_body：腹部、尾部及该段鬃毛（26 cube），绕同一枢轴抬尾拍下；
 * - jaw：下颚口腔板 c_28（1 cube），绕自身 Blockbench origin 开合，常态闭嘴、攻击时张至 Blockbench 截图姿态。
 * 三组共享枢轴 PIVOT，保证摆动时躯干不断裂；全部 cube 的 Blockbench inflate 以 CubeDeformation 精确还原。
 */
@OnlyIn(Dist.CLIENT)
public class OgnaModel extends EntityModel<OgnaRenderer.OgnaRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "ogna"), "main");

    private static final float PIVOT_X = -45.0F;
    private static final float PIVOT_Y = -25.0F;
    private static final float PIVOT_Z = 3.0F;
    /**
     * 正面加粗系数：bb_main 的局部 Z 轴在绕 Y 旋转 +90° 后对应实体左右方向，
     * 这里只放大 Z 轴缩放，让躯体/头部左右变宽，不再显得扁平。
     * 所有立方体与枢轴都以 bb_main 局部 z = PIVOT_Z 为对称面，因此整体绕该平面等比加宽。
     */
    private static final float WIDTH_SCALE = 1.4F;
    /** 常态闭嘴角度（下颚板贴合上颚下沿）；攻击时归零即还原 Blockbench 的张嘴姿态 */
    private static final float JAW_CLOSED = -0.6981F;
    /** 待机游动频率与幅度：与 {@link OgnaEntity#currentHeadRot()} 共用，保证服务端嘴部锚点与客户端动画同步 */
    public static final float IDLE_FREQ = 0.035F;
    public static final float IDLE_HEAD_AMP = 0.18F;
    public static final float IDLE_TAIL_AMP = 0.22F;

    private final ModelPart root;
    private final ModelPart headNeck;
    private final ModelPart tailBody;
    private final ModelPart jaw;

    public OgnaModel(ModelPart root) {
        super(root);
        this.root = root;
        ModelPart main = root.getChild("bb_main");
        this.headNeck = main.getChild("head_neck");
        this.tailBody = main.getChild("tail_body");
        this.jaw = this.headNeck.getChild("jaw");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition part = mesh.getRoot();
        // 4 倍放大 + 居中 + 贴脚底（见类注释）；偏移补偿保持与旧版整体位置一致。
        // 模型在 Blockbench 里是沿 X 轴摆放（头在 -X），直接导入会侧身 90°；这里绕 Y 轴旋转 +90°，
        // 让头（局部 +X）指向实体正前方（-Z），与 yaw / 移动方向一致。
        // 加宽后局部 z = PIVOT_Z 平面在旋转后沿实体 X 方向偏移 PIVOT_Z*4*(WIDTH_SCALE-1)，
        // 预先从 bb_main 的 X 平移里扣掉，保证加宽前后模型的左右中心线不变。
        float widenShiftX = PIVOT_Z * 4.0F * (WIDTH_SCALE - 1.0F);
        PartDefinition bbMain = part.addOrReplaceChild("bb_main", CubeListBuilder.create(),
            new PartPose(-27.9375F - widenShiftX, -22.1875F, 2.0625F, 0.0F, 1.5708F, 0.0F,
                4.0F, 4.0F, 4.0F * WIDTH_SCALE));
        PartDefinition headNeck = bbMain.addOrReplaceChild("head_neck", CubeListBuilder.create(),
            PartPose.offset(PIVOT_X, PIVOT_Y, PIVOT_Z));
        PartDefinition tailBody = bbMain.addOrReplaceChild("tail_body", CubeListBuilder.create(),
            PartPose.offset(PIVOT_X, PIVOT_Y, PIVOT_Z));
        PartDefinition jaw = headNeck.addOrReplaceChild("jaw", CubeListBuilder.create(),
            PartPose.offset(83.0F, -93.0F, 0.0F));

        headNeck.addOrReplaceChild("c_00", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(44.0F, -70.0F, -3.0F, 0.0F, 0.0F, -0.5236F));
        headNeck.addOrReplaceChild("c_01", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(36.0F, -79.0F, -3.0F, 0.0F, 0.0F, 0.0436F));
        headNeck.addOrReplaceChild("c_02", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(-1.0F)),
        PartPose.offsetAndRotation(32.0F, -88.0F, -3.0F, 0.0F, 0.0F, 0.7854F));
        headNeck.addOrReplaceChild("c_03", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(56.0F, -61.0F, -3.0F, 0.0F, 0.0F, -0.8727F));
        headNeck.addOrReplaceChild("c_04", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(67.0F, -52.0F, -3.0F, 0.0F, 0.0F, -0.9599F));
        headNeck.addOrReplaceChild("c_05", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(77.0F, -38.0F, -3.0F, 0.0F, 0.0F, -0.6545F));
        headNeck.addOrReplaceChild("c_06", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(1.0F)),
        PartPose.offsetAndRotation(78.0F, -22.0F, -3.0F, 0.0F, 0.0F, -0.1745F));
        headNeck.addOrReplaceChild("c_07", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(-1.0F)),
        PartPose.offsetAndRotation(41.0F, -97.0F, -3.0F, 0.0F, 0.0F, 1.1345F));
        headNeck.addOrReplaceChild("c_08", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(1.0F)),
        PartPose.offsetAndRotation(72.0F, -4.0F, -3.0F, 0.0F, 0.0F, 0.3054F));
        headNeck.addOrReplaceChild("c_09", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(2.0F)),
        PartPose.offsetAndRotation(57.0F, 9.0F, -3.0F, 0.0F, 0.0F, 0.829F));
        headNeck.addOrReplaceChild("c_10", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(-1.0F)),
        PartPose.offsetAndRotation(53.0F, -104.0F, -3.0F, 0.0F, 0.0F, 1.4399F));
        headNeck.addOrReplaceChild("c_11", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(3.0F)),
        PartPose.offsetAndRotation(37.0F, 16.0F, -3.0F, 0.0F, 0.0F, 1.1781F));
        headNeck.addOrReplaceChild("c_12", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(2.0F)),
        PartPose.offsetAndRotation(15.0F, 19.0F, -3.0F, 0.0F, 0.0F, 1.4399F));
        headNeck.addOrReplaceChild("c_13", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(2.0F)),
        PartPose.offsetAndRotation(-7.0F, 18.0F, -3.0F, 0.0F, 0.0F, 1.6144F));
        tailBody.addOrReplaceChild("c_14", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(1.0F)),
        PartPose.offsetAndRotation(-26.0F, 12.0F, -3.0F, 0.0F, 0.0F, 1.9199F));
        tailBody.addOrReplaceChild("c_15", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(-39.0F, 0.0F, -3.0F, 0.0F, 0.0F, 2.3562F));
        tailBody.addOrReplaceChild("c_16", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(-46.0F, -14.0F, -3.0F, 0.0F, 0.0F, 2.618F));
        tailBody.addOrReplaceChild("c_17", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(-1.0F)),
        PartPose.offsetAndRotation(-52.0F, -30.0F, -3.0F, 0.0F, 0.0F, 2.7925F));
        tailBody.addOrReplaceChild("c_18", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(-1.0F)),
        PartPose.offsetAndRotation(-63.0F, -37.0F, -3.0F, 0.0F, 0.0F, 2.3562F));
        tailBody.addOrReplaceChild("c_19", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(-2.0F)),
        PartPose.offsetAndRotation(-75.0F, -41.0F, -3.0F, 0.0F, 0.0F, 1.9635F));
        tailBody.addOrReplaceChild("c_20", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(-2.0F)),
        PartPose.offsetAndRotation(-85.0F, -38.0F, -3.0F, 0.0F, 0.0F, 1.5708F));
        tailBody.addOrReplaceChild("c_21", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(-2.0F)),
        PartPose.offsetAndRotation(-93.0F, -34.0F, -3.0F, 0.0F, 0.0F, 1.2217F));
        tailBody.addOrReplaceChild("c_22", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(-3.0F)),
        PartPose.offsetAndRotation(-104.0F, -28.0F, -3.0F, 0.0F, 0.0F, 1.0472F));
        tailBody.addOrReplaceChild("c_23", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(-3.0F)),
        PartPose.offsetAndRotation(-116.0F, -25.0F, -3.0F, 0.0F, 0.0F, 1.2654F));
        tailBody.addOrReplaceChild("c_24", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-11.0F, -18.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(-4.0F)),
        PartPose.offsetAndRotation(-128.0F, -27.0F, -3.0F, 0.0F, 0.0F, 1.7017F));
        tailBody.addOrReplaceChild("c_25", CubeListBuilder.create()
        .texOffs(0, 65).addBox(-9.0F, -12.0F, -1.0F, 10.0F, 12.0F, 8.0F, new CubeDeformation(-4.0F)),
        PartPose.offsetAndRotation(-132.0F, -28.0F, -3.0F, 0.0F, 0.0F, 1.7017F));
        headNeck.addOrReplaceChild("c_26", CubeListBuilder.create()
        .texOffs(56, 51).addBox(-13.0F, -17.0F, -1.0F, 12.0F, 18.0F, 8.0F, new CubeDeformation(-1.0F)),
        PartPose.offsetAndRotation(64.0F, -106.0F, -3.0F, 0.0F, 0.0F, 1.9199F));
        headNeck.addOrReplaceChild("c_27", CubeListBuilder.create()
        .texOffs(0, 0).addBox(5.0F, -141.0F, -3.0F, 28.0F, 10.0F, 12.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, 25.0F, -3.0F, 0.0F, 0.0F, 0.2182F));
        jaw.addOrReplaceChild("c_28", CubeListBuilder.create()
        .texOffs(0, 22).addBox(-6.7831F, 5.2672F, -6.0F, 26.0F, 3.0F, 12.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -3.1416F, 0.0F, 0.8727F));
        headNeck.addOrReplaceChild("c_29", CubeListBuilder.create()
        .texOffs(68, 77).addBox(-2.0F, -14.0F, -2.0F, 4.0F, 18.0F, 4.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(81.0F, -114.0F, 4.0F, 0.0F, 0.0F, -0.9599F));
        headNeck.addOrReplaceChild("c_30", CubeListBuilder.create()
        .texOffs(68, 77).addBox(-2.0F, -14.0F, -10.0F, 4.0F, 18.0F, 4.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(81.0F, -114.0F, 4.0F, 0.0F, 0.0F, -0.9599F));
        headNeck.addOrReplaceChild("c_31", CubeListBuilder.create()
        .texOffs(84, 77).addBox(-19.8449F, -11.8511F, -2.0F, 4.0F, 10.0F, 4.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(88.0F, -126.0F, -4.0F, 0.0F, 0.0F, -0.3927F));
        headNeck.addOrReplaceChild("c_32", CubeListBuilder.create()
        .texOffs(84, 77).addBox(-19.8449F, -11.8511F, 6.0F, 4.0F, 10.0F, 4.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(88.0F, -126.0F, -4.0F, 0.0F, 0.0F, -0.3927F));
        headNeck.addOrReplaceChild("c_33", CubeListBuilder.create()
        .texOffs(80, 0).addBox(-8.3401F, -2.1975F, -2.0F, 4.0F, 11.0F, 4.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(63.0F, -138.0F, 4.0F, 0.0F, 0.0F, -1.309F));
        headNeck.addOrReplaceChild("c_34", CubeListBuilder.create()
        .texOffs(80, 0).addBox(-8.3401F, -2.1975F, -10.0F, 4.0F, 11.0F, 4.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(63.0F, -138.0F, 4.0F, 0.0F, 0.0F, -1.309F));
        headNeck.addOrReplaceChild("c_35", CubeListBuilder.create()
        .texOffs(0, 37).addBox(-18.0F, 2.0F, -1.0F, 30.0F, 12.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(85.0F, -123.0F, 0.0F, 0.0F, 0.0F, 0.1745F));
        headNeck.addOrReplaceChild("c_36", CubeListBuilder.create()
        .texOffs(0, 37).addBox(3.0F, -10.0F, -1.0F, 30.0F, 12.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -0.3927F));
        headNeck.addOrReplaceChild("c_37", CubeListBuilder.create()
        .texOffs(0, 37).addBox(-25.0F, -15.0F, -1.0F, 30.0F, 12.0F, 2.0F, new CubeDeformation(2.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -0.6109F));
        headNeck.addOrReplaceChild("c_38", CubeListBuilder.create()
        .texOffs(64, 37).addBox(-30.0F, -29.0F, -1.0F, 16.0F, 12.0F, 2.0F, new CubeDeformation(4.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -1.2654F));
        headNeck.addOrReplaceChild("c_39", CubeListBuilder.create()
        .texOffs(0, 51).addBox(12.0F, 30.0F, -1.0F, 26.0F, 12.0F, 2.0F, new CubeDeformation(3.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, 1.2654F));
        headNeck.addOrReplaceChild("c_40", CubeListBuilder.create()
        .texOffs(0, 51).addBox(15.0F, 41.0F, -1.0F, 26.0F, 12.0F, 2.0F, new CubeDeformation(1.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, 0.7418F));
        headNeck.addOrReplaceChild("c_41", CubeListBuilder.create()
        .texOffs(0, 51).addBox(43.0F, 36.0F, -1.0F, 26.0F, 12.0F, 2.0F, new CubeDeformation(1.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, 0.829F));
        headNeck.addOrReplaceChild("c_42", CubeListBuilder.create()
        .texOffs(76, 22).addBox(65.0F, 37.0F, -1.0F, 14.0F, 12.0F, 2.0F, new CubeDeformation(1.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, 0.8727F));
        headNeck.addOrReplaceChild("c_43", CubeListBuilder.create()
        .texOffs(76, 22).addBox(59.0F, -67.0F, -1.0F, 14.0F, 12.0F, 2.0F, new CubeDeformation(1.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, 2.1817F));
        headNeck.addOrReplaceChild("c_44", CubeListBuilder.create()
        .texOffs(0, 51).addBox(-48.0F, 86.0F, -1.0F, 26.0F, 12.0F, 2.0F, new CubeDeformation(1.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -0.3491F));
        headNeck.addOrReplaceChild("c_45", CubeListBuilder.create()
        .texOffs(0, 51).addBox(-56.0F, 96.0F, -1.0F, 26.0F, 12.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -0.1745F));
        tailBody.addOrReplaceChild("c_46", CubeListBuilder.create()
        .texOffs(0, 51).addBox(-52.0F, 106.0F, -1.0F, 26.0F, 12.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, 0.0873F));
        tailBody.addOrReplaceChild("c_47", CubeListBuilder.create()
        .texOffs(76, 22).addBox(15.0F, -128.0F, -1.0F, 14.0F, 12.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -2.7489F));
        tailBody.addOrReplaceChild("c_48", CubeListBuilder.create()
        .texOffs(76, 22).addBox(-37.0F, -126.0F, -1.0F, 14.0F, 12.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -2.2253F));
        tailBody.addOrReplaceChild("c_49", CubeListBuilder.create()
        .texOffs(36, 77).addBox(-34.0F, -118.0F, -1.0F, 14.0F, 6.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -2.138F));
        tailBody.addOrReplaceChild("c_50", CubeListBuilder.create()
        .texOffs(36, 77).addBox(5.0F, -118.0F, -2.0F, 14.0F, 6.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -2.3562F));
        tailBody.addOrReplaceChild("c_51", CubeListBuilder.create()
        .texOffs(36, 77).addBox(52.0F, -107.0F, -2.0F, 14.0F, 6.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -2.6616F));
        tailBody.addOrReplaceChild("c_52", CubeListBuilder.create()
        .texOffs(36, 77).addBox(87.0F, -90.0F, -2.0F, 14.0F, 6.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -2.8798F));
        tailBody.addOrReplaceChild("c_53", CubeListBuilder.create()
        .texOffs(36, 77).addBox(131.0F, -28.0F, -1.0F, 14.0F, 6.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, 2.8798F));
        tailBody.addOrReplaceChild("c_54", CubeListBuilder.create()
        .texOffs(36, 77).addBox(147.0F, 4.0F, -1.0F, 14.0F, 6.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, 2.6616F));
        tailBody.addOrReplaceChild("c_55", CubeListBuilder.create()
        .texOffs(36, 77).addBox(160.0F, 4.0F, -1.0F, 14.0F, 6.0F, 2.0F, new CubeDeformation(-1.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, 2.6616F));
        tailBody.addOrReplaceChild("c_56", CubeListBuilder.create()
        .texOffs(0, 85).addBox(172.0F, 4.0F, -1.0F, 7.0F, 6.0F, 2.0F, new CubeDeformation(-1.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, 2.6616F));
        tailBody.addOrReplaceChild("c_57", CubeListBuilder.create()
        .texOffs(0, 85).addBox(152.0F, -93.0F, -1.0F, 7.0F, 6.0F, 2.0F, new CubeDeformation(-1.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -3.0543F));
        tailBody.addOrReplaceChild("c_58", CubeListBuilder.create()
        .texOffs(0, 85).addBox(155.0F, -94.0F, -1.0F, 7.0F, 6.0F, 2.0F, new CubeDeformation(-1.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -3.0543F));
        tailBody.addOrReplaceChild("c_59", CubeListBuilder.create()
        .texOffs(18, 85).addBox(160.0F, -94.0F, -1.0F, 6.0F, 6.0F, 2.0F, new CubeDeformation(-1.0F)),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -3.0543F));
        headNeck.addOrReplaceChild("c_60", CubeListBuilder.create()
        .texOffs(36, 77).addBox(-6.0F, 10.0F, -1.0F, 14.0F, 6.0F, 2.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(45.0F, -109.0F, 0.0F, 0.0F, 0.0F, -2.8362F));
        headNeck.addOrReplaceChild("c_61", CubeListBuilder.create()
        .texOffs(37, 66).addBox(-3.0F, -10.0F, -1.0F, 6.0F, 9.0F, 1.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(40.0F, -125.0F, 0.0F, 0.0F, 0.0F, -0.3054F));
        headNeck.addOrReplaceChild("c_62", CubeListBuilder.create()
        .texOffs(37, 66).addBox(-0.9545F, 7.7045F, -1.0F, 6.0F, 9.0F, 1.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(2.0F, -119.0F, 0.0F, 0.0F, 0.0F, -0.8727F));
        headNeck.addOrReplaceChild("c_63", CubeListBuilder.create()
        .texOffs(37, 66).addBox(-31.9545F, 7.7045F, -1.0F, 6.0F, 9.0F, 1.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(2.0F, -119.0F, 0.0F, 0.0F, 0.0F, -1.1781F));
        headNeck.addOrReplaceChild("c_64", CubeListBuilder.create()
        .texOffs(37, 66).addBox(-44.9545F, -31.2955F, -1.0F, 6.0F, 9.0F, 1.0F, CubeDeformation.NONE),
        PartPose.offsetAndRotation(2.0F, -119.0F, 0.0F, 0.0F, 0.0F, -2.2253F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(OgnaRenderer.OgnaRenderState state) {
        float phase = state.animTick;
        // 常态：头颈与尾段反相起伏并轻微左右摆尾，仿佛在海中游弋
        float idleHead = Mth.sin(phase * IDLE_FREQ) * IDLE_HEAD_AMP;
        float idleTail = Mth.sin(phase * IDLE_FREQ + 1.1F) * IDLE_TAIL_AMP;
        float headRot = idleHead;
        float tailRot = idleTail;
        float bodyYaw = Mth.sin(phase * IDLE_FREQ * 0.5F) * 0.10F;
        float jawRot = JAW_CLOSED; // 常态闭嘴

        switch (state.attackState) {
            case 1 -> { // 张嘴撕咬：下颚张开至 Blockbench 截图姿态，头颈下俯咬向目标再闭嘴
                float t = Mth.clamp(phase / 34.0F, 0.0F, 1.0F);
                float bite = t < 0.42F ? Mth.sin(t / 0.42F * (float) Math.PI * 0.5F)
                    : Math.max(0.0F, 1.0F - (t - 0.42F) / 0.58F);
                // zRot 正角使头颈下俯、嘴部降低并前伸，与 OgnaEntity.currentHeadRot / mouthPos 一致
                headRot += bite * 0.75F;
                tailRot += bite * 0.10F;
                jawRot = JAW_CLOSED * (1.0F - bite);
            }
            case 2 -> { // 转身抬尾拍下：整体转身 + 腹尾组高举再猛拍
                float t = Mth.clamp(phase / 38.0F, 0.0F, 1.0F);
                bodyYaw = Mth.sin(t * (float) Math.PI) * 0.45F;
                float lift = t < 0.55F ? Mth.sin(t / 0.55F * (float) Math.PI * 0.5F)
                    : 1.0F - (t - 0.55F) / 0.45F;
                tailRot += lift * 0.95F;
                headRot -= lift * 0.15F;
            }
            case 3 -> { // 蓄力吐出毒水炮：张嘴凝聚，头颈昂起
                float t = Mth.clamp(phase / 46.0F, 0.0F, 1.0F);
                float charge = Mth.sin(t * (float) Math.PI * 0.5F);
                headRot += charge * 0.30F;
                jawRot = JAW_CLOSED * (1.0F - charge);
            }
            case 4 -> { // 掀起巨浪：昂首长嚎，张嘴
                float t = Mth.clamp(phase / 60.0F, 0.0F, 1.0F);
                float roar = Mth.sin(t * (float) Math.PI);
                headRot += roar * 0.48F;
                tailRot -= roar * 0.20F;
                jawRot = JAW_CLOSED * (1.0F - roar);
            }
            default -> {}
        }

        this.tailBody.yRot = bodyYaw;
        this.headNeck.zRot = headRot;
        this.tailBody.zRot = tailRot;
        this.jaw.zRot = jawRot;
    }

}
