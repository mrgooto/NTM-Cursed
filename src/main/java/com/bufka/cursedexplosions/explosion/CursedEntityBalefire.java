// SPDX-FileCopyrightText: 2026 Leafia
// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-FileCopyrightText: 2026 bufka2011 (1.7.10 port)
// SPDX-License-Identifier: LGPL-3.0-only
package com.bufka.cursedexplosions.explosion;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import com.bufka.cursedexplosions.blocks.CursedBlocks;
import com.hbm.blocks.ModBlocks;
import com.hbm.entity.logic.EntityBalefire;
import com.hbm.explosion.ExplosionNukeGeneric;

/**
 * Exact 1:1 port of NTM-Cursed-Addon MixinExplosionBalefire crater shape,
 * bedrock-safe baleonite_bedrock conversion, Material.rock-only baleonite deposits,
 * schrabidium->euphemium enrichment, and outer contamination ring.
 */
public class CursedEntityBalefire extends EntityBalefire {

    private int originX;
    private int originY;
    private int originZ;
    private int outerRadius;
    private int n = 1;
    private int nlimit;
    private int lastOffsetX = 0;
    private int lastOffsetZ = 0;
    private boolean initialized = false;

    public CursedEntityBalefire(World world) {
        super(world);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound nbt) {
        this.age = nbt.getInteger("age");
        this.destructionRange = nbt.getInteger("destructionRange");
        this.speed = Math.max(1, nbt.getInteger("speed"));
        this.antimatter = nbt.getBoolean("antimatter");
        this.originX = nbt.getInteger("originX");
        this.originY = nbt.getInteger("originY");
        this.originZ = nbt.getInteger("originZ");
        this.outerRadius = Math.max(this.destructionRange, nbt.getInteger("outerRadius"));
        this.n = Math.max(1, nbt.getInteger("n"));
        this.nlimit = nbt.getInteger("nlimit");
        this.lastOffsetX = nbt.getInteger("lastOffsetX");
        this.lastOffsetZ = nbt.getInteger("lastOffsetZ");
        this.initialized = nbt.getBoolean("cursedInit");
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound nbt) {
        nbt.setInteger("age", this.age);
        nbt.setInteger("destructionRange", this.destructionRange);
        nbt.setInteger("speed", this.speed);
        nbt.setBoolean("antimatter", this.antimatter);
        nbt.setInteger("originX", this.originX);
        nbt.setInteger("originY", this.originY);
        nbt.setInteger("originZ", this.originZ);
        nbt.setInteger("outerRadius", this.outerRadius);
        nbt.setInteger("n", this.n);
        nbt.setInteger("nlimit", this.nlimit);
        nbt.setInteger("lastOffsetX", this.lastOffsetX);
        nbt.setInteger("lastOffsetZ", this.lastOffsetZ);
        nbt.setBoolean("cursedInit", this.initialized);
    }

    private void initSpiral() {
        int r = Math.max(1, this.destructionRange);
        this.originX = (int) Math.floor(this.posX);
        this.originY = (int) Math.floor(this.posY);
        this.originZ = (int) Math.floor(this.posZ);
        this.outerRadius = Math.min((int) (r * 1.45D), r + 48);
        this.nlimit = (this.outerRadius * 2 + 1) * (this.outerRadius * 2 + 1);
        this.n = 1;
        this.lastOffsetX = 0;
        this.lastOffsetZ = 0;
        this.initialized = true;
    }

    @Override
    public void onUpdate() {
        if (this.worldObj.isRemote) return;
        if (!this.initialized) {
            initSpiral();
        }

        int r = Math.max(1, this.destructionRange);
        this.speed = Math.min(2048, this.speed + Math.max(2, r / 12));

        boolean done = false;
        for (int i = 0; i < this.speed; i++) {
            done = stepSpiral(r);
            if (done) {
                clearChunkLoader();
                this.setDead();
                break;
            }
        }

        if (this.rand.nextInt(5) == 0) {
            this.worldObj.playSoundEffect(
                this.posX,
                this.posY,
                this.posZ,
                "random.explode",
                10000.0F,
                0.8F + this.rand.nextFloat() * 0.2F);
        }
        if (!done) {
            this.worldObj.playSoundEffect(
                this.posX,
                this.posY,
                this.posZ,
                "ambient.weather.thunder",
                10000.0F,
                0.8F + this.rand.nextFloat() * 0.2F);
            ExplosionNukeGeneric.dealDamage(this.worldObj, this.posX, this.posY, this.posZ, r * 2);
        }
        this.age++;
    }

    private boolean stepSpiral(int radius) {
        if (this.n <= 0 || this.n > this.nlimit) return true;

        processColumn(this.lastOffsetX, this.lastOffsetZ, radius);

        int shell = (int) Math.floor((Math.sqrt(this.n) + 1.0D) / 2.0D);
        int shell2 = shell * 2;
        if (shell2 == 0) return true;

        int leg = (int) Math.floor((this.n - (shell2 - 1) * (shell2 - 1)) / (double) shell2);
        int element = (this.n - (shell2 - 1) * (shell2 - 1)) - shell2 * leg - shell + 1;
        this.lastOffsetX = leg == 0 ? shell : leg == 1 ? -element : leg == 2 ? -shell : element;
        this.lastOffsetZ = leg == 0 ? element : leg == 1 ? shell : leg == 2 ? -element : -shell;
        this.n++;
        return this.n > this.nlimit;
    }

