package com.bufka.cursedexplosions;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;

import com.bufka.cursedexplosions.blocks.BlockCursedDetonator;
import com.bufka.cursedexplosions.torex.CursedTorex;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.Mod.EventHandler;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.GameRegistry;

/**
 * NTM Cursed Explosions — перенос LGPL-части взрывной системы
 * NTM-Cursed-Addon (1.12.2) на NTM Space 1.7.10 (HBM-NTM).
 *
 * Перенесено (LGPL-3.0, modules/lgpl-code):
 *  - CursedExplosionNT  ← LCEExplosionNT (Drillgon200/Leafia/movblock)
 *  - CursedTorex        ← LCETorex       (Alcater/Leafia/movblock)
 *  - CursedTorexRender  ← LCETorexRender (Alcater/Leafia/movblock)
 *
 * Не переносилось (PolyForm Shield 1.0.0 запрещает порты-конкуренты):
 *  - NukeLCA, миксины ExplosionNuke*, FLEIA VFX folkvangr.
 *
 * Требует NTM (HBM-NTM 1.0.27, NTM Space форк JameH2) рядом в mods/.
 */
@Mod(modid = CursedExplosions.MODID, name = CursedExplosions.NAME, version = CursedExplosions.VERSION,
		dependencies = "required-after:hbm@[1.0.27,)")
public class CursedExplosions {

	public static final String MODID = "cursedexplosions";
	public static final String NAME = "NTM Cursed Explosions";
	public static final String VERSION = "1.0.0";

	public static Block detonator;

	@SidedProxy(clientSide = "com.bufka.cursedexplosions.ClientProxy",
			serverSide = "com.bufka.cursedexplosions.CommonProxy")
	public static CommonProxy proxy;

	@Mod.Instance(MODID)
	public static CursedExplosions instance;

	@EventHandler
	public void preInit(FMLPreInitializationEvent event) {
		detonator = new BlockCursedDetonator(Material.iron)
				.setBlockName("cursed_detonator")
				.setCreativeTab(CreativeTabs.tabDecorations)
				.setHardness(3.0F)
				.setResistance(10.0F)
				.setBlockTextureName("minecraft:iron_block");
		GameRegistry.registerBlock(detonator, "cursed_detonator");

		// Регистрируем CursedTorex как сущность мода (для трекинга FML).
		// updateFrequency=20 (каждые 20 тиков) — позиции не нужны, torex неподвижен;
		// DataWatcher синхронизирует scale/type автоматически.
		// sendsVelocityUpdates=false.
		EntityRegistry.registerModEntity(CursedTorex.class, "cursed_torex", 0, this, 256, 20, false);
	}

	@EventHandler
	public void init(FMLInitializationEvent event) {
		proxy.registerRenderers();
	}
}
