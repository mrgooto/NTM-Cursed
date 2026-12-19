// SPDX-FileCopyrightText: 2026 Leafia
// SPDX-FileCopyrightText: 2026 bufka2011 (1.7.10 port)
// SPDX-License-Identifier: LGPL-3.0-only
package com.bufka.cursedexplosions.explosion;

import java.lang.reflect.Field;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import com.bufka.cursedexplosions.blocks.CursedBlocks;
import com.hbm.blocks.ModBlocks;
import com.hbm.config.FalloutConfigJSON;
import com.hbm.config.FalloutConfigJSON.FalloutEntry;
import com.hbm.util.Tuple.Triplet;

import cpw.mods.fml.relauncher.ReflectionHelper;

/**
 * Exact 1:1 port of NTM-Cursed-Addon FalloutConfigInit rules into HBM-Space's FalloutConfigJSON.
 */
public final class CursedFalloutInit {

    private static boolean initialized = false;

    private CursedFalloutInit() {}

    public static void init() {
        if (initialized) return;
        initialized = true;

        List<FalloutEntry> entries = FalloutConfigJSON.entries;
        if (entries == null) return;

        // Exact NTM-Cursed-Addon FalloutConfigInit.java lines 85-89:
        // remove ALL grass/ground/sand entries (including inner sellafield_slaked) and old trinitite entries.
        // sellafield_slaked stays ONLY for Material.rock & Material.iron; sellafield_bedrock stays for Blocks.bedrock.
        removeByMatchingMaterial(entries, Material.grass);
        removeByMatchingMaterial(entries, Material.ground);
        removeByMatchingMaterial(entries, Material.sand);
        removeByPrimary(entries, ModBlocks.waste_trinitite);
        removeByPrimary(entries, ModBlocks.waste_trinitite_red);

        entries.add(
            new FalloutEntry().mMa(Material.ice)
                .mO(true)
                .sol(true)
                .max(3 * 15 + 25)
                .prim(new Triplet(CursedBlocks.waste_ice, 0, 1)));

        // Exact NTM-Cursed-Addon 5 bands: i = 1..5, m = 7 - i (6..2), max = i * 9 + 50 (59..95)
        for (int i = 1; i <= 5; i++) {
            int m = 7 - i;
            double maxDist = i * 15.0D * (3.0D / 5.0D) + 50.0D;

            entries.add(
                new FalloutEntry().mB(Blocks.gravel)
                    .mO(true)
                    .sol(true)
                    .max(maxDist)
                    .prim(new Triplet(CursedBlocks.waste_gravel, m, 1)));

            entries.add(
                new FalloutEntry().mB(Blocks.sand)
                    .mM(1)
                    .mO(true)
                    .sol(true)
                    .max(maxDist)
                    .c(0.05D)
                    .prim(new Triplet(ModBlocks.waste_trinitite_red, 0, 1))
                    .sec(new Triplet(CursedBlocks.waste_sand_red, m, 1)));

            entries.add(
                new FalloutEntry().mB(Blocks.sand)
                    .mM(0)
                    .mO(true)
                    .sol(true)
                    .max(maxDist)
                    .c(0.05D)
                    .prim(new Triplet(ModBlocks.waste_trinitite, 0, 1))
                    .sec(new Triplet(CursedBlocks.waste_sand, m, 1)));

            entries.add(
                new FalloutEntry().mB(Blocks.sandstone)
                    .mO(true)
                    .sol(true)
                    .max(maxDist)
                    .prim(new Triplet(CursedBlocks.waste_sandstone, m, 1)));

            // Inserted at index 0 just like FalloutConfigInit.java:174 so hardened_clay isn't eaten by Material.rock
            // sellafield_slaked
            entries.add(
                0,
                new FalloutEntry().mB(Blocks.hardened_clay)
                    .mO(true)
                    .sol(true)
                    .max(maxDist)
                    .prim(new Triplet(CursedBlocks.waste_terracotta, m, 1)));

            entries.add(
                new FalloutEntry().mMa(Material.snow)
                    .mO(true)
                    .sol(true)
                    .max(maxDist)
                    .prim(new Triplet(CursedBlocks.waste_snow_block, m, 1)));

            entries.add(
                new FalloutEntry().mMa(Material.packedIce)
                    .mO(true)
                    .sol(true)
                    .max(maxDist)
                    .prim(new Triplet(CursedBlocks.waste_ice, m, 1)));

            entries.add(
                new FalloutEntry().mMa(Material.ground)
                    .mO(true)
                    .sol(true)
                    .max(maxDist)
                    .prim(new Triplet(CursedBlocks.waste_dirt, m, 1)));

            entries.add(
                new FalloutEntry().mMa(Material.grass)
                    .mO(true)
                    .sol(true)
                    .max(maxDist)
                    .prim(new Triplet(CursedBlocks.scorched_earth, m, 1)));
        }
    }

    private static void removeByMatchingMaterial(List<FalloutEntry> entries, Material target) {
        try {
            Field matField = ReflectionHelper.findField(FalloutEntry.class, "matchesMaterial");
            Iterator<FalloutEntry> it = entries.iterator();
            while (it.hasNext()) {
                FalloutEntry e = it.next();
                if (target.equals(matField.get(e))) {
                    it.remove();
                }
            }
        } catch (Throwable ignored) {}
    }

