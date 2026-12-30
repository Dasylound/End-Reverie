package io.github.dasylound.end_reverie;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;

import java.util.function.Consumer;

/**
 * 幕（mo）：深色半透明、高粘稠、重力较小的液体；流动幕不能生成幕源，桶舀不了。
 * 只有龙息瓶右键静止的幕能舀取一格。
 */
public abstract class MoFluid extends ForgeFlowingFluid {
    protected MoFluid(Properties properties) { super(properties); }

    private static Properties properties() {
        // 不设置 bucket：getBucket() 返回 Items.AIR，原版桶无法舀起
        return new ForgeFlowingFluid.Properties(
                () -> EndReverie.MO_FLUID_TYPE.get(),
                () -> EndReverie.MO_SOURCE.get(),
                () -> EndReverie.MO_FLOWING.get())
            .block(() -> EndReverie.MO_FLUID_BLOCK.get())
            .slopeFindDistance(2)
            .levelDecreasePerBlock(1)
            .tickRate(20)
            .explosionResistance(100.0F);
    }

    @Override public Item getBucket() { return Items.AIR; }

    public static class Source extends MoFluid {
        public Source() { super(properties()); }
        @Override public boolean isSource(FluidState state) { return true; }
        @Override public int getAmount(FluidState state) { return 8; }
    }

    public static class Flowing extends MoFluid {
        public Flowing() { super(properties()); }
        @Override
        protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }
        @Override public int getAmount(FluidState state) { return state.getValue(LEVEL); }
        @Override public boolean isSource(FluidState state) { return false; }
    }

    public static class Type extends FluidType {
        public Type() {
            super(FluidType.Properties.create()
                .descriptionId("fluid.end_reverie.mo")
                .density(1800)
                .viscosity(6000)
                .motionScale(0.25D)
                .canConvertToSource(false)
                .canSwim(true)
                .canDrown(true)
                .canExtinguish(false)
                .supportsBoating(false)
                .lightLevel(0));
        }

        @Override
        public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
            consumer.accept(new IClientFluidTypeExtensions() {
                @Override public Identifier getStillTexture() {
                    return Identifier.fromNamespaceAndPath("end_reverie", "block/mo_still");
                }
                @Override public Identifier getFlowingTexture() {
                    return Identifier.fromNamespaceAndPath("end_reverie", "block/mo_flow");
                }
                @Override public int getTintColor() { return 0xFFFFFFFF; }
            });
        }
    }
}
