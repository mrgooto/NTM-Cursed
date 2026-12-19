// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2026 Leafia)
package com.bufka.cursedexplosions.machines;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.hbm.items.machine.IItemFluidIdentifier;

public class HPBoilerContainer extends Container {

    private final HPBoilerTE entity;

    public HPBoilerContainer(InventoryPlayer invPlayer, HPBoilerTE entity) {
        this.entity = entity;
        this.addSlotToContainer(new Slot(entity, 0, 26, 17));
        this.addSlotToContainer(new Slot(entity, 1, 26, 53));
        this.addSlotToContainer(new Slot(entity, 2, 134, 17));
        this.addSlotToContainer(new Slot(entity, 3, 134, 53));
        this.addSlotToContainer(new Slot(entity, 4, 71, 53) {

            @Override
            public boolean isItemValid(ItemStack stack) {
                return stack != null && stack.getItem() instanceof IItemFluidIdentifier;
            }
        });

        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 9; j++) {
                this.addSlotToContainer(new Slot(invPlayer, j + i * 9 + 9, 8 + j * 18, 103 + i * 18));
            }
        }
        for (int i = 0; i < 9; i++) {
            this.addSlotToContainer(new Slot(invPlayer, i, 8 + i * 18, 161));
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack copy = null;
        Slot slot = (Slot) this.inventorySlots.get(index);
        if (slot != null && slot.getHasStack()) {
            ItemStack stack = slot.getStack();
            copy = stack.copy();
            if (index < 5) {
                if (!this.mergeItemStack(stack, 5, this.inventorySlots.size(), true)) {
                    return null;
                }
            } else if (stack.getItem() instanceof IItemFluidIdentifier) {
                if (!this.mergeItemStack(stack, 4, 5, false)) {
                    return null;
                }
            } else if (!this.mergeItemStack(stack, 0, 4, false)) {
                return null;
            }

            if (stack.stackSize == 0) {
                slot.putStack(null);
            } else {
                slot.onSlotChanged();
            }
        }
        return copy;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return entity.isUseableByPlayer(player);
    }
}
