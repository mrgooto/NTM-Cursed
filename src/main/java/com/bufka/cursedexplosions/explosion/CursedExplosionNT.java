
package com.bufka.cursedexplosions.explosion;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.enchantment.EnchantmentProtection;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.hbm.blocks.ModBlocks;

public class CursedExplosionNT extends Explosion {

    public Set<ExAttrib> attributes = new HashSet<ExAttrib>();

    private Random explosionRNG = new Random();
    private World worldObj;
    protected int resolution = 16;
    public int iterationLimit = -1;
    public int affectedBlockCount;

    public float maxExplosionResistance = -1;

    public final List<ChunkPosition> ignoreBlockPoses = new ArrayList<ChunkPosition>();
    public List<ChunkPosition> fallBlocks;

    public static final List<ExAttrib> nukeAttribs = Arrays.asList(
        new ExAttrib[] { ExAttrib.FIRE, ExAttrib.NOPARTICLE, ExAttrib.NOSOUND, ExAttrib.NODROP, ExAttrib.NOHURT });

    @SuppressWarnings("unchecked")
    public CursedExplosionNT(World world, Entity exploder, double x, double y, double z, float strength,
        List<ChunkPosition> affected, int count) {
        super(world, exploder, x, y, z, strength);
        this.worldObj = world;
        if (affected != null) {
            this.affectedBlockPositions = affected;
        }
        this.affectedBlockCount = count;
    }

    public CursedExplosionNT(World world, Entity exploder, double x, double y, double z, float strength) {
        this(world, exploder, x, y, z, strength, new ArrayList<ChunkPosition>(), 0);
    }

    public CursedExplosionNT addAttrib(ExAttrib attrib) {
        attributes.add(attrib);
        return this;
    }

    public CursedExplosionNT addAllAttrib(List<ExAttrib> attrib) {
        attributes.addAll(attrib);
        return this;
    }

    public CursedExplosionNT overrideResolution(int res) {
        resolution = res;
        return this;
    }

    public void explode() {
        doNTExplosionA();
        doNTExplosionB();
    }

