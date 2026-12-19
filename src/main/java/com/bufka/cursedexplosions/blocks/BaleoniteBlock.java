// SPDX-FileCopyrightText: 2026 Leafia
// SPDX-FileCopyrightText: 2025-2026 movblock <admin@movblock.mov>
// SPDX-FileCopyrightText: 2025 MrNorwood
// SPDX-FileCopyrightText: 2026 bufka2011 (1.7.10 port)
// SPDX-License-Identifier: LGPL-3.0-only
package com.bufka.cursedexplosions.blocks;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.hbm.handler.radiation.ChunkRadiationManager;
import com.hbm.lib.RefStrings;
import com.hbm.main.MainRegistry;
import com.hbm.potion.HbmPotion;
import com.hbm.render.icon.RGBMutatorInterpolatedComponentRemap;
import com.hbm.render.icon.TextureAtlasSpriteMutatable;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 1.7.10 port of NTM-Cursed-Addon BaleoniteBlock (balefire sellafite).
 */
public class BaleoniteBlock extends Block {

    public static final int LEVELS = 6;
    public static final int TEXTURE_VARIANTS = 4;
    public static final float RAD_PER_LEVEL = 5.0F;

    private static final int[][] COLORS;

    static {
        int[][] sellafieldColors = new int[][] { { 0x4C7939, 0x41463F }, { 0x418223, 0x3E443B }, { 0x338C0E, 0x3B5431 },
            { 0x1C9E00, 0x394733 }, { 0x02B200, 0x37492F }, { 0x00D300, 0x324C26 } };
        for (int i = 0; i < sellafieldColors.length; i++) {
            sellafieldColors[i][0] = transformColor(sellafieldColors[i][0]);
            sellafieldColors[i][1] = transformColor(sellafieldColors[i][1]);
        }
        COLORS = sellafieldColors;
    }

    private final boolean bedrock;

    @SideOnly(Side.CLIENT)
    private IIcon[][] icons;

    public BaleoniteBlock(Material mat, String name, boolean bedrock) {
        super(mat);
        this.bedrock = bedrock;
        this.setBlockName(name);
        if (bedrock) {
            this.setBlockUnbreakable();
            this.setResistance(6000000.0F);
        } else {
            this.setHardness(5.0F);
            this.setResistance(6.0F);
        }
        this.setStepSound(Block.soundTypeStone);
        this.setCreativeTab(MainRegistry.blockTab);
        this.setTickRandomly(true);
    }

    private static int transformColor(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        double delta = g - r;
        int newR = Math.max(0, Math.min(255, (int) Math.round(r + delta * 0.75D)));
        return (newR << 16) | (g << 8) | b;
    }

    @Override
    public boolean canCreatureSpawn(EnumCreatureType type, IBlockAccess world, int x, int y, int z) {
        return !bedrock && super.canCreatureSpawn(type, world, x, y, z);
    }

    @Override
    public void onEntityWalking(World world, int x, int y, int z, Entity entity) {
        if (world.isRemote || !(entity instanceof EntityLivingBase)) return;
        int level = Math.max(0, Math.min(LEVELS - 1, world.getBlockMetadata(x, y, z)));
        EntityLivingBase living = (EntityLivingBase) entity;
        living
            .addPotionEffect(new PotionEffect(HbmPotion.radiation.id, 30 * 20, level < 5 ? level + 2 : level * 4 + 2));
        if (level >= 3) {
            living.setFire(level);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random rand) {
        if (world.isRemote) return;
        int level = Math.max(0, Math.min(LEVELS - 1, world.getBlockMetadata(x, y, z)));
        ChunkRadiationManager.proxy.incrementRad(world, x, y, z, RAD_PER_LEVEL * (level + 1));

        if (level > 0 && rand.nextInt(30) == 0) {
            world.setBlockMetadataWithNotify(x, y, z, level - 1, 2);
        }
    }

    @Override
    public int damageDropped(int meta) {
        return Math.max(0, Math.min(LEVELS - 1, meta));
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        int level = Math.max(0, Math.min(LEVELS - 1, world.getBlockMetadata(x, y, z)));
        return level >= 4 ? 7 : (level >= 2 ? 4 : 1);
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
        icons = new IIcon[LEVELS][TEXTURE_VARIANTS];
        String[] baseNames = new String[] { RefStrings.MODID + ":sellafield_slaked",
            RefStrings.MODID + ":sellafield_slaked_1", RefStrings.MODID + ":sellafield_slaked_2",
            RefStrings.MODID + ":sellafield_slaked_3" };

        if (reg instanceof TextureMap) {
            TextureMap map = (TextureMap) reg;
            for (int level = 0; level < LEVELS; level++) {
                int[] tint = COLORS[level];
                for (int subtype = 0; subtype < TEXTURE_VARIANTS; subtype++) {
                    String spriteName = baseNames[subtype] + "-bale-" + level + "-" + subtype;
                    TextureAtlasSprite existing = map.getTextureExtry(spriteName);
                    if (existing != null) {
                        icons[level][subtype] = existing;
                    } else {
                        TextureAtlasSpriteMutatable sprite = new TextureAtlasSpriteMutatable(
                            spriteName,
                            new RGBMutatorInterpolatedComponentRemap(0x858384, 0x434343, tint[0], tint[1]))
                                .setBlockAtlas();
                        if (map.setTextureEntry(spriteName, sprite)) {
                            icons[level][subtype] = sprite;
                        } else {
                            icons[level][subtype] = map.getTextureExtry(spriteName);
                        }
                    }
                }
            }
            this.blockIcon = icons[0][0];
        } else {
            IIcon fallback = reg.registerIcon(baseNames[0]);
            this.blockIcon = fallback;
            for (int level = 0; level < LEVELS; level++) {
                for (int subtype = 0; subtype < TEXTURE_VARIANTS; subtype++) {
                    icons[level][subtype] = fallback;
                }
            }
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        if (icons == null) return this.blockIcon;
        long l = (long) (x * 3129871) ^ (long) y * 116129781L ^ (long) z;
        l = l * l * 42317861L + l * 11L;
        int variant = (int) ((l >> 16) & 3L);
        int meta = world.getBlockMetadata(x, y, z);
        return icons[Math.abs(meta) % LEVELS][Math.abs(variant) % TEXTURE_VARIANTS];
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        if (icons == null) return this.blockIcon;
        return icons[Math.abs(meta) % LEVELS][0];
    }
}
