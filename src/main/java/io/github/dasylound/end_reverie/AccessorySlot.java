package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.item.AccessoryItem;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 背包界面里的饰品槽：只接受对应类别的饰品，最多 1 件；空槽时显示该类别的提示图标。 */
public class AccessorySlot extends Slot {

    public static final Identifier NECKLACE_HINT =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "container/slot/necklace");

    private final AccessoryType type;

    public AccessorySlot(Container container, int slot, int x, int y, AccessoryType type) {
        super(container, slot, x, y);
        this.type = type;
        if (type == AccessoryType.NECKLACE) {
            this.setBackground(NECKLACE_HINT);
        }
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return stack.getItem() instanceof AccessoryItem accessory && accessory.getAccessoryType() == this.type;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }
}
