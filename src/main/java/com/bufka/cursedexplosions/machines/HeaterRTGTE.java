// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2026 Leafia, movblock)
package com.bufka.cursedexplosions.machines;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import com.hbm.items.machine.ItemRTGPellet;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.util.RTGUtil;

import api.hbm.tile.IHeatSource;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;

public class HeaterRTGTE extends TileEntityMachineBase implements IHeatSource, IGUIProvider {

    public static final int[] RTG_SLOTS = { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15 };
    public static final int maxHeatEnergy = 750_000;

    public int heatGen;
    public int heatEnergy;
    private AxisAlignedBB bb;

    public HeaterRTGTE() {
        super(16);
    }

    @Override
    public void updateEntity() {
        if (worldObj.isRemote) return;
        heatEnergy = (int) (heatEnergy * 0.999D);
        tryPullHeat();
        heatGen = 10 * RTGUtil.updateRTGs(slots, RTG_SLOTS);
        heatEnergy = Math.min(maxHeatEnergy, heatEnergy + heatGen);
        networkPackNT(25);
    }

    protected void tryPullHeat() {
        TileEntity te = worldObj.getTileEntity(xCoord, yCoord - 1, zCoord);
        if (te instanceof IHeatSource) {
            IHeatSource source = (IHeatSource) te;
            int available = source.getHeatStored();
            heatEnergy = (int) (heatEnergy + available * 0.85D);
            source.useUpHeat(available);
        }
    }

    @Override
    public int getHeatStored() {
        return heatEnergy;
    }

    @Override
    public void useUpHeat(int heat) {
        heatEnergy = Math.max(0, heatEnergy - heat);
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack itemStack) {
        return itemStack != null && itemStack.getItem() instanceof ItemRTGPellet;
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack itemStack, int side) {
        return slot >= 0 && slot < slots.length && itemStack != null && !(itemStack.getItem() instanceof ItemRTGPellet);
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return RTG_SLOTS;
    }

    @Override
    public String getName() {
        return "container.heaterRadioThermal";
    }

    @Override
    public void serialize(ByteBuf buf) {
        super.serialize(buf);
        buf.writeInt(heatGen);
        buf.writeInt(heatEnergy);
    }

    @Override
    public void deserialize(ByteBuf buf) {
        super.deserialize(buf);
        heatGen = buf.readInt();
        heatEnergy = buf.readInt();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        heatEnergy = tag.getInteger("heatEnergy");
        heatGen = tag.getInteger("heatGen");
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("heatEnergy", heatEnergy);
        tag.setInteger("heatGen", heatGen);
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        if (bb == null) {
            bb = AxisAlignedBB.getBoundingBox(xCoord - 1, yCoord, zCoord - 1, xCoord + 2, yCoord + 2, zCoord + 2);
        }
        return bb;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public double getMaxRenderDistanceSquared() {
        return 65536.0D;
    }

    @Override
    public Container provideContainer(int id, EntityPlayer player, World world, int x, int y, int z) {
        return new HeaterRTGContainer(player.inventory, this);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Object provideGUI(int id, EntityPlayer player, World world, int x, int y, int z) {
        return new HeaterRTGUI(player.inventory, this);
    }

    public boolean hasHeatGen() {
        return heatGen > 0;
    }

    public boolean hasHeat() {
        return heatEnergy > 0;
    }

    public int getHeatGenScaled(int scale) {
        return heatGen <= 0 ? 0 : (int) Math.min(scale, (Math.log(heatGen) * scale / Math.log(90000.0D)));
    }

    public int getHeatScaled(int scale) {
        return (int) Math.min(scale, ((long) heatEnergy * scale) / maxHeatEnergy);
    }
}
