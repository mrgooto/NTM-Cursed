// SPDX-FileCopyrightText: 2020-2021 Drillgon200 <drillgon200@gmail.com>
// SPDX-FileCopyrightText: 2025 Leafia
// SPDX-FileCopyrightText: 2026 xlzv
// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-FileCopyrightText: 2026 bufka2011 (1.7.10 port)
// SPDX-License-Identifier: LGPL-3.0-only

package com.bufka.cursedexplosions.explosion;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.hbm.blocks.ModBlocks;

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

/**
 * Порт LCEExplosionNT из NTM-Cursed-Addon (modules/lgpl-code, LGPL-3.0)
 * на Minecraft 1.7.10 / NTM Space (HBM-NTM 1.0.27).
 *
 * Отличия от 1.12.2-оригинала — только платформенное API:
 *  - BlockPos → ChunkPosition (1.7.10);
 *  - IBlockState → Block + getBlockMetadata (1.7.10);
 *  - SoundEvents.ENTITY_GENERIC_EXPLODE + SoundCategory → "random.explode" (1.7.10);
 *  - EnumParticleTypes.EXPLOSION_HUGE → "hugeexplosion" (строковые частицы 1.7.10);
 *  - getBlockDensity(Vec3d,...) → getBlockDensity(Vec3,...);
 *  - EntityFallingBlock(world, x, y, z, state) → EntityFallingBlock(world, x, y, z, block, meta);
 *  - CubeSurfaceRays (Leafia dev utils) → равномерная сетка точек на поверхности куба
 *    (тот же принцип, что в ExplosionNT из NTM, шаг 3 луча на позицию сохранён).
 */
public class CursedExplosionNT extends Explosion {

	public Set<ExAttrib> attributes = new HashSet();

	private Random explosionRNG = new Random();
	private World worldObj;
	protected int resolution = 16;
	public float explosionSize;
	public double explosionX;
	public double explosionY;
	public double explosionZ;
	public Entity exploder;
	public int iterationLimit = -1;
	public int affectedBlockCount;

	public float maxExplosionResistance = -1;

	/** Список позиций блоков, затронутых взрывом */
	public final List<ChunkPosition> affectedBlockPositions;

	/** Позиции, которые лучи должны игнорировать (например, каркас здания) */
	public final List<ChunkPosition> ignoreBlockPoses = new ArrayList();

	/** Позиции блоков, превращающихся в падающие (атрибут DFC_FALL) */
	public List<ChunkPosition> fallBlocks;

	public static final List<ExAttrib> nukeAttribs = Arrays.asList(new ExAttrib[] { ExAttrib.FIRE, ExAttrib.NOPARTICLE, ExAttrib.NOSOUND, ExAttrib.NODROP, ExAttrib.NOHURT });

