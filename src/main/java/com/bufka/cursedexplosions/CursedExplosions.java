package com.bufka.cursedexplosions;

import com.bufka.cursedexplosions.torex.CursedTorex;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.Mod.EventHandler;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.registry.EntityRegistry;

@Mod(
    modid = CursedExplosions.MODID,
    name = CursedExplosions.NAME,
    version = CursedExplosions.VERSION,
    dependencies = "required-after:hbm@[1.0.27,)")
public class CursedExplosions {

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
        EntityRegistry.registerModEntity(CursedTorex.class, "cursed_torex", 0, this, 256, 20, false);
    }

    @EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        // Регистрируем в postInit после инициализации NTM, чтобы гарантированно
        // заменить стандартный RenderTorex у EntityNukeTorex на CursedTorexRender.
        proxy.registerRenderers();
    }
}
