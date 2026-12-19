// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2026 Leafia)
package com.bufka.cursedexplosions.machines;

import java.util.List;

import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.bufka.cursedexplosions.CursedExplosions;
import com.bufka.cursedexplosions.CursedGuiHandler;
import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ITooltipProvider;
import com.hbm.tileentity.TileEntityProxyCombo;

import cpw.mods.fml.common.network.internal.FMLNetworkHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public class HPBoilerBlock extends BlockDummyable implements ITooltipProvider {

    public HPBoilerBlock(Material material) {
        super(material);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
        this.addStandardInfo(stack, player, list, ext);
    }

    @Override
    public int[] getDimensions() {
        return new int[] { 3, 0, 1, 1, 1, 1 };
    }

    @Override
    public int getOffset() {
        return 1;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        if (meta >= 12) return new HPBoilerTE();
        if (hasExtra(meta)) return new TileEntityProxyCombo().fluid();
        return null;
    }

    @Override
    protected void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
        super.fillSpace(world, x, y, z, dir, o);
        x = x + dir.offsetX * o;
        z = z + dir.offsetZ * o;
        ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
        this.makeExtra(world, x + rot.offsetX, y + 1, z + rot.offsetZ);
        this.makeExtra(world, x - rot.offsetX, y + 1, z - rot.offsetZ);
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
                CursedGuiHandler.GUI_HP_BOILER,
                world,
                pos[0],
                pos[1],
                pos[2]);
        }
        return true;
    }
}