    private void processColumn(int ox, int oz, int radius) {
        int colX = this.originX + ox;
        int colZ = this.originZ + oz;

        if (!this.worldObj.getChunkProvider()
            .chunkExists(colX >> 4, colZ >> 4)) {
            return;
        }

        double distance = Math.sqrt(ox * ox + oz * oz);
        if (distance > this.outerRadius) return;

        if (distance > radius) {
            double denom = Math.max(1.0D, this.outerRadius - radius);
            double distRatio = Math.min(1.0D, (distance - radius) / denom);
            CursedFalloutInit
                .applyBalefireColumn(this.worldObj, colX, this.originY, colZ, distRatio, this.worldObj.rand);
            return;
        }

        int amplitude = (int) (radius - distance);
        if (amplitude <= 0) return;

        // Exact NTM-Cursed-Addon MixinExplosionBalefire crater shape
        int top = Math.min(250, Math.max(this.originY + 5, 1));
        int surface = top;
        for (int scan = top; scan >= 0; scan--) {
            Block b = this.worldObj.getBlock(colX, scan, colZ);
            if (b.isReplaceable(this.worldObj, colX, scan, colZ) && !b.getMaterial()
                .isLiquid()) {
                this.worldObj.setBlockToAir(colX, scan, colZ);
            }
            if (!this.worldObj.isAirBlock(colX, scan, colZ)) {
                surface = scan;
                break;
            }
            surface = scan;
        }

        int depthScale = (int) (10 + radius * 0.25D);
        int cavity = (int) (depthScale * amplitude / (double) radius + Math.sin(amplitude * 0.15D + 2.0D) * 2.0D);
        double normDist = Math.min(1.0D, distance / Math.max(1.0D, radius));
        int ceiling = (int) (top + depthScale * 2.5D * Math.pow(Math.cos(normDist * Math.PI * 0.5D), 0.375D))
            - this.worldObj.rand.nextInt(5);

        int ceilingLimit = Math.min(254, ceiling - 10);
        for (int y = top; y < ceilingLimit; y++) {
            Block b = this.worldObj.getBlock(colX, y, colZ);
            if (b == Blocks.bedrock || b == ModBlocks.sellafield_bedrock
                || b == CursedBlocks.baleonite_bedrock
                || b == ModBlocks.cmb_brick_reinforced) {
                break;
            }
            if (b.getMaterial() != Material.air) {
                this.worldObj.setBlock(colX, y, colZ, Blocks.air, 0, 2);
            }
        }

        int floor = Math.max(surface - cavity, 0);
        int y = surface;
        while (y > floor) {
            Block b = this.worldObj.getBlock(colX, y, colZ);
            if (b == Blocks.bedrock || b == ModBlocks.sellafield_bedrock || b == CursedBlocks.baleonite_bedrock) {
                floor = y;
                break;
            }
            boolean isCluster = b == ModBlocks.block_schrabidium_cluster;
            if (isCluster || b == ModBlocks.cmb_brick_reinforced) {
                if (this.worldObj.rand.nextInt(10) == 0 && !this.antimatter) {
                    this.worldObj.setBlock(colX, y + 1, colZ, ModBlocks.balefire, 0, 2);
                    if (isCluster) {
                        int meta = this.worldObj.getBlockMetadata(colX, y, colZ);
                        this.worldObj.setBlock(colX, y, colZ, ModBlocks.block_euphemium_cluster, meta, 3);
                    }
                }
                return;
            }
            if (b.getMaterial() != Material.air) {
                this.worldObj.setBlockToAir(colX, y, colZ);
            }
            y--;
        }

        if (this.antimatter && this.worldObj.rand.nextInt(Math.max(1, amplitude)) == 0 && floor > 0) {
            this.worldObj.setBlock(colX, floor, colZ, ModBlocks.volcanic_lava_block, 0, 2);
        } else if (this.worldObj.rand.nextInt(10) == 0 && !this.antimatter) {
            this.worldObj.setBlock(colX, floor + 1, colZ, ModBlocks.balefire, 0, 2);
            Block atFloor = this.worldObj.getBlock(colX, floor, colZ);
            if (atFloor == ModBlocks.block_schrabidium_cluster) {
                int meta = this.worldObj.getBlockMetadata(colX, floor, colZ);
                this.worldObj.setBlock(colX, floor, colZ, ModBlocks.block_euphemium_cluster, meta, 3);
            }
        }

        // Exact NTM-Cursed-Addon MixinExplosionBalefire deposit rule:
        // ONLY Material.ROCK is converted — bedrock turns into unbreakable baleonite_bedrock.
        int depositDepth = 6 * amplitude / radius;
        for (int below = 0; below <= depositDepth; below++) {
            int dy = floor - below;
            if (dy < 0) break;
            Block b = this.worldObj.getBlock(colX, dy, colZ);
            if (b.getMaterial() != Material.rock) continue;
            int baleMeta = Math.max(0, Math.min(5, depositDepth - below));
            Block target = (b == Blocks.bedrock || b == ModBlocks.sellafield_bedrock
                || b == CursedBlocks.baleonite_bedrock) ? CursedBlocks.baleonite_bedrock : CursedBlocks.baleonite;
            this.worldObj.setBlock(colX, dy, colZ, target, baleMeta, 2);
            break;
        }
    }
}
