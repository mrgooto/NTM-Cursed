// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2026 Leafia, movblock)
package com.bufka.cursedexplosions.machines;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.util.ForgeDirection;

import com.bufka.cursedexplosions.CursedExplosions;
import com.bufka.cursedexplosions.CursedGuiHandler;
import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.blocks.ITooltipProvider;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.common.network.internal.FMLNetworkHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public class HeaterRTGBlock extends BlockDummyable implements ITooltipProvider, ILookOverlay {

    private static final ForgeDirection[] PORTS = { ForgeDirection.EAST, ForgeDirection.WEST, ForgeDirection.SOUTH,
        ForgeDirection.NORTH, ForgeDirection.UP };

    public HeaterRTGBlock(Material material) {
        super(material);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        if (meta >= 12) return new HeaterRTGTE();
        if (hasExtra(meta) && meta - extra > 1) return new TileEntityProxyCombo().inventory();
        if (hasExtra(meta)) return new TileEntityProxyCombo().heatSource();
        return null;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player.isSneaking()) {
            return false;
        }
        if (!world.isRemote) {
            int[] pos = this.findCore(world, x, y, z);
            if (pos == null) return false;
            FMLNetworkHandler.openGui(
                player,
                CursedExplosions.instance,
                CursedGuiHandler.GUI_HEATER_RTG,
                world,
                pos[0],
                pos[1],
                pos[2]);
        }
        return true;
    }

    @Override
    public int[] getDimensions() {
        return new int[] { 1, 0, 1, 1, 1, 1 };
    }

    @Override
    public int getOffset() {
        return 1;
    }

    @Override
    protected void fillSpace(World world, int x, int y, int z, ForgeDirection direction, int distance) {
        super.fillSpace(world, x, y, z, direction, distance);
        int coreX = x + direction.offsetX * distance;
        int coreZ = z + direction.offsetZ * distance;
        for (ForgeDirection face : PORTS) {
            makeExtra(world, coreX + face.offsetX, y + face.offsetY, coreZ + face.offsetZ);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
        this.addStandardInfo(stack, player, list, ext);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void printHook(RenderGameOverlayEvent.Pre event, World world, int x, int y, int z) {
        int[] core = findCore(world, x, y, z);
        if (core == null) return;
        TileEntity te = world.getTileEntity(core[0], core[1], core[2]);
        if (!(te instanceof HeaterRTGTE)) return;
        HeaterRTGTE heater = (HeaterRTGTE) te;
        List<String> lines = new ArrayList<String>(2);
        lines.add(String.format("%,d", heater.heatEnergy) + " TU");
        lines.add("§c<- §r" + String.format("%,d", heater.heatGen) + " TU/t");
        ILookOverlay
            .printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0xFFFF00, 0x404000, lines);
    }
}