    @SuppressWarnings("unchecked")
    private void doNTExplosionA() {
        float f = this.explosionSize;
        HashSet<ChunkPosition> hashset = new HashSet<ChunkPosition>();
        HashSet<ChunkPosition> ignoreSet = this.ignoreBlockPoses.isEmpty() ? null
            : new HashSet<ChunkPosition>(this.ignoreBlockPoses);
        HashSet<ChunkPosition> hashset2 = has(ExAttrib.DFC_FALL) ? new HashSet<ChunkPosition>() : null;

        List<double[]> rays = createCubeSurfaceRays(this.resolution);

        for (double[] ray : rays) {
            double ratioX = ray[0];
            double ratioY = ray[1];
            double ratioZ = ray[2];
            float power = this.explosionSize * (0.7F + this.worldObj.rand.nextFloat() * 0.6F);
            double curX = this.explosionX;
            double curY = this.explosionY;
            double curZ = this.explosionZ;

            Block lastBlock = Blocks.air;
            Block lastBlock2 = Blocks.air;
            int i = 0;
            for (float weaken = 0.3F; power > 0.0F; power -= weaken * 0.75F) {
                int j1 = MathHelper.floor_double(curX);
                int k1 = MathHelper.floor_double(curY);
                int l1 = MathHelper.floor_double(curZ);
                ChunkPosition pos = new ChunkPosition(j1, k1, l1);
                curX += ratioX * (double) weaken;
                curY += ratioY * (double) weaken;
                curZ += ratioZ * (double) weaken;
                if (ignoreSet != null && ignoreSet.contains(pos)) continue;
                i++;
                if (i > iterationLimit && iterationLimit >= 0) break;

                Block block = this.worldObj.getBlock(j1, k1, l1);

                if (block.getMaterial() != Material.air) {
                    float resistance = this.exploder != null
                        ? this.exploder.func_145772_a(this, this.worldObj, j1, k1, l1, block)
                        : block.getExplosionResistance(
                            this.exploder,
                            worldObj,
                            j1,
                            k1,
                            l1,
                            explosionX,
                            explosionY,
                            explosionZ);
                    if (maxExplosionResistance >= 0 && resistance > maxExplosionResistance * 3f / 5f) power = 0;
                    power -= (resistance + 0.3F) * weaken;
                    if (hashset2 != null && power > 0) {
                        if (lastBlock.getMaterial() == Material.air || lastBlock2.getMaterial() == Material.air) {
                            hashset2.add(pos);
                        } else {
                            lastBlock2 = lastBlock;
                            lastBlock = block;
                            continue;
                        }
                    }
                }

                if (power > 0.0F && block != Blocks.air
                    && (this.exploder == null
                        || this.exploder.func_145774_a(this, this.worldObj, j1, k1, l1, block, power))) {
                    hashset.add(pos);
                }

                lastBlock2 = lastBlock;
                lastBlock = block;
            }
        }

        this.affectedBlockPositions.addAll(hashset);
        this.affectedBlockCount = this.affectedBlockPositions.size();
        if (hashset2 != null) {
            fallBlocks = new ArrayList<ChunkPosition>(hashset2);
        }

        if (!has(ExAttrib.NOHURT)) {
            this.explosionSize *= 2.0F;
            int minX = MathHelper.floor_double(this.explosionX - (double) this.explosionSize - 1.0D);
            int maxX = MathHelper.floor_double(this.explosionX + (double) this.explosionSize + 1.0D);
            int minY = MathHelper.floor_double(this.explosionY - (double) this.explosionSize - 1.0D);
            int maxY = MathHelper.floor_double(this.explosionY + (double) this.explosionSize + 1.0D);
            int minZ = MathHelper.floor_double(this.explosionZ - (double) this.explosionSize - 1.0D);
            int maxZ = MathHelper.floor_double(this.explosionZ + (double) this.explosionSize + 1.0D);
            List list = this.worldObj.getEntitiesWithinAABBExcludingEntity(
                this.exploder,
                AxisAlignedBB.getBoundingBox(minX, minY, minZ, maxX, maxY, maxZ));
            net.minecraftforge.event.ForgeEventFactory
                .onExplosionDetonate(this.worldObj, this, list, this.explosionSize);
            Vec3 vec3 = Vec3.createVectorHelper(this.explosionX, this.explosionY, this.explosionZ);

            for (int i1 = 0; i1 < list.size(); ++i1) {
                Entity entity = (Entity) list.get(i1);
                double d4 = entity.getDistance(this.explosionX, this.explosionY, this.explosionZ)
                    / (double) this.explosionSize;

                if (d4 <= 1.0D) {
                    double curX = entity.posX - this.explosionX;
                    double curY = entity.posY + (double) entity.getEyeHeight() - this.explosionY;
                    double curZ = entity.posZ - this.explosionZ;
                    double d9 = (double) MathHelper.sqrt_double(curX * curX + curY * curY + curZ * curZ);

                    if (d9 != 0.0D) {
                        curX /= d9;
                        curY /= d9;
                        curZ /= d9;
                        double d10 = (double) this.worldObj.getBlockDensity(vec3, entity.boundingBox);
                        double d11 = (1.0D - d4) * d10;
                        entity.attackEntityFrom(
                            setExplosionSource(this),
                            (float) ((int) ((d11 * d11 + d11) / 2.0D * 8.0D * (double) this.explosionSize + 1.0D)));
                        double d8 = d11;
                        if (entity instanceof EntityLivingBase)
                            d8 = EnchantmentProtection.func_92092_a((EntityLivingBase) entity, d11);
                        entity.motionX += curX * d8;
                        entity.motionY += curY * d8;
                        entity.motionZ += curZ * d8;
                        entity.velocityChanged = true;

                        if (entity instanceof EntityPlayer) {
                            this.func_77277_b()
                                .put(
                                    (EntityPlayer) entity,
                                    Vec3.createVectorHelper(curX * d11, curY * d11, curZ * d11));
                        }
                    }
                }
            }

            this.explosionSize = f;
        }
    }

