// SPDX-License-Identifier: LGPL-3.0-only
package com.bufka.cursedexplosions;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;

import com.bufka.cursedexplosions.blocks.CursedBlocks;
import com.bufka.cursedexplosions.explosion.CursedEntityBalefire;
import com.bufka.cursedexplosions.explosion.CursedFalloutInit;
import com.bufka.cursedexplosions.machines.HPBoilerBlock;
import com.bufka.cursedexplosions.machines.HPBoilerTE;
import com.bufka.cursedexplosions.machines.HeaterRTGBlock;
import com.bufka.cursedexplosions.machines.HeaterRTGTE;
import com.bufka.cursedexplosions.network.PacketHPBoilerCompression;
import com.bufka.cursedexplosions.torex.CursedTorex;
import com.hbm.items.block.ItemBlockBase;
import com.hbm.main.MainRegistry;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.Mod.EventHandler;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;

@Mod(
    modid = CursedExplosions.MODID,
    name = CursedExplosions.NAME,
    version = CursedExplosions.VERSION,
    dependencies = "required-after:hbm@[1.0.27,)")
public class CursedExplosions {

    public static SimpleNetworkWrapper network;
    public static Block heaterRTG;
    public static Block hpBoiler;

    public static final String MODID = "cursedexplosions";
    public static final String NAME = "NTM Cursed Explosions";
    public static final String VERSION = "1.0.0";

    @SidedProxy(
        clientSide = "com.bufka.cursedexplosions.ClientProxy",
        serverSide = "com.bufka.cursedexplosions.CommonProxy")
    public static CommonProxy proxy;

    @Mod.Instance(MODID)
    public static CursedExplosions instance;

    @EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        CursedBlocks.init();
        EntityRegistry.registerModEntity(CursedEntityBalefire.class, "cursed_balefire", 1, this, 256, 20, false);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS
            .register(new com.bufka.cursedexplosions.explosion.BalefireCraterFixHandler());
        network = NetworkRegistry.INSTANCE.newSimpleChannel(MODID);
        network
            .registerMessage(PacketHPBoilerCompression.Handler.class, PacketHPBoilerCompression.class, 0, Side.SERVER);
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new CursedGuiHandler());

        heaterRTG = new HeaterRTGBlock(Material.iron).setBlockName("heater_rt")
            .setHardness(5.0F)
            .setResistance(10.0F)
            .setCreativeTab(MainRegistry.machineTab)
            .setBlockTextureName("hbm:block_steel");
        GameRegistry.registerBlock(heaterRTG, ItemBlockBase.class, "heater_rt");
        GameRegistry.registerTileEntity(HeaterRTGTE.class, "cursed_heater_rt");

        hpBoiler = new HPBoilerBlock(Material.iron).setBlockName("hp_boiler")
            .setHardness(5.0F)
            .setResistance(10.0F)
            .setCreativeTab(MainRegistry.machineTab)
            .setBlockTextureName("hbm:block_steel");
        GameRegistry.registerBlock(hpBoiler, ItemBlockBase.class, "hp_boiler");
        GameRegistry.registerTileEntity(HPBoilerTE.class, "cursed_hp_boiler");
        EntityRegistry.registerModEntity(CursedTorex.class, "cursed_torex", 0, this, 1000, 20, false);
    }

    @EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        CursedFalloutInit.init();
        proxy.registerRenderers();
    }
}
