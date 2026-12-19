// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2026 Leafia, movblock)
package com.bufka.cursedexplosions.machines;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.hbm.items.machine.ItemRTGPellet;

public class HeaterRTGContainer extends Container {

    private static final int[] MACHINE_POSITIONS = { 26, 22, 44, 22, 62, 22, 80, 22, 98, 22, 26, 40, 44, 40, 62, 40, 80,
        40, 98, 40, 26, 58, 44, 58, 62, 58, 80, 58, 98, 58, 4, 40 };

    private final HeaterRTGTE machine;

    public HeaterRTGContainer(InventoryPlayer player, HeaterRTGTE machine) {
        this.machine = machine;
        for (int i = 0; i < 16; i++) {
            this.addSlotToContainer(new Slot(machine, i, MACHINE_POSITIONS[i * 2], MACHINE_POSITIONS[i * 2 + 1]) {

                @Override
                public boolean isItemValid(ItemStack stack) {
                    return stack != null && stack.getItem() instanceof ItemRTGPellet;
                }
            });
        }
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 9; j++) {
                this.addSlotToContainer(new Slot(player, j + i * 9 + 9, 8 + j * 18, 94 + i * 18));
            }
        }
        for (int i = 0; i < 9; i++) {
            this.addSlotToContainer(new Slot(player, i, 8 + i * 18, 152));
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack copy = null;
        Slot slot = (Slot) this.inventorySlots.get(index);
        if (slot != null && slot.getHasStack()) {
            ItemStack stack = slot.getStack();
            copy = stack.copy();
            if (index < 16) {
                if (!this.mergeItemStack(stack, 16, this.inventorySlots.size(), true)) {
                    return null;
                }
            } else if (stack.getItem() instanceof ItemRTGPellet) {
                if (!this.mergeItemStack(stack, 0, 16, false)) {
                    return null;
                }
            } else {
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
        return machine.isUseableByPlayer(player);
    }
}
