package com.bufka.cursedexplosions;

import com.bufka.cursedexplosions.client.render.CursedTorexRender;
import com.bufka.cursedexplosions.torex.CursedTorex;

import cpw.mods.fml.client.registry.RenderingRegistry;

/**
 * Клиентский проки: регистрирует рендер CursedTorex.
 * Без этого существо спавнится трекингом, но не рисуется.
 */
public class ClientProxy extends CommonProxy {
	@Override
	public void registerRenderers() {
		RenderingRegistry.registerEntityRenderingHandler(CursedTorex.class, new CursedTorexRender());
	}
}