	public CursedExplosionNT(World world, Entity exploder, double x, double y, double z, float strength, List<ChunkPosition> affected, int count) {
		super(world, exploder, x, y, z, strength);
		this.worldObj = world;
		this.explosionSize = strength;
		this.explosionX = x;
		this.explosionY = y;
		this.explosionZ = z;
		this.exploder = exploder;
		this.affectedBlockPositions = affected;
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

	/**
	 * Фаза A: прогон лучей по поверхности куба, сбор разрушаемых позиций
	 * и урон сущностям (как в doExplosionA у ванилы, но с атрибутами).
	 */
	private void doNTExplosionA() {
		float f = this.explosionSize;
		HashSet<ChunkPosition> hashset = new HashSet();
		int endX;
		int endY;
		int endZ;
		double curX;
		double curY;
		double curZ;
		HashSet<ChunkPosition> hashset2 = null;
		if (has(ExAttrib.DFC_FALL))
			hashset2 = new HashSet<>();

		// Равномерные направления лучей из точек на поверхности куба разрешения resolution.
		// Аналог CubeSurfaceRays.create(resolution) из Leafia dev utils (1.12.2).
		List<double[]> rays = createCubeSurfaceRays(this.resolution);

		// 1.12.2-оригинал обходит rayDirections[] с шагом 3 (x,y,z подряд) —
		// здесь массив направлений уже разбит по тройкам, поэтому шаг 1.
		for (double[] ray : rays) {
			double ratioX = ray[0];
			double ratioY = ray[1];
			double ratioZ = ray[2];
			float power = this.explosionSize * (0.7F + this.worldObj.rand.nextFloat() * 0.6F);
			curX = this.explosionX;
			curY = this.explosionY;
			curZ = this.explosionZ;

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
				if (ignoreBlockPoses.contains(pos))
					continue;
				i++;
				if (i > iterationLimit && iterationLimit >= 0)
					break;

				Block block = this.worldObj.getBlock(j1, k1, l1);

				if (block.getMaterial() != Material.air) {
					float resistance = this.exploder != null
							? this.exploder.func_145772_a(this, this.worldObj, j1, k1, l1, block)
							: block.getExplosionResistance(this.exploder, worldObj, j1, k1, l1, explosionX, explosionY, explosionZ);
					if (maxExplosionResistance >= 0 && resistance > maxExplosionResistance * 3f / 5f)
						power = 0;
					power -= (resistance + 0.3F) * weaken;
					if (has(ExAttrib.DFC_FALL) && power > 0) {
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
						&& (this.exploder == null || this.exploder.func_145774_a(this, this.worldObj, j1, k1, l1, block, power))) {
					hashset.add(pos);
				}

				lastBlock2 = lastBlock;
				lastBlock = block;
			}
		}

		this.affectedBlockPositions.addAll(hashset);
		if (has(ExAttrib.DFC_FALL)) {
			fallBlocks = new ArrayList<>();
			fallBlocks.addAll(hashset2);
		}

		if (!has(ExAttrib.NOHURT)) {

			this.explosionSize *= 2.0F;
			endX = MathHelper.floor_double(this.explosionX - (double) this.explosionSize - 1.0D);
			endY = MathHelper.floor_double(this.explosionX + (double) this.explosionSize + 1.0D);
			endZ = MathHelper.floor_double(this.explosionY - (double) this.explosionSize - 1.0D);
			int i2 = MathHelper.floor_double(this.explosionY + (double) this.explosionSize + 1.0D);
			int l = MathHelper.floor_double(this.explosionZ - (double) this.explosionSize - 1.0D);
			int j2 = MathHelper.floor_double(this.explosionZ + (double) this.explosionSize + 1.0D);
			List list = this.worldObj.getEntitiesWithinAABBExcludingEntity(this.exploder,
					AxisAlignedBB.getBoundingBox((double) endX, (double) endZ, (double) l, (double) endY, (double) i2, (double) j2));
			net.minecraftforge.event.ForgeEventFactory.onExplosionDetonate(this.worldObj, this, list, this.explosionSize);
			Vec3 vec3 = Vec3.createVectorHelper(this.explosionX, this.explosionY, this.explosionZ);

			for (int i1 = 0; i1 < list.size(); ++i1) {
				Entity entity = (Entity) list.get(i1);
				double d4 = entity.getDistance(this.explosionX, this.explosionY, this.explosionZ) / (double) this.explosionSize;

				if (d4 <= 1.0D) {
					curX = entity.posX - this.explosionX;
					curY = entity.posY + (double) entity.getEyeHeight() - this.explosionY;
					curZ = entity.posZ - this.explosionZ;
					double d9 = (double) MathHelper.sqrt_double(curX * curX + curY * curY + curZ * curZ);

					if (d9 != 0.0D) {
						curX /= d9;
						curY /= d9;
						curZ /= d9;
						double d10 = (double) this.worldObj.getBlockDensity(vec3, entity.boundingBox);
						double d11 = (1.0D - d4) * d10;
						entity.attackEntityFrom(setExplosionSource(this),
								(float) ((int) ((d11 * d11 + d11) / 2.0D * 8.0D * (double) this.explosionSize + 1.0D)));
						double d8 = d11;
						if (entity instanceof EntityLivingBase)
							d8 = EnchantmentProtection.func_92092_a((EntityLivingBase) entity, d11);
						entity.motionX += curX * d8;
						entity.motionY += curY * d8;
						entity.motionZ += curZ * d8;

						if (entity instanceof EntityPlayer) {
							this.field_77287_j.put((EntityPlayer) entity, Vec3.createVectorHelper(curX * d11, curY * d11, curZ * d11));
						}
					}
				}
			}

			this.explosionSize = f;
		}
	}

	/**
	 * Фаза B: звук, частицы, разрушение блоков, падающие блоки (DFC_FALL),
	 * замена блоков на золу/огонь/лаву (DIGAMMA/BALEFIRE/LAVA/FIRE).
	 */
	private void doNTExplosionB() {
		if (!has(ExAttrib.NOSOUND))
			this.worldObj.playSoundEffect(this.explosionX, this.explosionY, this.explosionZ, "random.explode", 4.0F,
					(1.0F + (this.worldObj.rand.nextFloat() - this.worldObj.rand.nextFloat()) * 0.2F) * 0.7F);

		if (!has(ExAttrib.NOPARTICLE)) {
			if (this.explosionSize >= 2.0F) {
				this.worldObj.spawnParticle("hugeexplosion", this.explosionX, this.explosionY, this.explosionZ, 1.0D, 0.0D, 0.0D);
			} else {
				this.worldObj.spawnParticle("largeexplode", this.explosionX, this.explosionY, this.explosionZ, 1.0D, 0.0D, 0.0D);
			}
		}

		Iterator<ChunkPosition> iterator;
		ChunkPosition chunkposition;
		int i;
		int j;
		int k;
		Block block;
		if (!worldObj.isRemote) {
			if (has(ExAttrib.DFC_FALL) && fallBlocks != null) {
				for (ChunkPosition pos : fallBlocks) {
					Block bluk = worldObj.getBlock(pos.chunkPosX, pos.chunkPosY, pos.chunkPosZ);
					int meta = worldObj.getBlockMetadata(pos.chunkPosX, pos.chunkPosY, pos.chunkPosZ);
					boolean destroy = false;
					boolean canFall = true;
					ChunkPosition checkPos = pos;
					while (true) {
						if (!fallBlocks.contains(checkPos)) {
							canFall = false;
							break;
						}
						if (worldObj.getBlock(checkPos.chunkPosX, checkPos.chunkPosY - 1, checkPos.chunkPosZ).getMaterial().isReplaceable())
							break;
						else {
							checkPos = new ChunkPosition(checkPos.chunkPosX, checkPos.chunkPosY - 1, checkPos.chunkPosZ);
						}
					}
					if (canFall) {
						if (bluk.isNormalCube() && bluk.getMaterial().isOpaque() && bluk.renderAsNormalBlock()) {
							// «сплошной видимый куб» — аналог LeafiaUtil.isSolidVisibleCube
							if (bluk instanceof net.minecraft.block.ITileEntityProvider)
								destroy = true;
							else {
								if (worldObj.rand.nextInt(5) > 0) {
									worldObj.setBlockToAir(pos.chunkPosX, pos.chunkPosY, pos.chunkPosZ);
									EntityFallingBlock fallingBlock = new EntityFallingBlock(worldObj,
											pos.chunkPosX + 0.5, pos.chunkPosY, pos.chunkPosZ + 0.5, bluk, meta);
									fallingBlock.fallTime = 1; // fallTime (MCP-имя в 1.7.10)
									worldObj.spawnEntityInWorld(fallingBlock);
								} else
									destroy = true;
							}
						} else destroy = true;
					} else
						destroy = true;
					if (destroy)
						worldObj.setBlockToAir(pos.chunkPosX, pos.chunkPosY, pos.chunkPosZ);
				}
			}
		}
		if (!has(ExAttrib.DFC_FALL)) {
			if (!has(ExAttrib.NOPARTICLE)) {
				for (int l = 0; l < Math.min(3000, this.affectedBlockCount); ++l) { // lag :/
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
					if (this.worldObj.isAirBlock(MathHelper.floor_double(d0), MathHelper.floor_double(d1), MathHelper.floor_double(d2))) {
						this.worldObj.spawnParticle("explode",
								(d0 + this.explosionX * 1.0D) / 2.0D,
								(d1 + this.explosionY * 1.0D) / 2.0D,
								(d2 + this.explosionZ * 1.0D) / 2.0D, d3, d4, d5);
						this.worldObj.spawnParticle("smoke", d0, d1, d2, d3, d4, d5);
					}
				}
			}
			iterator = this.affectedBlockPositions.iterator();
			while (iterator.hasNext()) {
				chunkposition = iterator.next();
				i = chunkposition.chunkPosX;
				j = chunkposition.chunkPosY;
				k = chunkposition.chunkPosZ;
				block = this.worldObj.getBlock(i, j, k);

				if (!worldObj.isRemote) {
					if (block.getMaterial() != Material.air) {
						if (block.canDropFromExplosion(this) && !has(ExAttrib.NODROP)) {
							float chance = 1.0F;

							if (!has(ExAttrib.ALLDROP))
								chance = 1.0F / this.explosionSize;

							block.dropBlockAsItemWithChance(this.worldObj, i, j, k,
									this.worldObj.getBlockMetadata(i, j, k), chance, 0);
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

									if (this.explosionRNG.nextInt(5) == 0 && this.worldObj.getBlock(i, j + 1, k) == Blocks.air)
										this.worldObj.setBlock(i, j + 1, k, ModBlocks.fire_digamma);
								}
							} else if (has(ExAttrib.LAVA_V)) {
								this.worldObj.setBlock(i, j, k, ModBlocks.volcanic_lava_block);
							}
						}
					}
				}
			}
			if (!worldObj.isRemote) {
				if (has(ExAttrib.FIRE) || has(ExAttrib.BALEFIRE) || has(ExAttrib.LAVA)) {
					iterator = this.affectedBlockPositions.iterator();

					while (iterator.hasNext()) {
						chunkposition = iterator.next();
						i = chunkposition.chunkPosX;
						j = chunkposition.chunkPosY;
						k = chunkposition.chunkPosZ;
						block = this.worldObj.getBlock(i, j, k);
						Block block1 = this.worldObj.getBlock(i, j - 1, k);

						boolean shouldReplace = true;

						if (!has(ExAttrib.ALLMOD))
							shouldReplace = this.explosionRNG.nextInt(3) == 0;

						if (block.getMaterial() == Material.air && block1.func_149730_j() && shouldReplace) {
							if (has(ExAttrib.FIRE))
								this.worldObj.setBlock(i, j, k, Blocks.fire);
							else if (has(ExAttrib.BALEFIRE))
								this.worldObj.setBlock(i, j, k, ModBlocks.balefire);
							else if (has(ExAttrib.LAVA))
								this.worldObj.setBlock(i, j, k, Blocks.flowing_lava);
						}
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

	public EntityLivingBase getExplosivePlacedBy() {
		return this.exploder == null ? null
				: (this.exploder instanceof EntityTNTPrimed ? ((EntityTNTPrimed) this.exploder).getTntPlacedBy()
						: (this.exploder instanceof EntityLivingBase ? (EntityLivingBase) this.exploder : null));
	}

	// unconventional name, sure, but it's short
	public boolean has(ExAttrib attrib) {
		return this.attributes.contains(attrib);
	}

	/**
	 * Равномерная сетка направлений по поверхности куба — замена
	 * com.leafia.dev.math.CubeSurfaceRays.create(resolution).
	 * Возвращает список троек {x,y,z} единичных векторов.
	 */
	private static List<double[]> createCubeSurfaceRays(int resolution) {
		List<double[]> dirs = new ArrayList<>();
		if (resolution < 2) {
			dirs.add(new double[] { 1, 0, 0 });
			return dirs;
		}
		for (int i = 0; i < resolution; ++i) {
			for (int j = 0; j < resolution; ++j) {
				for (int k = 0; k < resolution; ++k) {
					if (i == 0 || i == resolution - 1 || j == 0 || j == resolution - 1 || k == 0 || k == resolution - 1) {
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

	// this solution is a bit hacky but in the end easier to work with
	public static enum ExAttrib {
		FIRE,		// classic vanilla fire explosion
		BALEFIRE,	// same with but with balefire
		DIGAMMA,
		DIGAMMA_CIRCUIT,
		LAVA,		// again the same thing but lava
		LAVA_V,		// again the same thing but volcaniclava
		ALLMOD,		// block placer attributes like fire are applied for all destroyed blocks
		ALLDROP,	// miner TNT!
		NODROP,		// the opposite
		NOPARTICLE,
		NOSOUND,
		NOHURT,
		DFC_FALL
	}
}
