// SPDX-FileCopyrightText: 2026 bufka2011
// SPDX-License-Identifier: LGPL-3.0-only
package com.bufka.cursedexplosions.blocks;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;

import com.hbm.items.block.ItemBlockNamedMeta;

import cpw.mods.fml.common.registry.GameRegistry;

public final class CursedBlocks {

    // Scorch/contamination tint ramps (meta 0 = mildest, meta 6 = most charred/irradiated)
    private static final int[] GRASS_SCORCH = new int[] { 0xE2E2CE, 0xC6C4A8, 0xA4A080, 0x7E785E, 0x5A5440, 0x3D392C,
        0x26241E };
    private static final int[] DIRT_WASTE = new int[] { 0xE4DFCE, 0xCCC5AE, 0xAFA78B, 0x8F866B, 0x6F664E, 0x504938,
        0x363226 };
    private static final int[] SAND_WASTE = new int[] { 0xEBE7CD, 0xD6CFA9, 0xBBB286, 0x9C9268, 0x7E754F, 0x5E573B,
        0x423E2B };
    private static final int[] RED_SAND_WASTE = new int[] { 0xE6C6A4, 0xCEA67E, 0xB0865F, 0x916B48, 0x715035, 0x533A26,
        0x39281B };
    private static final int[] GRAVEL_WASTE = new int[] { 0xDCDDD2, 0xC1C3B3, 0xA1A491, 0x818470, 0x626554, 0x47493C,
        0x31332A };
    private static final int[] SNOW_WASTE = new int[] { 0xECEEE8, 0xD4D7CE, 0xB7BBAF, 0x969B8E, 0x757A6D, 0x565A4F,
        0x3D4038 };
    private static final int[] ICE_WASTE = new int[] { 0xD8EFE2, 0xB8DFC6, 0x93C8A8, 0x6FA888, 0x4E8568, 0x34614B,
        0x214434 };

    public static Block baleonite;
    public static Block baleonite_bedrock;
    public static Block scorched_earth;
    public static Block waste_dirt;
    public static Block waste_sand;
    public static Block waste_sand_red;
    public static Block waste_gravel;
    public static Block waste_sandstone;
    public static Block waste_red_sandstone;
    public static Block waste_terracotta;
    public static Block waste_snow_block;
    public static Block waste_ice;

    private static boolean initialized = false;

    private CursedBlocks() {}

    public static void init() {
        if (initialized) return;
        initialized = true;

        baleonite = new BaleoniteBlock(Material.rock, "baleonite", false);
        GameRegistry.registerBlock(baleonite, ItemBlockNamedMeta.class, "baleonite");

        baleonite_bedrock = new BaleoniteBlock(Material.rock, "baleonite_bedrock", true);
        GameRegistry.registerBlock(baleonite_bedrock, ItemBlockNamedMeta.class, "baleonite_bedrock");

        scorched_earth = registerGround(
            Material.ground,
            Block.soundTypeGrass,
            "scorched_earth",
            "hbm:waste_grass_top",
            "hbm:waste_grass_side",
            "hbm:waste_earth_bottom",
            GRASS_SCORCH,
            0.5F,
            1.0F,
            0.12F,
            false);

        waste_dirt = registerGround(
            Material.ground,
            Block.soundTypeGravel,
            "waste_dirt",
            "hbm:waste_earth_bottom",
            "hbm:waste_earth_bottom",
            "hbm:waste_earth_bottom",
            DIRT_WASTE,
            0.5F,
            1.0F,
            0.10F,
            false);

        waste_sand = registerGround(
            Material.sand,
            Block.soundTypeSand,
            "waste_sand",
            "sand",
            "sand",
            "sand",
            SAND_WASTE,
            0.5F,
            1.0F,
            0.08F,
            false);

        waste_sand_red = registerGround(
            Material.sand,
            Block.soundTypeSand,
            "waste_sand_red",
            "red_sand",
            "red_sand",
            "red_sand",
            RED_SAND_WASTE,
            0.5F,
            1.0F,
            0.08F,
            false);

        waste_gravel = registerGround(
            Material.ground,
            Block.soundTypeGravel,
            "waste_gravel",
            "gravel",
            "gravel",
            "gravel",
            GRAVEL_WASTE,
            0.5F,
            1.0F,
            0.08F,
            false);

        waste_sandstone = registerGround(
            Material.rock,
            Block.soundTypeStone,
            "waste_sandstone",
            "sandstone_top",
            "sandstone_normal",
            "sandstone_bottom",
            SAND_WASTE,
            3.0F,
            6.0F,
            0.06F,
            false);

        waste_red_sandstone = registerGround(
            Material.rock,
            Block.soundTypeStone,
            "waste_red_sandstone",
            "sandstone_top",
            "sandstone_normal",
            "sandstone_bottom",
            RED_SAND_WASTE,
            3.0F,
            6.0F,
            0.06F,
            false);

        waste_terracotta = registerGround(
            Material.rock,
            Block.soundTypeStone,
            "waste_terracotta",
            "hardened_clay",
            "hardened_clay",
            "hardened_clay",
            RED_SAND_WASTE,
            4.0F,
            8.0F,
            0.05F,
            false);

        waste_snow_block = registerGround(
            Material.snow,
            Block.soundTypeSnow,
            "waste_snow_block",
            "snow",
            "snow",
            "snow",
            SNOW_WASTE,
            0.2F,
            0.5F,
            0.06F,
            false);

        waste_ice = registerGround(
            Material.ice,
            Block.soundTypeGlass,
            "waste_ice",
            "ice",
            "ice",
            "ice",
            ICE_WASTE,
            0.2F,
            0.5F,
            0.05F,
            true);
    }

    private static Block registerGround(Material mat, Block.SoundType sound, String name, String topTex, String sideTex,
        String bottomTex, int[] tints, float hardness, float resistance, float radPerMeta, boolean translucentIce) {
        Block block = new BlockContaminatedGround(
            mat,
            sound,
            name,
            topTex,
            sideTex,
            bottomTex,
            tints,
            radPerMeta,
            translucentIce).setHardness(hardness)
                .setResistance(resistance);
        GameRegistry.registerBlock(block, ItemBlockNamedMeta.class, name);
        return block;
    }
}
