package com.bufka.cursedexplosions;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.hbm.tileentity.IGUIProvider;

import cpw.mods.fml.common.network.IGuiHandler;

public class CursedGuiHandler implements IGuiHandler {

    public static final int GUI_HEATER_RTG = 0;
    public static final int GUI_HP_BOILER = 1;

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof IGUIProvider) {
            return ((IGUIProvider) te).provideContainer(id, player, world, x, y, z);
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof IGUIProvider) {
            return ((IGUIProvider) te).provideGUI(id, player, world, x, y, z);
        }
        return null;
    }
}