    private void spawnEffectParticle(String name, double x, double y, double z, double vx, double vy, double vz) {
        if (!worldObj.isRemote && worldObj instanceof WorldServer) {
            ((WorldServer) worldObj).func_147487_a(name, x, y, z, 1, vx, vy, vz, 0.0D);
        } else if (worldObj.isRemote) {
            this.worldObj.spawnParticle(name, x, y, z, vx, vy, vz);
        }
    }

    @SuppressWarnings("unchecked")
    private void doNTExplosionB() {
        if (!has(ExAttrib.NOSOUND)) this.worldObj.playSoundEffect(
            this.explosionX,
            this.explosionY,
            this.explosionZ,
            "random.explode",
            4.0F,
            (1.0F + (this.worldObj.rand.nextFloat() - this.worldObj.rand.nextFloat()) * 0.2F) * 0.7F);

        if (!has(ExAttrib.NOPARTICLE)) {
            if (this.explosionSize >= 2.0F) {
                spawnEffectParticle(
                    "hugeexplosion",
                    this.explosionX,
                    this.explosionY,
                    this.explosionZ,
                    1.0D,
                    0.0D,
                    0.0D);
            } else {
                spawnEffectParticle(
                    "largeexplode",
                    this.explosionX,
                    this.explosionY,
                    this.explosionZ,
                    1.0D,
                    0.0D,
                    0.0D);
            }
        }

        if (!worldObj.isRemote && has(ExAttrib.DFC_FALL) && fallBlocks != null && !fallBlocks.isEmpty()) {
            HashSet<ChunkPosition> fallSet = new HashSet<ChunkPosition>(fallBlocks);
            List<ChunkPosition> toFall = new ArrayList<ChunkPosition>();
            List<ChunkPosition> toDestroy = new ArrayList<ChunkPosition>();

            // Фаза 1: вычисляем до изменения мира (без гонки порядка и за O(N))
            for (ChunkPosition pos : fallBlocks) {
                Block bluk = worldObj.getBlock(pos.chunkPosX, pos.chunkPosY, pos.chunkPosZ);
                if (bluk.getMaterial() == Material.air) continue;
                int meta = worldObj.getBlockMetadata(pos.chunkPosX, pos.chunkPosY, pos.chunkPosZ);

                boolean canFall = true;
                ChunkPosition checkPos = pos;
                while (checkPos.chunkPosY > 0) {
                    if (!fallSet.contains(checkPos)) {
                        canFall = false;
                        break;
                    }
                    if (worldObj.getBlock(checkPos.chunkPosX, checkPos.chunkPosY - 1, checkPos.chunkPosZ)
                        .getMaterial()
                        .isReplaceable()) {
                        break;
                    }
                    checkPos = new ChunkPosition(checkPos.chunkPosX, checkPos.chunkPosY - 1, checkPos.chunkPosZ);
                }

                if (canFall && bluk.isNormalCube()
                    && bluk.getMaterial()
                        .isOpaque()
                    && bluk.renderAsNormalBlock()
                    && !bluk.hasTileEntity(meta)
                    && !(bluk instanceof net.minecraft.block.ITileEntityProvider)
                    && worldObj.rand.nextInt(5) > 0) {
                    toFall.add(pos);
                } else {
                    toDestroy.add(pos);
                }
            }

            // Фаза 2: применяем изменения
            for (ChunkPosition pos : toFall) {
                Block bluk = worldObj.getBlock(pos.chunkPosX, pos.chunkPosY, pos.chunkPosZ);
                int meta = worldObj.getBlockMetadata(pos.chunkPosX, pos.chunkPosY, pos.chunkPosZ);
                if (bluk.getMaterial() != Material.air) {
                    worldObj.setBlockToAir(pos.chunkPosX, pos.chunkPosY, pos.chunkPosZ);
                    EntityFallingBlock fallingBlock = new EntityFallingBlock(
                        worldObj,
                        pos.chunkPosX + 0.5,
                        pos.chunkPosY,
                        pos.chunkPosZ + 0.5,
                        bluk,
                        meta);
                    fallingBlock.field_145812_b = 1;
                    worldObj.spawnEntityInWorld(fallingBlock);
                }
            }
            for (ChunkPosition pos : toDestroy) {
                Block bluk = worldObj.getBlock(pos.chunkPosX, pos.chunkPosY, pos.chunkPosZ);
                if (bluk.getMaterial() != Material.air) {
                    bluk.onBlockExploded(worldObj, pos.chunkPosX, pos.chunkPosY, pos.chunkPosZ, this);
                }
            }
        }

        if (!has(ExAttrib.DFC_FALL)) {
            if (!has(ExAttrib.NOPARTICLE)) {
                int particleCount = Math.min(300, this.affectedBlockCount);
                for (int l = 0; l < particleCount; ++l) {
                    Vec3 v = Vec3.createVectorHelper(
                        this.worldObj.rand.nextFloat() - 0.5,
                        this.worldObj.rand.nextFloat() - 0.5,
                        this.worldObj.rand.nextFloat() - 0.5);
                    double len = v.lengthVector();
                    if (len < 1e-6) continue;
                    double inv = (this.explosionSize * this.worldObj.rand.nextFloat()) / len;
                    double d0 = this.explosionX + v.xCoord * inv;
                    double d1 = this.explosionY + v.yCoord * inv;
                    double d2 = this.explosionZ + v.zCoord * inv;
                    double d3 = v.xCoord;
                    double d4 = v.yCoord;
                    double d5 = v.zCoord;
                    double d6 = (double) MathHelper.sqrt_double(d3 * d3 + d4 * d4 + d5 * d5);
                    d3 /= d6;
                    d4 /= d6;
                    d5 /= d6;
                    double d7 = 0.5D / (d6 / (double) this.explosionSize + 0.1D);
                    d7 *= (double) (this.worldObj.rand.nextFloat() * this.worldObj.rand.nextFloat() + 0.3F);
                    d3 *= d7;
                    d4 *= d7;
                    d5 *= d7;
                    if (this.worldObj.isAirBlock(
                        MathHelper.floor_double(d0),
                        MathHelper.floor_double(d1),
                        MathHelper.floor_double(d2))) {
                        spawnEffectParticle(
                            "explode",
                            (d0 + this.explosionX) / 2.0D,
                            (d1 + this.explosionY) / 2.0D,
                            (d2 + this.explosionZ) / 2.0D,
                            d3,
                            d4,
                            d5);
                        spawnEffectParticle("smoke", d0, d1, d2, d3, d4, d5);
                    }
                }
            }

            Iterator<ChunkPosition> iterator = this.affectedBlockPositions.iterator();
            while (iterator.hasNext()) {
                ChunkPosition chunkposition = iterator.next();
                int i = chunkposition.chunkPosX;
                int j = chunkposition.chunkPosY;
                int k = chunkposition.chunkPosZ;
                Block block = this.worldObj.getBlock(i, j, k);

                if (!worldObj.isRemote && block.getMaterial() != Material.air) {
                    if (block.canDropFromExplosion(this) && !has(ExAttrib.NODROP)) {
                        float chance = has(ExAttrib.ALLDROP) ? 1.0F : (1.0F / Math.max(1.0F, this.explosionSize));
                        block.dropBlockAsItemWithChance(
                            this.worldObj,
                            i,
                            j,
                            k,
                            this.worldObj.getBlockMetadata(i, j, k),
                            chance,
                            0);
                    }

                    block.onBlockExploded(this.worldObj, i, j, k, this);

                    if (block.isNormalCube()) {
                        if (has(ExAttrib.DIGAMMA)) {
                            this.worldObj.setBlock(i, j, k, ModBlocks.ash_digamma);
                            if (this.explosionRNG.nextInt(5) == 0 && this.worldObj.getBlock(i, j + 1, k) == Blocks.air)
                                this.worldObj.setBlock(i, j + 1, k, ModBlocks.fire_digamma);
                        } else if (has(ExAttrib.DIGAMMA_CIRCUIT)) {
                            if (i % 3 == 0 && k % 3 == 0) {
                                this.worldObj.setBlock(i, j, k, ModBlocks.pribris_digamma);
                            } else if ((i % 3 == 0 || k % 3 == 0) && this.explosionRNG.nextBoolean()) {
                                this.worldObj.setBlock(i, j, k, ModBlocks.pribris_digamma);
                            } else {
                                this.worldObj.setBlock(i, j, k, ModBlocks.ash_digamma);
                                if (this.explosionRNG.nextInt(5) == 0
                                    && this.worldObj.getBlock(i, j + 1, k) == Blocks.air)
                                    this.worldObj.setBlock(i, j + 1, k, ModBlocks.fire_digamma);
                            }
                        } else if (has(ExAttrib.LAVA_V)) {
                            this.worldObj.setBlock(i, j, k, ModBlocks.volcanic_lava_block);
                        }
                    }
                }
            }

            if (!worldObj.isRemote && (has(ExAttrib.FIRE) || has(ExAttrib.BALEFIRE) || has(ExAttrib.LAVA))) {
                iterator = this.affectedBlockPositions.iterator();
                while (iterator.hasNext()) {
                    ChunkPosition chunkposition = iterator.next();
                    int i = chunkposition.chunkPosX;
                    int j = chunkposition.chunkPosY;
                    int k = chunkposition.chunkPosZ;
                    Block block = this.worldObj.getBlock(i, j, k);
                    Block block1 = this.worldObj.getBlock(i, j - 1, k);

                    boolean shouldReplace = has(ExAttrib.ALLMOD) || this.explosionRNG.nextInt(3) == 0;
                    if (block.getMaterial() == Material.air && block1.func_149730_j() && shouldReplace) {
                        if (has(ExAttrib.FIRE)) this.worldObj.setBlock(i, j, k, Blocks.fire);
                        else if (has(ExAttrib.BALEFIRE)) this.worldObj.setBlock(i, j, k, ModBlocks.balefire);
                        else if (has(ExAttrib.LAVA)) this.worldObj.setBlock(i, j, k, Blocks.flowing_lava);
                    }
                }
            }
        }
    }

