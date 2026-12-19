// SPDX-FileCopyrightText: 2024 Alcater <alcater.fallout4@gmail.com>
// SPDX-FileCopyrightText: 2025-2026 Leafia
// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-FileCopyrightText: 2026 bufka2011 (1.7.10 port)
// SPDX-License-Identifier: LGPL-3.0-only
package com.bufka.cursedexplosions.torex;

import java.util.ArrayList;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.hbm.util.TrackerUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public class CursedTorex extends Entity {

    private static final int DW_SCALE = 25;
    private static final int DW_TYPE = 26;

    public static final float animationSpeedShk = 6;
    public static final float animationSpeedGeneral = 3f;

    public static final int firstCondenseHeight = 130;
    public static final int secondCondenseHeight = 170;
    public static final int blastWaveHeadstart = 5;
    public static final int maxCloudlets = 20_000;

    // Nuke colors
    public static final double nr1 = 2.5;
    public static final double ng1 = 1.3;
    public static final double nb1 = 0.4;
    public static final double nr2 = 0.1;
    public static final double ng2 = 0.075;
    public static final double nb2 = 0.05;

    // Balefire colors
    public static final double br1 = 1;
    public static final double bg1 = 2;
    public static final double bb1 = 0.5;
    public static final double br2 = 0.1;
    public static final double bg2 = 0.1;
    public static final double bb2 = 0.1;

    public double coreHeight = 3;
    public double convectionHeight = 3;
    public double torusWidth = 3;
    public double rollerSize = 1;
    public double heat = 1;
    public double heatScaled = 1;
    public double scaleCurrent = 0;
    public double scaleGrow = 0;

    public double lastSpawnY = -1;
    public float stemDensity = 1.0F;
    public ArrayList<Cloudlet> cloudlets = new ArrayList<Cloudlet>();

    public double initPosX;
    public double initPosY;
    public double initPosZ;
    public int maxAge = 1000;
    public float humidity = -1;
    public boolean reachedPlayer = false;
    public boolean sound = true;
    public boolean valid = false;
    int subt = 0;
    public boolean calculationFinished = true;

    public CursedTorex(World world) {
        super(world);
        this.valid = true;
        this.setSize(20F, 40F);
        this.isImmuneToFire = true;
        this.ignoreFrustumCheck = true;
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(DW_SCALE, Float.valueOf(1.0F));
        this.dataWatcher.addObject(DW_TYPE, Byte.valueOf((byte) 0));
    }

    public boolean isValid() {
        return valid;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound nbt) {
        if (nbt.hasKey("scale")) setScale(nbt.getFloat("scale"));
        if (nbt.hasKey("type")) this.dataWatcher.updateObject(DW_TYPE, Byte.valueOf(nbt.getByte("type")));
        if (nbt.hasKey("sound")) sound = nbt.getBoolean("sound");
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound nbt) {
        nbt.setFloat("scale", this.dataWatcher.getWatchableObjectFloat(DW_SCALE));
        nbt.setByte("type", this.dataWatcher.getWatchableObjectByte(DW_TYPE));
        nbt.setBoolean("sound", this.sound);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double distance) {
        return true;
    }

    float animTick = 0;
    int animTickI = 0;

    @Override
    public void onUpdate() {
        this.motionX = 0;
        this.motionY = 0;
        this.motionZ = 0;
        if (worldObj.isRemote && !valid) {
            this.setDead();
            return;
        }
        if (worldObj.isRemote) {
            animTick = this.ticksExisted * animationSpeedGeneral;
            animTickI = (int) animTick;
            double s = this.getScale();
            double cs = 1.5;
            if (this.ticksExisted == 1) this.setScale((float) s);
            if (humidity == -1) {
                humidity = worldObj
                    .getBiomeGenForCoords((int) Math.floor(initPosX), (int) Math.floor(initPosZ)).rainfall;
            }
            if (lastSpawnY == -1) {
                lastSpawnY = initPosY - 3;
            }
            int spawnTarget = Math
                .max(worldObj.getHeightValue((int) Math.floor(initPosX), (int) Math.floor(initPosZ)) - 3, 1);
            double moveSpeed = 0.5D;
            if (Math.abs(spawnTarget - lastSpawnY) < moveSpeed) {
                lastSpawnY = spawnTarget;
            } else {
                lastSpawnY += moveSpeed * Math.signum(spawnTarget - lastSpawnY);
            }

            // spawn mush clouds
            double range = (torusWidth - rollerSize) * 0.5;
            double simSpeed = getSimulationSpeed();
            int lifetime = Math.min(
                (int) Math.pow(Math.min(this.ticksExisted, 1200), 2) + 200,
                (maxAge + subt) - this.ticksExisted + 200);
            boolean doSpawn = worldObj.rand
                .nextInt(Math.max(0, (int) Math.floor(1 / Math.max(simSpeed, 0.001) - 0.25)) + 1) == 0;
            int stemBase = doSpawn ? (int) (Math.ceil(simSpeed - 0.1) * 2 * (getType() == 3 ? 5 : 1)) : 0;
            int stemCount = getType() == 3 ? stemBase : (int) Math.ceil(stemBase * stemDensity);
            for (int i = 0; i < stemCount; i++) {
                if (cloudlets.size() >= maxCloudlets) break;
                if (getType() != 3) {
                    double spread = stemDensity > 1.0F ? range * 0.72D : range;
                    double x = initPosX + rand.nextGaussian() * spread;
                    double z = initPosZ + rand.nextGaussian() * spread;
                    double yOffset = stemDensity > 1.0F ? rand.nextDouble() * Math.max(1.5D, s * 4.5D) : 0.0D;
                    Cloudlet cloud = new Cloudlet(
                        x,
                        lastSpawnY + yOffset,
                        z,
                        (float) (rand.nextDouble() * 2D * Math.PI),
                        0,
                        lifetime);
                    float scaleBoost = stemDensity > 1.0F ? 1.25F : 1.0F;
                    cloud.setScale(
                        (float) ((Math.sqrt(s) * 3 + scaleCurrent * s) * scaleBoost),
                        (float) ((Math.sqrt(s) * 3 + scaleGrow * animationSpeedGeneral * cs * s) * scaleBoost),
                        (float) ((Math.sqrt(s) * 3 + scaleGrow * cs * s) * scaleBoost));
                    cloudlets.add(cloud);
                } else {
                    SequencedCloudlet cloud = new SequencedCloudlet(
                        rand.nextDouble() * Math.PI * 2,
                        initPosX,
                        initPosY,
                        initPosZ,
                        (float) (rand.nextDouble() * 2D * Math.PI),
                        0,
                        (int) ((3.14 * 2) / 4 * 20 * 4));
                    cloud.setScale(
                        (float) (Math.sqrt(s) * 3 + scaleCurrent * s) / 2,
                        (float) (Math.sqrt(s) * 3 + scaleGrow * animationSpeedGeneral * cs * s) / 2,
                        (float) (Math.sqrt(s) * 3 + scaleGrow * cs * s) / 2);
                    cloud.type = TorexType.ENDOTHERMIC;
                    cloud.param0 = rand.nextDouble() + 0.75;
                    cloudlets.add(cloud);
                }
            }

            if (getType() == 3) {
                int pillarCount = doSpawn ? (int) (Math.ceil(simSpeed - 0.1) * 2 * 6) : 0;
                for (int i = 0; i < pillarCount; i++) {
                    if (cloudlets.size() >= maxCloudlets) break;
                    SequencedCloudlet cloud = new SequencedCloudlet(
                        rand.nextDouble() * Math.PI * 2,
                        initPosX,
                        initPosY,
                        initPosZ,
                        (float) (rand.nextDouble() * 2D * Math.PI),
                        0,
                        (int) ((Math.sqrt(s) * 3 + scaleCurrent * s) * 15 + 25));
                    cloud.setScale((float) (Math.sqrt(s) * 3 + scaleCurrent * s), 0);
                    cloud.type = TorexType.ENDOTHERMIC_PILLAR;
                    cloud.param0 = rand.nextDouble() * 0.15 + 0.6;
                    cloud.param1 = rand.nextDouble() * 0.75 + 0.5;
                    cloudlets.add(cloud);
                }
            }

            if (this.ticksExisted < 120 * s) {
                worldObj.lastLightningBolt = 2;
            }

            double tickOffset = getScale() * 15 * 3.65;
            double ticksExistedO = ticksExisted - tickOffset;
            int animTickIO = animTickI - (int) tickOffset;

            // spawn shock clouds
            if (this.ticksExisted * animationSpeedShk < 150 + tickOffset * animationSpeedShk
                && this.ticksExisted > tickOffset) {
                int cloudCount = Math.min((int) (ticksExistedO * animationSpeedShk) * 2, 300);
                int shockLife = Math.max(400 - (int) (ticksExistedO * animationSpeedShk) * 20, 50);
                for (int i = 0; i < cloudCount; i++) {
                    if (cloudlets.size() >= maxCloudlets) break;
                    Vec3 vec = Vec3
                        .createVectorHelper((ticksExistedO + rand.nextDouble() * 2) * 1.5 * animationSpeedShk, 0, 0);
                    float rot = (float) (Math.PI * 2 * rand.nextDouble());
                    vec.rotateAroundY(rot);
                    this.cloudlets.add(
                        new Cloudlet(
                            vec.xCoord + initPosX,
                            worldObj.getHeightValue((int) (vec.xCoord + initPosX) + 1, (int) (vec.zCoord + initPosZ)),
                            vec.zCoord + initPosZ,
                            rot,
                            0,
                            shockLife,
                            TorexType.SHOCK).setScale((float) s * 5F * 2, (float) s * 2F * 2)
                                .setMotion(clamp(0.25 * (int) (ticksExistedO * animationSpeedShk) - 5, 0, 1)));
                }
            }

            // spawn ring clouds
            if (this.ticksExisted < 200 && getType() != 3) {
                int ringLife = (int) (lifetime * s);
                for (int i = 0; i < 2; i++) {
                    if (cloudlets.size() >= maxCloudlets) break;
                    Cloudlet cloud = new Cloudlet(
                        initPosX,
                        initPosY + coreHeight,
                        initPosZ,
                        (float) (rand.nextDouble() * 2D * Math.PI),
                        0,
                        ringLife,
                        TorexType.RING);
                    cloud.setScale(
                        1F + (float) scaleCurrent * 0.0025F * (float) (cs * s),
                        1F + animTick * 0.0025F * 5F * (float) (cs * s),
                        1F + this.ticksExisted * 0.0025F * 5F * (float) (cs * s));
                    cloudlets.add(cloud);
                }
            }

            if (this.humidity > 0 && animTick < 220 + tickOffset && animTick > tickOffset) {
                spawnCondensationClouds(animTickIO, this.humidity, firstCondenseHeight, 80, 4, s, cs);
                spawnCondensationClouds(animTickIO, this.humidity, secondCondenseHeight, 80, 2, s, cs);
            }

            for (int i = cloudlets.size() - 1; i >= 0; i--) {
                if (cloudlets.get(i).isDead) cloudlets.remove(i);
            }
            for (int i = 0; i < cloudlets.size(); i++) {
                cloudlets.get(i)
                    .update();
            }

            if (getType() != 3)
                coreHeight += 0.15 / (Math.max(this.ticksExisted - 240, 0) / (Math.pow(s, 0.6) * 1.6) * 1.75 + 1);
            torusWidth += 0.05 / (Math.max(this.ticksExisted - 300, 0) / (Math.pow(s, 0.6) * 1.75) * 1.75 + 1);
            rollerSize = torusWidth * 0.35;
            convectionHeight = coreHeight + rollerSize;
            scaleCurrent += (0.0025 * simSpeed)
                / (Math.max(this.ticksExisted - 300, 0) / (Math.pow(s, 0.6) * 1.45) * 1.75 + 1);
            scaleGrow += (0.0025 * 6) / (Math.max(this.ticksExisted - 600, 0) / 350d + 1);

            int maxHeat = (int) (50 * s * s);
            if (this.getType() == 3) maxHeat *= 2;
            heat = Math.max(0.001D, maxHeat - Math.pow((maxHeat * (this.ticksExisted - subt)) / (double) maxAge, 0.6));
            heatScaled = clamp(
                (maxHeat - Math.pow((maxHeat * this.ticksExisted) / (double) maxAge, 0.6)) / maxHeat,
                0.0D,
                1.0D);
        }
        if (this.ticksExisted - subt > maxAge) {
            this.setDead();
        }
    }

    public void spawnCondensationClouds(int age, float humidity, int height, int count, int spreadAngle, double s,
        double cs) {
        if (age <= 0) return;
        if ((initPosY + age) > height) {
            for (int i = 0; i < (int) (5 * humidity * count / (double) spreadAngle); i++) {
                for (int j = 1; j < spreadAngle; j++) {
                    if (cloudlets.size() >= maxCloudlets) return;
                    float angle = (float) (Math.PI * 2 * rand.nextDouble());
                    Vec3 vec = Vec3.createVectorHelper(0, age, 0);
                    double ratio = clamp((height - initPosY) / (double) age, -1.0D, 1.0D);
                    vec.rotateAroundZ(
                        (float) Math.acos(ratio)
                            + (float) Math.toRadians(humidity * humidity * 90 * j * (0.1 * rand.nextDouble() - 0.05)));
                    vec.rotateAroundY(angle);
                    Cloudlet cloud = new Cloudlet(
                        initPosX + vec.xCoord,
                        initPosY + vec.yCoord,
                        initPosZ + vec.zCoord,
                        angle,
                        0,
                        (int) ((20 + age / 10) * (1 + rand.nextDouble() * 0.1)),
                        TorexType.CONDENSATION);
                    cloud.setScale(3F * (float) (cs * s), 4F * (float) (cs * s));
                    cloudlets.add(cloud);
                }
            }
        }
    }

    public CursedTorex setScale(float scale) {
        this.dataWatcher.updateObject(DW_SCALE, Float.valueOf(scale));
        if (this.coreHeight <= 3.0001D) {
            applyInitialScale(scale);
        }
        return this;
    }

    public void applyInitialScale(float scale) {
        this.dataWatcher.updateObject(DW_SCALE, Float.valueOf(scale));
        this.coreHeight = 3.0D * scale;
        this.convectionHeight = 3.0D * scale;
        this.torusWidth = 3.0D * scale;
        this.rollerSize = 1.0D * scale;
        this.maxAge = (int) (45 * 20 * scale);
    }

    public CursedTorex setType(int type) {
        this.dataWatcher.updateObject(DW_TYPE, Byte.valueOf((byte) type));
        return this;
    }

    public double getScale() {
        return this.dataWatcher.getWatchableObjectFloat(DW_SCALE);
    }

    public byte getType() {
        return this.dataWatcher.getWatchableObjectByte(DW_TYPE);
    }

    public double getSimulationSpeed() {
        int life = this.ticksExisted - subt;
        int pauseTick = (int) (maxAge * 0.25);
        int slowTick = (int) (maxAge * 0.75);
        if (!this.calculationFinished && (this.ticksExisted >= pauseTick)) {
            subt = this.ticksExisted - pauseTick;
            life = pauseTick;
        }
        double out = 1;
        if (life >= slowTick) {
            out *= clampedLerp(1, 0, (life - slowTick) / (float) (maxAge - slowTick));
        }
        double startBoostDuration = 20 * 10;
        int slowStart = 20 * 30;
        double slowDuration = 20 * 180;
        if (this.ticksExisted <= startBoostDuration) {
            out *= clampedLerp(
                clamp((this.getScale() - 0.5) * 2 / 3 + 1, 1, 2),
                1,
                this.ticksExisted / startBoostDuration);
        } else if (this.ticksExisted >= slowStart) {
            out *= clampedLerp(1, 0.25, (this.ticksExisted - slowStart) / slowDuration);
        }
        return out;
    }

    public float getAlpha() {
        int fadeOut = maxAge * 3 / 4;
        int life = ticksExisted - subt;
        if (life > fadeOut) {
            float fac = (float) (life - fadeOut) / (float) (maxAge - fadeOut);
            return 1F - fac;
        }
        return 1.0F;
    }

    public Vec3 getInterpColor(double interp, byte type) {
        if (type == 0) {
            return Vec3.createVectorHelper(
                (nr2 + (nr1 - nr2) * interp),
                (ng2 + (ng1 - ng2) * interp),
                (nb2 + (nb1 - nb2) * interp));
        }
        if (type == 2) {
            return Vec3.createVectorHelper(
                (bg2 + (bg1 - bg2) * interp),
                (bb2 + (bb1 - bb2) * interp),
                (bb2 + (bb1 - bb2) * interp));
        }
        if (type == 3) {
            return Vec3.createVectorHelper(
                (nb2 + (nb1 - nb2) * interp),
                (ng2 + (ng1 - ng2) * interp),
                (nr2 + (nr1 - nr2) * interp));
        }
        return Vec3.createVectorHelper(
            (br2 + (br1 - br2) * interp),
            (bg2 + (bg1 - bg2) * interp),
            (bb2 + (bb1 - bb2) * interp));
    }

    public static void spawnTorex(World world, CursedTorex torex) {
        torex.initPosX = torex.posX;
        torex.initPosY = torex.posY;
        torex.initPosZ = torex.posZ;
        world.spawnEntityInWorld(torex);
        TrackerUtil.setTrackingRange(world, torex, 1000);
    }

    public static void statFac(World world, double x, double y, double z, float scale) {
        scale = (float) Math.min(Math.pow(scale / 10, 0.9) * 10, scale);
        CursedTorex torex = new CursedTorex(world).setScale((float) clamp(scale * 0.01F, 0.25F, 5F));
        torex.setPosition(x, y, z);
        spawnTorex(world, torex);
    }

    public static void statFacBale(World world, double x, double y, double z, float scale) {
        CursedTorex torex = new CursedTorex(world).setScale((float) clamp(scale * 0.01F, 0.25F, 5F))
            .setType(1);
        torex.setPosition(x, y, z);
        spawnTorex(world, torex);
    }

    public static void statFacEndo(World world, double x, double y, double z, float scale) {
        CursedTorex torex = new CursedTorex(world).setScale((float) clamp(scale * 0.01F, 0.25F, 5F))
            .setType(3);
        torex.setPosition(x, y, z);
        spawnTorex(world, torex);
    }

    public static void statFacDigamma(World world, double x, double y, double z, float scale) {
        CursedTorex torex = new CursedTorex(world).setScale((float) clamp(scale * 0.01F, 0.25F, 5F))
            .setType(2);
        torex.setPosition(x, y, z);
        spawnTorex(world, torex);
    }

    static double clamp(double v, double min, double max) {
        return v < min ? min : (v > max ? max : v);
    }

    static double clampedLerp(double a, double b, double t) {
        return t < 0 ? a : (t > 1 ? b : a + (b - a) * t);
    }

    public class SequencedCloudlet extends Cloudlet {

        public double theta;
        public boolean first = true;
        public double t = 0;

        public SequencedCloudlet(double theta, double initPosX, double initPosY, double initPosZ, float angle, int age,
            int maxAge) {
            super(initPosX, initPosY, initPosZ, angle, age, maxAge);
            this.theta = theta;
        }

        public double param0 = 1;
        public double param1 = 1;

        @Override
        public void update() {
            age++;
            this.curScale += clampedLerp(1d, 0d, (CursedTorex.this.ticksExisted - 600) / 1200d)
                / Math.max(1, this.growDiv)
                * clampedLerp(this.growingScaleEnd, this.growingScale, CursedTorex.this.heatScaled);
            if (age > cloudletLife) {
                this.isDead = true;
            }
            this.prevPosX = this.initPosX;
            this.prevPosY = this.initPosY;
            this.prevPosZ = this.initPosZ;
            double alpha = 0;
            double beta = 0;
            double mul = scaleCurrent * 13;
            switch (type) {
                case ENDOTHERMIC: {
                    t += 1 / 20d * 4 * getSimulationSpeed();
                    double a = Math.cos(t) - 1;
                    double b = Math.sin(t);
                    alpha = a;
                    beta = b;
                    if (beta < 0) {
                        double sign = Math.signum(alpha);
                        alpha = Math.pow(Math.abs(alpha / 2), 0.45) * sign * 2;
                    }
                    beta = (b * 0.45 + Math.pow(-alpha / 2, 1.5)) / 2 * param0;
                    break;
                }
                case ENDOTHERMIC_PILLAR: {
                    t += 1d / (cloudletLife - 20) * getSimulationSpeed();
                    if (t < 1) {
                        alpha = (1 - param0 + t * param0) * param1;
                        beta = t;
                    } else {
                        double t1 = (age - cloudletLife + 20) / 20d;
                        double ma = Math.cos(t1 * Math.PI) / 2 + 0.5;
                        double mb = Math.sin(t1 * Math.PI);
                        alpha = 1 * ma * param1;
                        if (ma > 0.5) beta = t + 0.1 * mb;
                        else beta = (t + 0.1) * mb;
                    }
                    beta *= 1.9;
                    break;
                }
                default:
                    break;
            }
            initPosX = CursedTorex.this.initPosX + alpha * Math.cos(theta) * mul;
            initPosZ = CursedTorex.this.initPosZ + alpha * Math.sin(theta) * mul;
            initPosY = CursedTorex.this.initPosY + beta * mul;
            if (first) {
                this.prevPosX = this.initPosX;
                this.prevPosY = this.initPosY;
                this.prevPosZ = this.initPosZ;
            }
            first = false;
            this.updateColor();
        }
    }

    public class Cloudlet {

        public double initPosX;
        public double initPosY;
        public double initPosZ;
        public double prevPosX;
        public double prevPosY;
        public double prevPosZ;
        public double motionX;
        public double motionY;
        public double motionZ;
        public int age;
        public int cloudletLife;
        public float angle;
        public boolean isDead = false;
        float rangeMod = 1.0F;
        public float colorMod = 1.0F;
        public Vec3 color;
        public Vec3 prevColor;
        public TorexType type;
        public float startingScale = 3F;
        public float growingScale = 5F;
        public float growingScaleEnd = 5F;
        public double curScale = 0;
        public double growDiv = 1;

        public Cloudlet(double initPosX, double initPosY, double initPosZ, float angle, int age, int maxAge) {
            this(
                initPosX,
                initPosY,
                initPosZ,
                angle,
                age,
                Math.min(maxAge, age + (int) (2400 / Math.max(getSimulationSpeed(), 0.001))),
                TorexType.STANDARD);
            this.growDiv = Math.max(1, maxAge);
        }

        public Cloudlet(double initPosX, double initPosY, double initPosZ, float angle, int age, int maxAge,
            TorexType type) {
            this.initPosX = initPosX;
            this.initPosY = initPosY;
            this.initPosZ = initPosZ;
            this.age = age;
            this.cloudletLife = maxAge;
            this.angle = angle;
            this.rangeMod = 0.3F + rand.nextFloat() * 0.7F;
            this.colorMod = 0.8F + rand.nextFloat() * 0.2F;
            this.type = type;
            this.growDiv = Math.max(1, maxAge);
            this.updateColor();
        }

        public double motionMult = 1F;
        public double motionConvectionMult = 0.5F;
        public double motionLiftMult = 0.625F;
        public double motionRingMult = 0.5F;
        public double motionCondensationMult = 1F;
        public double motionShockwaveMult = 1F;

        public void update() {
            age++;
            this.curScale += clampedLerp(1d, 0d, (CursedTorex.this.ticksExisted - 600) / 1200d)
                / Math.max(1, this.growDiv)
                * clampedLerp(this.growingScaleEnd, this.growingScale, CursedTorex.this.heatScaled);
            if (age > cloudletLife) {
                this.isDead = true;
            }
            this.prevPosX = this.initPosX;
            this.prevPosY = this.initPosY;
            this.prevPosZ = this.initPosZ;

            double radialX = CursedTorex.this.initPosX - this.initPosX;
            double radialZ = CursedTorex.this.initPosZ - this.initPosZ;
            double simPosX = CursedTorex.this.initPosX + MathHelper.sqrt_double(radialX * radialX + radialZ * radialZ);
            double simPosZ = CursedTorex.this.initPosZ;

            if (this.type == TorexType.STANDARD) {
                Vec3 convection = getConvectionMotion(simPosX, simPosZ);
                Vec3 lift = getLiftMotion(simPosX, simPosZ);
                double factor = clamp(
                    (this.initPosY - CursedTorex.this.initPosY) / Math.max(CursedTorex.this.coreHeight, 0.001D),
                    0,
                    1);
                this.motionX = convection.xCoord * factor + lift.xCoord * (1D - factor);
                this.motionY = convection.yCoord * factor + lift.yCoord * (1D - factor);
                this.motionZ = convection.zCoord * factor + lift.zCoord * (1D - factor);
            } else if (this.type == TorexType.SHOCK) {
                Vec3 motion = Vec3.createVectorHelper(1, 0, 0);
                motion.rotateAroundY(this.angle);
                this.motionX = motion.xCoord * motionShockwaveMult;
                this.motionY = 0;
                this.motionZ = motion.zCoord * motionShockwaveMult;
            } else if (this.type == TorexType.RING) {
                Vec3 motion = getRingMotion(simPosX, simPosZ);
                this.motionX = motion.xCoord;
                this.motionY = motion.yCoord;
                this.motionZ = motion.zCoord;
            } else if (this.type == TorexType.CONDENSATION) {
                Vec3 motion = getCondensationMotion();
                this.motionX = motion.xCoord;
                this.motionY = motion.yCoord;
                this.motionZ = motion.zCoord;
            }

            double speed = this.motionMult * CursedTorex.this.getSimulationSpeed();
            this.initPosX += this.motionX * speed;
            this.initPosY += this.motionY * speed;
            this.initPosZ += this.motionZ * speed;
            this.updateColor();
        }

        public Vec3 getCondensationMotion() {
            Vec3 delta = Vec3
                .createVectorHelper(initPosX - CursedTorex.this.initPosX, 0, initPosZ - CursedTorex.this.initPosZ);
            double speed = 0.00002 * CursedTorex.this.ticksExisted * motionCondensationMult;
            delta.xCoord *= speed;
            delta.zCoord *= speed;
            return delta;
        }

        public Vec3 getRingMotion(double simPosX, double simPosZ) {
            if (simPosX > CursedTorex.this.initPosX + torusWidth * 2) return Vec3.createVectorHelper(0, 0, 0);
            Vec3 torusPos = Vec3.createVectorHelper(
                (CursedTorex.this.initPosX + torusWidth),
                (CursedTorex.this.initPosY + coreHeight * 0.5),
                CursedTorex.this.initPosZ);
            Vec3 delta = Vec3.createVectorHelper(
                torusPos.xCoord - simPosX,
                torusPos.yCoord - this.initPosY,
                torusPos.zCoord - simPosZ);
            double roller = CursedTorex.this.rollerSize * this.rangeMod * 0.25;
            double dist = delta.lengthVector() / Math.max(roller, 0.001D) - 1D;
            double func = 1D - Math.pow(Math.E, -dist);
            float angle = (float) (func * Math.PI * 0.5D);
            double dLen = Math.max(dist, 0.001D);
            Vec3 rot = Vec3.createVectorHelper(-delta.xCoord / dLen, -delta.yCoord / dLen, -delta.zCoord / dLen);
            rot.rotateAroundZ(angle);
            Vec3 motion = Vec3.createVectorHelper(
                torusPos.xCoord + rot.xCoord - simPosX,
                torusPos.yCoord + rot.yCoord - this.initPosY,
                torusPos.zCoord + rot.zCoord - simPosZ);
            motion = motion.normalize();
            motion.rotateAroundY(this.angle);
            double speed = motionRingMult * animationSpeedGeneral;
            motion.xCoord *= speed;
            motion.yCoord *= speed;
            motion.zCoord *= speed;
            return motion;
        }

        public Vec3 getConvectionMotion(double simPosX, double simPosZ) {
            if (simPosX > CursedTorex.this.initPosX + torusWidth * 2) return Vec3.createVectorHelper(0, 0, 0);
            Vec3 torusPos = Vec3.createVectorHelper(
                (CursedTorex.this.initPosX + torusWidth),
                (CursedTorex.this.initPosY + coreHeight),
                CursedTorex.this.initPosZ);
            Vec3 delta = Vec3.createVectorHelper(
                torusPos.xCoord - simPosX,
                torusPos.yCoord - this.initPosY,
                torusPos.zCoord - simPosZ);
            double roller = CursedTorex.this.rollerSize * this.rangeMod;
            double dist = delta.lengthVector() / Math.max(roller, 0.001D) - 1D;
            double func = 1D - Math.pow(Math.E, -dist);
            float angle = (float) (func * Math.PI * 0.5D);
            double dLen = Math.max(Math.abs(dist), 0.001D) * (dist < 0 ? -1D : 1D);
            Vec3 rot = Vec3.createVectorHelper(-delta.xCoord / dLen, -delta.yCoord / dLen, -delta.zCoord / dLen);
            rot.rotateAroundZ(angle);
            Vec3 motion = Vec3.createVectorHelper(
                torusPos.xCoord + rot.xCoord - simPosX,
                torusPos.yCoord + rot.yCoord - this.initPosY,
                torusPos.zCoord + rot.zCoord - simPosZ);
            motion = motion.normalize();
            motion.rotateAroundY(this.angle);
            motion.xCoord *= motionConvectionMult;
            motion.yCoord *= motionConvectionMult;
            motion.zCoord *= motionConvectionMult;
            return motion;
        }

        public Vec3 getLiftMotion(double simPosX, double simPosZ) {
            double scale = clamp(1D - (simPosX - (CursedTorex.this.initPosX + torusWidth)), 0, 1) * motionLiftMult;
            Vec3 motion = Vec3.createVectorHelper(0, convectionHeight - (this.initPosY - CursedTorex.this.initPosY), 0);
            motion = motion.normalize();
            motion.xCoord *= scale * animationSpeedGeneral;
            motion.yCoord *= scale * animationSpeedGeneral;
            motion.zCoord *= scale * animationSpeedGeneral;
            return motion;
        }

        public void updateColor() {
            this.prevColor = this.color;
            double exX = CursedTorex.this.initPosX;
            double exY = CursedTorex.this.initPosY + CursedTorex.this.coreHeight;
            double exZ = CursedTorex.this.initPosZ;
            double distX = exX - initPosX;
            double distY = exY - initPosY;
            double distZ = exZ - initPosZ;
            double distSq = distX * distX + distY * distY + distZ * distZ;
            distSq /= this.type == TorexType.SHOCK ? CursedTorex.this.heat * 3 : CursedTorex.this.heat;
            double div = 2.5 - Math.min(1, CursedTorex.this.getScale() / 5) * 1.5;
            // Охлаждаем и сам центр ядра по мере остывания heatScaled, чтобы он не оставался ослепительно белым
            double maxCoreCol = 2.0D * Math.pow(clamp(CursedTorex.this.heatScaled, 0.0D, 1.0D), 0.85D);
            double col = maxCoreCol / Math.max(distSq / div, 1.0D);
            byte type = CursedTorex.this.getType();
            this.color = CursedTorex.this.getInterpColor(col, type);
            if (this.prevColor == null) this.prevColor = this.color;
        }

        public Vec3 getInterpPos(float interp) {
            return Vec3.createVectorHelper(
                this.prevPosX + (this.initPosX - this.prevPosX) * interp,
                this.prevPosY + (this.initPosY - this.prevPosY) * interp,
                this.prevPosZ + (this.initPosZ - this.prevPosZ) * interp);
        }

        public Vec3 getInterpColor(float interp) {
            if (this.type == TorexType.CONDENSATION) {
                return Vec3.createVectorHelper(1F, 1F, 1F);
            }
            double greying = 0;
            if (this.type == TorexType.RING) {
                greying += 0.05;
            }
            return Vec3.createVectorHelper(
                (prevColor.xCoord + (color.xCoord - prevColor.xCoord) * interp) + greying,
                (prevColor.yCoord + (color.yCoord - prevColor.yCoord) * interp) + greying,
                (prevColor.zCoord + (color.zCoord - prevColor.zCoord) * interp) + greying);
        }

        public float getAlpha() {
            float alpha = (1F - ((float) age / (float) Math.max(1, cloudletLife))) * CursedTorex.this.getAlpha();
            if (this.type == TorexType.CONDENSATION) alpha *= 0.25;
            return (float) clamp(alpha, 0.0001F, 1F);
        }

        public float getScale() {
            return startingScale + (float) curScale;
        }

        public Cloudlet setScale(float start, float grow, float growEnd) {
            this.startingScale = start;
            this.growingScale = grow;
            this.growingScaleEnd = growEnd;
            return this;
        }

        public Cloudlet setScale(float start, float grow) {
            return setScale(start, grow, grow);
        }

        public Cloudlet setMotion(double mult) {
            this.motionMult = mult;
            return this;
        }
    }

    public static enum TorexType {

        STANDARD(true),
        RING(true),
        CONDENSATION(false),
        SHOCK(false),
        ENDOTHERMIC(true),
        ENDOTHERMIC_PILLAR(true);

        public boolean isMainEffect;

        TorexType(boolean isMain) {
            this.isMainEffect = isMain;
        }
    }
}
