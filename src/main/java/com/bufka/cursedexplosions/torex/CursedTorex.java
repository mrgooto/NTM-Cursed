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
import net.minecraft.world.biome.BiomeGenBase;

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
    public ArrayList<Cloudlet> cloudlets = new ArrayList();

    public double initPosX;
    public double initPosY;
    public double initPosZ;

    public int maxAge = 1000;
    public float humidity = -1;

    boolean valid;
    private boolean hasAppliedScale = false;
    private float lastAppliedScale = 1.0F;
    int subt = 0;
    public boolean calculationFinished = true;
    public boolean reachedPlayer = false;

    public CursedTorex(World world) {
        super(world);
        this.setSize(20F, 40F);
        this.isImmuneToFire = true;
        this.ignoreFrustumCheck = true;
        this.valid = true;
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(DW_SCALE, Float.valueOf(1.0F));
        this.dataWatcher.addObject(DW_TYPE, Byte.valueOf((byte) 0));
        this.valid = true;
    }

    public boolean isValid() {
        return valid;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound nbt) {
        if (nbt.hasKey("scale")) setScale(nbt.getFloat("scale"));
        if (nbt.hasKey("type")) this.dataWatcher.updateObject(DW_TYPE, Byte.valueOf(nbt.getByte("type")));
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound nbt) {
        nbt.setFloat("scale", this.dataWatcher.getWatchableObjectFloat(DW_SCALE));
        nbt.setByte("type", this.dataWatcher.getWatchableObjectByte(DW_TYPE));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double distance) {
        return true;
    }

    @SideOnly(Side.CLIENT)
    public int getBrightnessForRender(float interp) {
        return 15728880;
    }

    public float getBrightness(float interp) {
        return 1.0F;
    }

    float animTick = 0;
    int animTickI = 0;

    @Override
    public void onUpdate() {
        this.motionX = 0;
        this.motionY = 0;
        this.motionZ = 0;

        if (initPosX == 0 && initPosY == 0 && initPosZ == 0 && (posX != 0 || posY != 0 || posZ != 0)) {
            initPosX = posX;
            initPosY = posY;
            initPosZ = posZ;
        }

        if (worldObj != null && worldObj.isRemote) {
            animTick = this.ticksExisted * animationSpeedGeneral;
            animTickI = (int) animTick;
            double s = this.getScale();
            double cs = 1.5;
            if (this.ticksExisted == 1) this.setScale((float) s);

            if (humidity == -1) {
                BiomeGenBase biome = worldObj
                    .getBiomeGenForCoords((int) Math.floor(initPosX), (int) Math.floor(initPosZ));
                humidity = biome != null ? biome.getIntRainfall() / 65535.0F : 0.2F;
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

            double range = (torusWidth - rollerSize) * 0.5;
            double simSpeed = getSimulationSpeed();
            int lifetime = Math.min(
                (int) Math.pow(Math.min(this.ticksExisted, 1200), 2) + 200,
                (maxAge + subt) - this.ticksExisted + 200);
            boolean doSpawn = worldObj.rand
                .nextInt(Math.max(0, (int) Math.floor(1 / Math.max(simSpeed, 0.001) - 0.25)) + 1) == 0;
            for (int i = 0; i < (doSpawn ? Math.ceil(simSpeed - 0.1) * 2 * (getType() == 3 ? 5 : 1) : 0); i++) {
                if (getType() != 3) {
                    double x = initPosX + rand.nextGaussian() * range;
                    double z = initPosZ + rand.nextGaussian() * range;
                    Cloudlet cloud = new Cloudlet(
                        x,
                        lastSpawnY,
                        z,
                        (float) (rand.nextDouble() * 2D * Math.PI),
                        0,
                        lifetime);
                    cloud.setScale(
                        (float) (Math.sqrt(s) * 3 + scaleCurrent * s),
                        (float) (Math.sqrt(s) * 3 + scaleGrow * animationSpeedGeneral * cs * s),
                        (float) (Math.sqrt(s) * 3 + scaleGrow * cs * s));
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
                for (int i = 0; i < (doSpawn ? Math.ceil(simSpeed - 0.1) * 2 * 6 : 0); i++) {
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
                lifetime *= s;
                for (int i = 0; i < 2; i++) {
                    Cloudlet cloud = new Cloudlet(
                        initPosX,
                        initPosY + coreHeight,
                        initPosZ,
                        (float) (rand.nextDouble() * 2D * Math.PI),
                        0,
                        lifetime,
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
            while (cloudlets.size() > maxCloudlets) {
                cloudlets.remove(0);
            }
            for (Cloudlet cloud : cloudlets) {
                cloud.update();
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
            heat = maxHeat - Math.pow((maxHeat * (this.ticksExisted - subt)) / (double) maxAge, 0.6);
            heatScaled = (maxHeat - Math.pow((maxHeat * this.ticksExisted) / (double) maxAge, 0.6)) / maxHeat;
        }

        if (this.ticksExisted - subt > maxAge) {
            this.setDead();
        }
    }

    public void spawnCondensationClouds(int age, float humidity, int height, int count, int spreadAngle, double s,
        double cs) {
        if ((initPosY + age) > height && age > 0) {
            double cosArg = clamp((height - initPosY) / (double) age, -1.0D, 1.0D);
            double baseAngle = Math.acos(cosArg);
            for (int i = 0; i < (int) (5 * humidity * count / (double) spreadAngle); i++) {
                for (int j = 1; j < spreadAngle; j++) {
                    float angle = (float) (Math.PI * 2 * rand.nextDouble());
                    Vec3 vec = Vec3.createVectorHelper(0, age, 0);
                    vec.rotateAroundZ(
                        (float) (baseAngle
                            + Math.toRadians(humidity * humidity * 90 * j * (0.1 * rand.nextDouble() - 0.05))));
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
        if (scale <= 0.01F) scale = 1.0F;
        this.dataWatcher.updateObject(DW_SCALE, Float.valueOf(scale));
        if (!this.hasAppliedScale) {
            this.coreHeight = 3.0D * scale;
            this.convectionHeight = 3.0D * scale;
            this.torusWidth = 3.0D * scale;
            this.rollerSize = 1.0D * scale;
            this.maxAge = Math.max(100, (int) (45 * 20 * scale));
            this.lastAppliedScale = scale;
            this.hasAppliedScale = true;
        } else if (Math.abs(scale - this.lastAppliedScale) > 0.001F && this.ticksExisted < 10) {
            double ratio = scale / this.lastAppliedScale;
            this.coreHeight *= ratio;
            this.convectionHeight *= ratio;
            this.torusWidth *= ratio;
            this.rollerSize *= ratio;
            this.maxAge = Math.max(100, (int) (45 * 20 * scale));
            this.lastAppliedScale = scale;
        }
        return this;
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

    static double easeOutExpo(double t) {
        return t >= 1 ? 1 : 1 - Math.pow(2, -10 * t);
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
        if (life >= slowTick) out *= clampedLerp(1, 0, (life - slowTick) / (float) (maxAge - slowTick));
        double startBoostDuration = 20 * 10;
        int slowStart = 20 * 30;
        double slowDuration = 20 * 180;
        if (this.ticksExisted <= startBoostDuration) {
            out *= easeOutExpo(this.ticksExisted / startBoostDuration)
                * clamp((this.getScale() - 0.5) * 2 / 3 + 1, 1, 2);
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
            this.curScale += clampedLerp(1d, 0d, (CursedTorex.this.ticksExisted - 600) / 1200d) / this.growDiv
                * clampedLerp(this.growingScaleEnd, this.growingScale, CursedTorex.this.heatScaled);
            if (age > cloudletLife) {
                this.isDead = true;
            }
            this.prevPosX = this.initPosX;
            this.prevPosY = this.initPosY;
            this.prevPosZ = this.initPosZ;

            if (this.type == TorexType.ENDOTHERMIC) {
                if (first) {
                    first = false;
                    t = 3.14 / 2;
                }
                double s = CursedTorex.this.getScale();
                double r = 2 + Math.sin(t) * 20;
                double y = Math.cos(t) * 14 + 7;
                double x = Math.sin(theta) * r;
                double z = Math.cos(theta) * r;
                double mult = param0;
                this.initPosX = CursedTorex.this.initPosX + x * s * mult;
                this.initPosY = CursedTorex.this.initPosY + y * s * mult;
                this.initPosZ = CursedTorex.this.initPosZ + z * s * mult;
                t += 4 / 20d / 4d * getSimulationSpeed();
            } else if (this.type == TorexType.ENDOTHERMIC_PILLAR) {
                double s = CursedTorex.this.getScale();
                if (first) {
                    first = false;
                    double r = 10 + 20 * (1 - param1);
                    double x = Math.sin(theta) * r;
                    double z = Math.cos(theta) * r;
                    this.initPosX = CursedTorex.this.initPosX + x * s * param0;
                    this.initPosY = CursedTorex.this.initPosY;
                    this.initPosZ = CursedTorex.this.initPosZ + z * s * param0;
                    this.prevPosX = this.initPosX;
                    this.prevPosY = this.initPosY;
                    this.prevPosZ = this.initPosZ;
                }
                double dx = CursedTorex.this.initPosX - this.initPosX;
                double dz = CursedTorex.this.initPosZ - this.initPosZ;
                this.initPosX += dx * 0.1 * (1 - param0);
                this.initPosY += s * 0.4 * param0 * param1;
                this.initPosZ += dz * 0.1 * (1 - param0);
            }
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

        public Cloudlet(double posX, double posY, double posZ, float angle, int age, int maxAge) {
            this(posX, posY, posZ, angle, age, maxAge, TorexType.STANDARD);
        }

        public Cloudlet(double posX, double posY, double posZ, float angle, int age, int maxAge, TorexType type) {
            this.initPosX = posX;
            this.initPosY = posY;
            this.initPosZ = posZ;
            this.age = age;
            this.cloudletLife = maxAge;
            this.angle = angle;
            this.rangeMod = 0.3F + rand.nextFloat() * 0.7F;
            this.colorMod = 0.8F + rand.nextFloat() * 0.2F;
            this.type = type;
            this.updateColor();
            this.prevPosX = posX;
            this.prevPosY = posY;
            this.prevPosZ = posZ;
            this.prevColor = this.color;
        }

        public float startingScale = 1;
        public float growingScale = 5F;
        public float growingScaleEnd = 5F;
        public double curScale = 0;
        public double growDiv = 45 * 20;
        public double motionMult = 1F;

        public double motionConvectionMult = 0.5F;
        public double motionLiftMult = 0.625F;
        public double motionRingMult = 0.5F;
        public double motionCondensationMult = 1F;
        public double motionShockwaveMult = 1F;

        public void update() {
            age++;
            this.curScale += clampedLerp(1d, 0d, (CursedTorex.this.ticksExisted - 600) / 1200d) / this.growDiv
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

            double mult = this.motionMult;
            if (this.type.isMainEffect) mult *= getSimulationSpeed();

            switch (this.type) {
                case STANDARD: {
                    Vec3 convection = getConvectionMotion(simPosX, simPosZ);
                    Vec3 lift = getLiftMotion(simPosX, simPosZ);
                    double factor = clamp(
                        (this.initPosY - CursedTorex.this.initPosY) / Math.max(0.01D, CursedTorex.this.coreHeight),
                        0,
                        1);
                    this.motionX = convection.xCoord * factor + lift.xCoord * (1D - factor);
                    this.motionY = convection.yCoord * factor + lift.yCoord * (1D - factor);
                    this.motionZ = convection.zCoord * factor + lift.zCoord * (1D - factor);
                    break;
                }
                case RING: {
                    Vec3 motion = getRingMotion(simPosX, simPosZ);
                    this.motionX = motion.xCoord;
                    this.motionY = motion.yCoord;
                    this.motionZ = motion.zCoord;
                    break;
                }
                case CONDENSATION: {
                    Vec3 motion = getCondensationMotion();
                    this.motionX = motion.xCoord;
                    this.motionY = motion.yCoord;
                    this.motionZ = motion.zCoord;
                    break;
                }
                case SHOCK: {
                    Vec3 motion = getShockwaveMotion();
                    this.motionX = motion.xCoord;
                    this.motionY = motion.yCoord;
                    this.motionZ = motion.zCoord;
                    break;
                }
                default:
                    break;
            }

            this.initPosX += this.motionX * mult;
            this.initPosY += this.motionY * mult;
            this.initPosZ += this.motionZ * mult;
            this.updateColor();
        }

        public Vec3 getCondensationMotion() {
            Vec3 delta = Vec3
                .createVectorHelper(initPosX - CursedTorex.this.initPosX, 0, initPosZ - CursedTorex.this.initPosZ)
                .normalize();
            double speed = motionCondensationMult * CursedTorex.this.getScale() * 0.125D * animationSpeedGeneral;
            delta.xCoord *= speed;
            delta.yCoord = 0;
            delta.zCoord *= speed;
            return delta;
        }

        public Vec3 getShockwaveMotion() {
            Vec3 delta = Vec3
                .createVectorHelper(initPosX - CursedTorex.this.initPosX, 0, initPosZ - CursedTorex.this.initPosZ)
                .normalize();
            double speed = motionShockwaveMult * CursedTorex.this.getScale() * 0.25D * animationSpeedShk;
            delta.xCoord *= speed;
            delta.yCoord = 0;
            delta.zCoord *= speed;
            return delta;
        }

        public Vec3 getRingMotion(double simPosX, double simPosZ) {
            if (simPosX > CursedTorex.this.initPosX + torusWidth * 2) return Vec3.createVectorHelper(0, 0, 0);
            Vec3 torusPos = Vec3.createVectorHelper(
                (CursedTorex.this.initPosX + torusWidth),
                (CursedTorex.this.initPosY + coreHeight * 0.35),
                CursedTorex.this.initPosZ);
            Vec3 delta = Vec3.createVectorHelper(
                torusPos.xCoord - simPosX,
                torusPos.yCoord - this.initPosY,
                torusPos.zCoord - simPosZ);
            double roller = Math.max(0.01D, CursedTorex.this.rollerSize * this.rangeMod * 0.25);
            double dist = delta.lengthVector() / roller - 1D;
            if (Math.abs(dist) < 1e-4D) dist = dist >= 0 ? 1e-4D : -1e-4D;
            double func = 1D - Math.pow(Math.E, -dist);
            float angle = (float) (func * Math.PI * 0.5D);
            Vec3 rot = Vec3.createVectorHelper(-delta.xCoord / dist, -delta.yCoord / dist, -delta.zCoord / dist);
            rot.rotateAroundZ(angle);
            Vec3 motion = Vec3.createVectorHelper(
                torusPos.xCoord + rot.xCoord - simPosX,
                torusPos.yCoord + rot.yCoord - this.initPosY,
                torusPos.zCoord + rot.zCoord - simPosZ);
            motion = motion.normalize();
            motion.rotateAroundY(this.angle);
            double speed = motionRingMult * 0.5D * animationSpeedGeneral;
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
            double roller = Math.max(0.01D, CursedTorex.this.rollerSize * this.rangeMod);
            double dist = delta.lengthVector() / roller - 1D;
            if (Math.abs(dist) < 1e-4D) dist = dist >= 0 ? 1e-4D : -1e-4D;
            double func = 1D - Math.pow(Math.E, -dist);
            float angle = (float) (func * Math.PI * 0.5D);
            Vec3 rot = Vec3.createVectorHelper(-delta.xCoord / dist, -delta.yCoord / dist, -delta.zCoord / dist);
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
            Vec3 motion = Vec3.createVectorHelper(
                CursedTorex.this.initPosX - this.initPosX,
                (CursedTorex.this.initPosY + convectionHeight) - this.initPosY,
                CursedTorex.this.initPosZ - this.initPosZ);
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
            distSq /= Math
                .max(0.001D, this.type == TorexType.SHOCK ? CursedTorex.this.heat * 3 : CursedTorex.this.heat);
            double div = 2.5 - Math.min(1, CursedTorex.this.getScale() / 5) * 1.5;
            double col = 2D / Math.max(distSq / Math.max(0.01D, div), 1);
            byte type = CursedTorex.this.getType();
            this.color = CursedTorex.this.getInterpColor(col, type);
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
