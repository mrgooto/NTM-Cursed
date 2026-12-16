package com.bufka.cursedexplosions.blocks;

import java.util.Random;

import com.bufka.cursedexplosions.explosion.CursedExplosionNT;
import com.bufka.cursedexplosions.torex.CursedTorex;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Тестовый детонатор: ПКМ с разными предметами в руке — разные взрывы.
 *
 * Паттерн детонации — как у NukeTsar/NukeMike из NTM 1.7.10:
 *   world.spawnEntityInWorld(EntityNukeExplosionMK5.statFac(...))  // механика NTM
 *   + CursedTorex.statFac(...)                                      // Cursed-визуал (LGPL)
 *
 * Варианты (предмет в руке при клике):
 *  - пусто               → ядерный (MK5 + Torex Standard)
 *  - порох               → водородный/термоядерный (MK5 x2 + Torex)
 *  - светопыль           → бейлфайр (Torex Bale + CursedExplosionNT BALEFIRE)
 *  - снежок              → эндотермический (Torex Endo + DFC_FALL падающие блоки)
 *
 * Обычный Block (не BlockContainer) — рендерится как нормальный куб,
 * текстура — ванильный железный блок.
 */
public class BlockCursedDetonator extends Block {

	public BlockCursedDetonator(Material material) {
		super(material);
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		if (world.isRemote)
			return true;

		ItemStack held = player.getHeldItem();
		Variant variant;
		if (held != null && held.getItem() == Items.gunpowder) {
			variant = Variant.THERMONUCLEAR;
		} else if (held != null && held.getItem() == Items.glowstone_dust) {
			variant = Variant.BALEFIRE;
		} else if (held != null && held.getItem() == Items.snowball) {
			variant = Variant.ENDOTHERMIC;
		} else {
			variant = Variant.NUCLEAR;
		}
		detonate(world, x, y, z, variant);
		return true;
	}

	private static enum Variant {
		NUCLEAR, THERMONUCLEAR, BALEFIRE, ENDOTHERMIC
	}

	private void detonate(World world, int x, int y, int z, Variant variant) {
		world.setBlockToAir(x, y, z);

		switch (variant) {
		case THERMONUCLEAR: {
			// Водородная (термоядерная): как Tsar — большой MK5 + Torex
			int r = 100;
			world.spawnEntityInWorld(com.hbm.entity.logic.EntityNukeExplosionMK5.statFac(world, r, x + 0.5, y + 0.5, z + 0.5));
			CursedTorex.statFac(world, x + 0.5, y + 0.5, z + 0.5, r);
			break;
		}
		case BALEFIRE: {
			// Бейлфайр: Torex Bale + атрибутный взрыв Cursed (LGPL)
			int r = 60;
			world.spawnEntityInWorld(com.hbm.entity.logic.EntityNukeExplosionMK5.statFac(world, r, x + 0.5, y + 0.5, z + 0.5));
			CursedTorex.statFacBale(world, x + 0.5, y + 0.5, z + 0.5, r);
			CursedExplosionNT nt = new CursedExplosionNT(world, null, x + 0.5, y + 0.5, z + 0.5, 25F);
			nt.addAttrib(CursedExplosionNT.ExAttrib.BALEFIRE);
			nt.explode();
			break;
		}
		case ENDOTHERMIC: {
			// Эндотермический: Torex Endo + падающие блоки (DFC_FALL — фирменная
			// фишка Cursed: блоки не исчезают, а падают, засыпая окрестности)
			CursedTorex.statFacEndo(world, x + 0.5, y + 0.5, z + 0.5, 50);
			CursedExplosionNT nt = new CursedExplosionNT(world, null, x + 0.5, y + 0.5, z + 0.5, 30F);
			nt.addAttrib(CursedExplosionNT.ExAttrib.DFC_FALL);
			nt.addAttrib(CursedExplosionNT.ExAttrib.NOSOUND);
			nt.explode();
			break;
		}
		case NUCLEAR:
		default: {
			// Обычный ядерный, как NukeMike
			int r = 50;
			world.spawnEntityInWorld(com.hbm.entity.logic.EntityNukeExplosionMK5.statFac(world, r, x + 0.5, y + 0.5, z + 0.5));
			CursedTorex.statFac(world, x + 0.5, y + 0.5, z + 0.5, r);
			break;
		}
		}
	}

	@Override
	public int quantityDropped(Random rand) {
		return 1;
	}
}