    private static DamageSource setExplosionSource(Explosion explosion) {
        return explosion != null && explosion.getExplosivePlacedBy() != null
            ? (new EntityDamageSource("explosion.player", explosion.getExplosivePlacedBy())).setExplosion()
            : (new DamageSource("explosion")).setExplosion();
    }

    @Override
    public EntityLivingBase getExplosivePlacedBy() {
        return this.exploder == null ? null
            : (this.exploder instanceof EntityTNTPrimed ? ((EntityTNTPrimed) this.exploder).getTntPlacedBy()
                : (this.exploder instanceof EntityLivingBase ? (EntityLivingBase) this.exploder : null));
    }

    public boolean has(ExAttrib attrib) {
        return this.attributes.contains(attrib);
    }

    private static List<double[]> createCubeSurfaceRays(int resolution) {
        List<double[]> dirs = new ArrayList<double[]>();
        if (resolution < 2) {
            dirs.add(new double[] { 1, 0, 0 });
            return dirs;
        }
        for (int i = 0; i < resolution; ++i) {
            for (int j = 0; j < resolution; ++j) {
                for (int k = 0; k < resolution; ++k) {
                    if (i == 0 || i == resolution - 1
                        || j == 0
                        || j == resolution - 1
                        || k == 0
                        || k == resolution - 1) {
                        double d0 = (double) ((float) i / ((float) resolution - 1.0F) * 2.0F - 1.0F);
                        double d1 = (double) ((float) j / ((float) resolution - 1.0F) * 2.0F - 1.0F);
                        double d2 = (double) ((float) k / ((float) resolution - 1.0F) * 2.0F - 1.0F);
                        double dist = Math.sqrt(d0 * d0 + d1 * d1 + d2 * d2);
                        if (dist < 1e-6) continue;
                        dirs.add(new double[] { d0 / dist, d1 / dist, d2 / dist });
                    }
                }
            }
        }
        return dirs;
    }

    public static enum ExAttrib {
        FIRE,
        BALEFIRE,
        DIGAMMA,
        DIGAMMA_CIRCUIT,
        LAVA,
        LAVA_V,
        ALLMOD,
        ALLDROP,
        NODROP,
        NOPARTICLE,
        NOSOUND,
        NOHURT,
        DFC_FALL
    }
}
