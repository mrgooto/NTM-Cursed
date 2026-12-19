package com.bufka.cursedexplosions;

import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.common.MinecraftForge;

import com.bufka.cursedexplosions.client.CursedEffectsHandler;
import com.bufka.cursedexplosions.client.MachineEffectsHandler;
import com.bufka.cursedexplosions.client.render.CursedRenderCloudFleija;
import com.bufka.cursedexplosions.client.render.CursedRenderCloudRainbow;
import com.bufka.cursedexplosions.client.render.CursedTorexRender;
import com.bufka.cursedexplosions.client.render.HPBoilerRender;
import com.bufka.cursedexplosions.client.render.HeaterRTGRender;
import com.bufka.cursedexplosions.machines.HPBoilerTE;
import com.bufka.cursedexplosions.machines.HeaterRTGTE;
import com.bufka.cursedexplosions.torex.CursedTorex;
import com.hbm.entity.effect.EntityCloudFleija;
import com.hbm.entity.effect.EntityCloudFleijaRainbow;
import com.hbm.entity.effect.EntityNukeTorex;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;

public class ClientProxy extends CommonProxy {

    @SuppressWarnings("unchecked")
    @Override
    public void registerRenderers() {
        CursedRenderCloudFleija fleijaRender = new CursedRenderCloudFleija();
        RenderingRegistry.registerEntityRenderingHandler(EntityCloudFleija.class, fleijaRender);
        RenderManager.instance.entityRenderMap.put(EntityCloudFleija.class, fleijaRender);
        fleijaRender.setRenderManager(RenderManager.instance);

        CursedRenderCloudRainbow rainbowRender = new CursedRenderCloudRainbow();
        RenderingRegistry.registerEntityRenderingHandler(EntityCloudFleijaRainbow.class, rainbowRender);
        RenderManager.instance.entityRenderMap.put(EntityCloudFleijaRainbow.class, rainbowRender);
        rainbowRender.setRenderManager(RenderManager.instance);

        HeaterRTGRender heaterRTGRender = new HeaterRTGRender();
        ClientRegistry.bindTileEntitySpecialRenderer(HeaterRTGTE.class, heaterRTGRender);
        MinecraftForgeClient.registerItemRenderer(heaterRTGRender.getItemForRenderer(), heaterRTGRender.getRenderer());

        HPBoilerRender hpBoilerRender = new HPBoilerRender();
        ClientRegistry.bindTileEntitySpecialRenderer(HPBoilerTE.class, hpBoilerRender);
        MinecraftForgeClient.registerItemRenderer(hpBoilerRender.getItemForRenderer(), hpBoilerRender.getRenderer());

        CursedTorexRender render = new CursedTorexRender();
        RenderingRegistry.registerEntityRenderingHandler(EntityNukeTorex.class, render);
        RenderingRegistry.registerEntityRenderingHandler(CursedTorex.class, render);
        RenderManager.instance.entityRenderMap.put(EntityNukeTorex.class, render);
        RenderManager.instance.entityRenderMap.put(CursedTorex.class, render);
        render.setRenderManager(RenderManager.instance);
        FMLCommonHandler.instance()
            .bus()
            .register(render);
        MinecraftForge.EVENT_BUS.register(render);

        CursedEffectsHandler effects = new CursedEffectsHandler(render);
        FMLCommonHandler.instance()
            .bus()
            .register(effects);
        MinecraftForge.EVENT_BUS.register(effects);

        MachineEffectsHandler machines = new MachineEffectsHandler();
        FMLCommonHandler.instance()
            .bus()
            .register(machines);
        MinecraftForge.EVENT_BUS.register(machines);
    }
}
