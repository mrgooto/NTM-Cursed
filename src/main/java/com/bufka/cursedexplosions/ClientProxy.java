package com.bufka.cursedexplosions;

import net.minecraft.client.renderer.entity.RenderManager;

import com.bufka.cursedexplosions.client.render.CursedTorexRender;
import com.bufka.cursedexplosions.torex.CursedTorex;
import com.hbm.entity.effect.EntityNukeTorex;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;

public class ClientProxy extends CommonProxy {

    @SuppressWarnings("unchecked")
    @Override
    public void registerRenderers() {
        CursedTorexRender render = new CursedTorexRender();

        RenderingRegistry.registerEntityRenderingHandler(EntityNukeTorex.class, render);
        RenderingRegistry.registerEntityRenderingHandler(CursedTorex.class, render);

        RenderManager.instance.entityRenderMap.put(EntityNukeTorex.class, render);
        RenderManager.instance.entityRenderMap.put(CursedTorex.class, render);
        render.setRenderManager(RenderManager.instance);

        FMLCommonHandler.instance()
            .bus()
            .register(render);
    }
}