    @SuppressWarnings("rawtypes")
    private static void removeByPrimary(List<FalloutEntry> entries, Block target) {
        try {
            Field primaryField = ReflectionHelper.findField(FalloutEntry.class, "primaryBlocks");
            Iterator<FalloutEntry> it = entries.iterator();
            while (it.hasNext()) {
                FalloutEntry e = it.next();
                Object[] prim = (Object[]) primaryField.get(e);
                if (prim == null) continue;
                for (Object obj : prim) {
                    if (obj instanceof Triplet && target.equals(((Triplet) obj).getX())) {
                        it.remove();
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Outer contamination pass around a balefire crater.
     * Baleonite is placed STRICTLY on Material.rock / bedrock (never on dirt/sand/clay), matching NTM-Cursed-Addon.
     */
    public static void applyBalefireColumn(World world, int x, int baseY, int z, double distRatio, Random rand) {
        int topY = Math.min(254, world.getHeightValue(x, z));
        if (topY <= 1) return;

        int meta = Math.max(2, Math.min(6, (int) Math.round(6.0D - distRatio * 4.0D)));
        int solidDepth = 0;

        for (int y = topY; y >= Math.max(1, Math.min(baseY - 12, topY - 24)); y--) {
            if (solidDepth >= 3) break;

            Block b = world.getBlock(x, y, z);
            Material mat = b.getMaterial();
            if (mat == Material.air || b == ModBlocks.balefire || b == ModBlocks.fallout) continue;
            if (b == ModBlocks.cmb_brick_reinforced) break;

            if (b == Blocks.bedrock || b == ModBlocks.sellafield_bedrock) {
                if (distRatio < 0.25D) {
                    world.setBlock(
                        x,
                        y,
                        z,
                        CursedBlocks.baleonite_bedrock,
                        Math.max(0, 2 - (int) (distRatio * 8.0D)),
                        2);
                }
                break;
            }

            int blockMeta = world.getBlockMetadata(x, y, z);
            Block above = world.getBlock(x, y + 1, z);

            if (mat == Material.leaves || mat == Material.plants || mat == Material.vine || b == Blocks.snow_layer) {
                if (distRatio < 0.7D) {
                    world.setBlockToAir(x, y, z);
                } else if (mat == Material.leaves) {
                    world.setBlock(x, y, z, ModBlocks.waste_leaves, 0, 2);
                }
                continue;
            }
            if (b == Blocks.log || b == Blocks.log2) {
                world.setBlock(x, y, z, ModBlocks.waste_log, blockMeta, 2);
                solidDepth++;
                continue;
            }
            if (b == Blocks.planks) {
                world.setBlock(x, y, z, ModBlocks.waste_planks, 0, 2);
                solidDepth++;
                continue;
            }

            if (solidDepth == 0 && above.getMaterial() == Material.air && distRatio < 0.35D && rand.nextInt(14) == 0) {
                world.setBlock(x, y + 1, z, ModBlocks.balefire, 0, 2);
            }

            if (b == Blocks.grass) {
                world.setBlock(x, y, z, CursedBlocks.scorched_earth, meta, 2);
                solidDepth++;
            } else if (b == Blocks.dirt || (mat == Material.ground && b != Blocks.gravel)) {
                world.setBlock(x, y, z, CursedBlocks.waste_dirt, meta, 2);
                solidDepth++;
            } else if (b == Blocks.gravel) {
                world.setBlock(x, y, z, CursedBlocks.waste_gravel, meta, 2);
                solidDepth++;
            } else if (b == Blocks.sand) {
                if (blockMeta == 1) {
                    if (distRatio < 0.45D && rand.nextInt(20) == 0) {
                        world.setBlock(x, y, z, ModBlocks.waste_trinitite_red, 0, 2);
                    } else {
                        world.setBlock(x, y, z, CursedBlocks.waste_sand_red, meta, 2);
                    }
                } else {
                    if (distRatio < 0.45D && rand.nextInt(20) == 0) {
                        world.setBlock(x, y, z, ModBlocks.waste_trinitite, 0, 2);
                    } else {
                        world.setBlock(x, y, z, CursedBlocks.waste_sand, meta, 2);
                    }
                }
                solidDepth++;
            } else if (b == Blocks.sandstone) {
                world.setBlock(x, y, z, CursedBlocks.waste_sandstone, meta, 2);
                solidDepth++;
            } else if (b == Blocks.hardened_clay || b == Blocks.clay) {
                world.setBlock(x, y, z, CursedBlocks.waste_terracotta, meta, 2);
                solidDepth++;
            } else if (mat == Material.snow) {
                world.setBlock(x, y, z, CursedBlocks.waste_snow_block, meta, 2);
                solidDepth++;
            } else if (mat == Material.ice || mat == Material.packedIce) {
                world.setBlock(x, y, z, CursedBlocks.waste_ice, meta, 2);
                solidDepth++;
            } else if (mat == Material.rock && distRatio < 0.22D && rand.nextInt(2) == 0) {
                world.setBlock(x, y, z, CursedBlocks.baleonite, Math.min(3, 3 - (int) (distRatio * 12.0D)), 2);
                solidDepth++;
            } else if (b.isOpaqueCube()) {
                solidDepth++;
            }
        }
    }
}
