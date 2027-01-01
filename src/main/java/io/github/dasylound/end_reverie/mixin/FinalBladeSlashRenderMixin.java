package io.github.dasylound.end_reverie.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.FinalBladeEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 龙炎·终末赭霆裁世 右键「双手持剑、往前躬身、劈出一刀」客户端表现：
 * <ul>
 *   <li>挥砍窗口内左手临时借来主手的裁世之刃，形成双手持剑；</li>
 *   <li>主手沿前劈弧线前推、下压再收回，副手向胸前合拢配合。</li>
 * </ul>
 */
@Mixin(ItemInHandRenderer.class)
public abstract class FinalBladeSlashRenderMixin {

    @ModifyVariable(method = "renderItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack endReverie$twoHandedBlade(ItemStack stack, LivingEntity entity,
                                                ItemStack heldStack, ItemDisplayContext context,
                                                PoseStack poseStack, SubmitNodeCollector collector,
                                                int light) {
        if (entity != Minecraft.getInstance().player) return stack;
        if (context != ItemDisplayContext.FIRST_PERSON_LEFT_HAND
            && context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) return stack;
        if (FinalBladeEvents.clientSlashProgress() < 0.0F
            && FinalBladeEvents.clientCleaveProgress() < 0.0F) return stack;
        ItemStack main = entity.getMainHandItem();
        return main.is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get()) ? main : stack;
    }

    @Inject(method = "renderItem", at = @At("HEAD"))
    private void endReverie$forwardSlashPose(LivingEntity entity, ItemStack stack,
                                             ItemDisplayContext context, PoseStack poseStack,
                                             SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (entity != Minecraft.getInstance().player) return;
        boolean mainHand = context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
            || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        boolean offHand = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
            || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        if (!mainHand && !offHand) return;
        if (!entity.getMainHandItem().is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get())) return;

        float cleave = FinalBladeEvents.clientCleaveProgress();
        if (cleave >= 0.0F) {
            // 复活后左键：向前方大范围横斩，双手持剑、大幅前推下劈再回位
            float sweep = Mth.sin(cleave * (float) Math.PI);
            float yawArc = -0.85F + cleave * 1.7F;
            float chop = cleave < 0.25F
                ? -(cleave / 0.25F) * 0.55F
                : -0.55F + ((cleave - 0.25F) / 0.75F) * 1.35F;
            if (mainHand) {
                poseStack.translate(-0.14D * sweep, -0.12D * sweep, -0.55D * sweep);
                poseStack.mulPose(new Quaternionf().rotateY(yawArc));
                poseStack.mulPose(new Quaternionf().rotateX(chop));
                poseStack.mulPose(new Quaternionf().rotateZ(-0.42F * sweep));
            } else {
                poseStack.translate(-0.18D * sweep, -0.06D * sweep, -0.38D * sweep);
                poseStack.mulPose(new Quaternionf().rotateY(yawArc * 0.45F));
                poseStack.mulPose(new Quaternionf().rotateX(chop * 0.8F));
                poseStack.mulPose(new Quaternionf().rotateZ(0.36F * sweep));
            }
            return;
        }

        float p = FinalBladeEvents.clientSlashProgress();
        if (p < 0.0F) return;

        // 0..0.28 举刀蓄势，0.28..0.72 俯身前劈，0.72..1 回位
        float swing = Mth.sin(p * (float) Math.PI);
        float chop = p < 0.28F
            ? -(p / 0.28F) * 0.45F
            : -0.45F + ((p - 0.28F) / 0.72F) * 1.25F;
        if (mainHand) {
            poseStack.translate(0.0D, -0.06D * swing, -0.34D * swing);
            poseStack.mulPose(new Quaternionf().rotateX(chop));
            poseStack.mulPose(new Quaternionf().rotateZ(-0.22F * swing));
        } else {
            poseStack.translate(-0.12D * swing, -0.04D * swing, -0.26D * swing);
            poseStack.mulPose(new Quaternionf().rotateX(chop * 0.72F));
            poseStack.mulPose(new Quaternionf().rotateZ(0.28F * swing));
        }
    }
}
