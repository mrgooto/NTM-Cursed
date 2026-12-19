// SPDX-FileCopyrightText: 2026 Leafia
// SPDX-FileCopyrightText: 2026 bufka2011 (1.7.10 port)
// SPDX-License-Identifier: LGPL-3.0-only
package com.bufka.cursedexplosions.blocks;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.hbm.handler.radiation.ChunkRadiationManager;
import com.hbm.main.MainRegistry;
import com.hbm.potion.HbmPotion;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 7-level contaminated/scorched terrain block (meta 0..6) matching NTM-Cursed-Addon fallout blocks
 * without external missing PNG textures.
 */
public class BlockContaminatedGround extends Block {

    public static final int LEVELS = 7;

    private final String topTex;
    private final String sideTex;
    private final String bottomTex;
    private final int[] metaTints;
    private final float radPerMeta;
    private final boolean translucentIce;

    @SideOnly(Side.CLIENT)
    private IIcon iconTop;
    @SideOnly(Side.CLIENT)
    private IIcon iconSide;
    @SideOnly(Side.CLIENT)
    private IIcon iconBottom;

    public BlockContaminatedGround(Material mat, SoundType sound, String name, String topTex, String sideTex,
        String bottomTex, int[] metaTints, float radPerMeta, boolean translucentIce) {
        super(mat);
        this.setBlockName(name);
        this.setStepSound(sound);
        this.setCreativeTab(MainRegistry.blockTab);
        this.setTickRandomly(true);
        this.topTex = topTex;
        this.sideTex = sideTex;
        this.bottomTex = bottomTex;
        this.metaTints = metaTints;
        this.radPerMeta = radPerMeta;
        this.translucentIce = translucentIce;
        if (translucentIce) {
            this.slipperiness = 0.98F;
            this.setLightOpacity(3);
        }
    }

    @Override
    public boolean isOpaqueCube() {
        return !translucentIce;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getRenderBlockPass() {
        return translucentIce ? 1 : 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        if (translucentIce && world.getBlock(x, y, z) == this) {
            return false;
        }
        return super.shouldSideBeRendered(world, x, y, z, side);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random rand) {
        if (world.isRemote) return;
        int meta = Math.max(0, Math.min(LEVELS - 1, world.getBlockMetadata(x, y, z)));
        if (radPerMeta > 0.0F && meta > 0) {
            ChunkRadiationManager.proxy.incrementRad(world, x, y, z, radPerMeta * meta);
        }
        if (meta > 0 && rand.nextInt(45) == 0) {
            world.setBlockMetadataWithNotify(x, y, z, meta - 1, 2);
        }
    }

    @Override
    public void onEntityWalking(World world, int x, int y, int z, Entity entity) {
        if (world.isRemote || !(entity instanceof EntityLivingBase)) return;
        int meta = Math.max(0, Math.min(LEVELS - 1, world.getBlockMetadata(x, y, z)));
        EntityLivingBase living = (EntityLivingBase) entity;
        if (meta >= 2) {
            living.addPotionEffect(new PotionEffect(HbmPotion.radiation.id, 15 * 20, Math.min(3, meta - 2)));
        }
        if (translucentIce) {
            living.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 10 * 20, 1));
        }
    }

    @Override
    public int damageDropped(int meta) {
        return Math.max(0, Math.min(LEVELS - 1, meta));
    }

    @Override
    @SuppressWarnings({ "unchecked", "rawtypes" })
    @SideOnly(Side.CLIENT)
    public void getSubBlocks(Item item, CreativeTabs tab, List list) {
        for (int i = 0; i < LEVELS; i++) {
            list.add(new ItemStack(item, 1, i));
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister reg) {
        this.iconTop = reg.registerIcon(topTex);
        this.iconSide = sideTex.equals(topTex) ? this.iconTop : reg.registerIcon(sideTex);
        this.iconBottom = bottomTex.equals(topTex) ? this.iconTop
            : (bottomTex.equals(sideTex) ? this.iconSide : reg.registerIcon(bottomTex));
        this.blockIcon = this.iconSide;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        if (side == 1) return this.iconTop;
        if (side == 0) return this.iconBottom;
        return this.iconSide;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getRenderColor(int meta) {
        int idx = Math.max(0, Math.min(metaTints.length - 1, meta));
        return metaTints[idx];
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
        return getRenderColor(world.getBlockMetadata(x, y, z));
    }
}
