// SPDX-FileCopyrightText: 2024 Alcater <alcater.fallout4@gmail.com>
// SPDX-FileCopyrightText: 2025-2026 Leafia
// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-FileCopyrightText: 2026 bufka2011 (1.7.10 port)
// SPDX-License-Identifier: LGPL-3.0-only
package com.bufka.cursedexplosions.client.render;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import com.bufka.cursedexplosions.torex.CursedTorex;
import com.bufka.cursedexplosions.torex.CursedTorex.Cloudlet;
import com.bufka.cursedexplosions.torex.CursedTorex.TorexType;
import com.hbm.entity.effect.EntityNukeTorex;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class CursedTorexRender extends Render {

    private static final ResourceLocation CLOUDLET_TEX = new ResourceLocation(
        "hbm",
        "textures/particle/particle_base.png");
    private static final ResourceLocation FLARE_TEX = new ResourceLocation("hbm", "textures/particle/flare.png");

    public static final int FLASH_BASE_DURATION = 15;
    public static final int FLARE_BASE_DURATION = 220;
    private static final int CLOUDLET_SLICE_SIZE = 64;

    private static final Map<Integer, TorexEntry> ACTIVE_SIMS = new LinkedHashMap<>();
    private static final Set<Integer> FINISHED_IDS = new HashSet<>();
    private static World lastWorld = null;
    private static boolean lastPaused = false;

    private static final List<ShakeInstance> SHAKE_INSTANCES = new ArrayList<>();
    public static float blurSum = 0.0F;
    public static float bloomSum = 0.0F;

    private static Entity shakeSavedEntity = null;
    private static boolean cameraShakeApplied = false;
    private static float shakeSavedYaw = 0.0F;
    private static float shakeSavedPrevYaw = 0.0F;
    private static float shakeSavedPitch = 0.0F;
    private static float shakeSavedPrevPitch = 0.0F;

    private static boolean shaderCompileAttempted = false;
    private static boolean shaderCompileFailed = false;
    private static int bloomProgram = 0;
    private static int blurProgram = 0;
    private static int bloomIntensityUniform = -1;
    private static int bloomExponentUniform = -1;
    private static int bloomTextureUniform = -1;
    private static int blurSizeUniform = -1;
    private static int blurInSizeUniform = -1;
    private static int blurTextureUniform = -1;
    private static int emptyVao = 0;
    private static int swapFbo = 0;
    private static int swapTexture = 0;
    private static int swapWidth = 0;
    private static int swapHeight = 0;

    private final List<Cloudlet> sortedCloudlets = new ArrayList<>();
    private double sortCameraX;
    private double sortCameraY;
    private double sortCameraZ;

    private final Comparator<Cloudlet> cloudSorter = new Comparator<Cloudlet>() {

        @Override
        public int compare(Cloudlet first, Cloudlet second) {
            double firstX = sortCameraX - first.initPosX;
            double firstY = sortCameraY - first.initPosY;
            double firstZ = sortCameraZ - first.initPosZ;
            double secondX = sortCameraX - second.initPosX;
            double secondY = sortCameraY - second.initPosY;
            double secondZ = sortCameraZ - second.initPosZ;
            double firstDist = firstX * firstX + firstY * firstY + firstZ * firstZ;
            double secondDist = secondX * secondX + secondY * secondY + secondZ * secondZ;
            return Double.compare(secondDist, firstDist);
        }
    };

    private static final class TorexEntry {

        final CursedTorex sim;
        EntityNukeTorex source;
        int syncTicks = 0;
        boolean reachedPlayer = false;
        boolean triggeredThunder = false;
        boolean knockedBack = false;

        TorexEntry(CursedTorex sim, EntityNukeTorex source) {
            this.sim = sim;
            this.source = source;
        }
    }

    private static final class ShakeInstance {

        final double posX;
        final double posY;
        final double posZ;
        final double range;
        final double intensity;
        final double curve;
        final double speed;
        final double durationSec;
        final boolean smooth;
        final double blurDulling;
        final double blurExponent;
        final double bloomDulling;
        final double bloomExponent;
        final double seedA;
        final double seedB;
        final Random rand = new Random();

        long lastMillis;
        double elapsedSec = 0.0D;
        double outPitch = 0.0D;
        double outYaw = 0.0D;

        ShakeInstance(double posX, double posY, double posZ, double durationSec, double range, double intensity,
            double curve, double speed, boolean smooth) {
            this.posX = posX;
            this.posY = posY;
            this.posZ = posZ;
            this.durationSec = Math.max(durationSec, 0.1D);
            this.range = Math.max(range, 1.0D);
            this.intensity = intensity;
            this.curve = curve;
            this.speed = speed;
            this.smooth = smooth;
            this.blurDulling = 16.0D;
            this.blurExponent = 2.0D;
            this.bloomDulling = 16.0D;
            this.bloomExponent = 6.0D;
            this.seedA = Math.random() * 100.0D;
            this.seedB = Math.random() * 100.0D;
            this.lastMillis = System.currentTimeMillis();
        }

        boolean step(boolean paused) {
            long now = System.currentTimeMillis();
            double dt = (now - lastMillis) / 1000.0D;
            lastMillis = now;
            if (!paused && dt > 0.0D) {
                elapsedSec += Math.min(dt, 0.1D);
            }
            return elapsedSec < durationSec;
        }

        double sample(double distance) {
            double frac = elapsedSec / durationSec;
            if (frac >= 1.0D) {
                outPitch = 0.0D;
                outYaw = 0.0D;
                return 0.0D;
            }
            double distFactor = Math.max(0.0D, Math.min(1.0D, 1.0D - distance / range));
            double calcIntensity = intensity * Math.pow(distFactor, curve);
            double timeMult = Math.max(0.0D, 1.0D - frac);
            double amp = calcIntensity * timeMult;

            if (!smooth) {
                float rx = rand.nextFloat() - 0.5F;
                float ry = rand.nextFloat() - 0.5F;
                outPitch = rx * amp * 0.45D;
                outYaw = ry * amp * 0.45D;
                return amp * 4.0D;
            }

            double t = elapsedSec * speed;
            double wx = Math.sin(t * 1.7D + seedA) * 0.65D + Math.sin(t * 3.1D + seedB) * 0.35D;
            double wy = Math.cos(t * 1.9D + seedB) * 0.65D + Math.sin(t * 2.7D + seedA) * 0.35D;
            outPitch = wx * amp * 0.35D;
            outYaw = wy * amp * 0.35D;
            return amp * speed;
        }
    }

    public CursedTorexRender() {
        this.shadowSize = 0.0F;
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float entityYaw, float partialTicks) {
        if (entity instanceof EntityNukeTorex) {
            EntityNukeTorex orig = (EntityNukeTorex) entity;
            orig.didPlaySound = true;
            orig.didShake = true;
            orig.cloudlets.clear();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return CLOUDLET_TEX;
    }

    private static void clearWorldState() {
        restoreCameraShake();
        ACTIVE_SIMS.clear();
        FINISHED_IDS.clear();
        SHAKE_INSTANCES.clear();
        blurSum = 0.0F;
        bloomSum = 0.0F;
    }

    private static void discoverFromWorld(World world) {
        if (world == null) {
            if (lastWorld != null || !ACTIVE_SIMS.isEmpty()) {
                clearWorldState();
                lastWorld = null;
            }
            return;
        }
        if (world != lastWorld) {
            clearWorldState();
            lastWorld = world;
        }

        @SuppressWarnings("unchecked")
        List<Entity> loaded = world.loadedEntityList;
        for (int i = 0; i < loaded.size(); i++) {
            Entity e = loaded.get(i);
            if (e instanceof CursedTorex) {
                int id = e.getEntityId();
                if (!ACTIVE_SIMS.containsKey(id) && !FINISHED_IDS.contains(id)) {
                    ACTIVE_SIMS.put(id, new TorexEntry((CursedTorex) e, null));
                }
            } else if (e instanceof EntityNukeTorex) {
                EntityNukeTorex orig = (EntityNukeTorex) e;
                orig.didPlaySound = true;
                orig.didShake = true;
                orig.cloudlets.clear();

                int id = orig.getEntityId();
                if (!ACTIVE_SIMS.containsKey(id) && !FINISHED_IDS.contains(id)) {
                    float scale = 1.0F;
                    int type = 0;
                    try {
                        scale = (float) orig.getScale();
                        if (scale <= 0.01F) scale = 1.0F;
                        type = orig.getDataWatcher()
                            .getWatchableObjectInt(11);
                    } catch (Throwable ignored) {}
                    CursedTorex sim = new CursedTorex(world);
                    sim.setPosition(orig.posX, orig.posY, orig.posZ);
                    sim.initPosX = orig.posX;
                    sim.initPosY = orig.posY;
                    sim.initPosZ = orig.posZ;
                    sim.lastSpawnY = orig.posY - 3.0D;
                    sim.setScale(scale);
                    sim.setType(type);

                    int target = Math.max(1, orig.ticksExisted);
                    int guard = 0;
                    while (sim.ticksExisted < target && guard < 40) {
                        sim.ticksExisted++;
                        sim.onUpdate();
                        guard++;
                    }
                    ACTIVE_SIMS.put(id, new TorexEntry(sim, orig));
                }
            }
        }
    }

    private static void syncFromWorld(World world, boolean paused) {
        discoverFromWorld(world);
        if (world == null || paused) return;

        Iterator<Map.Entry<Integer, TorexEntry>> it = ACTIVE_SIMS.entrySet()
            .iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, TorexEntry> mapEntry = it.next();
            TorexEntry entry = mapEntry.getValue();
            CursedTorex sim = entry.sim;

            if (entry.source != null) {
                entry.syncTicks++;
                if (entry.syncTicks <= 10 && !entry.source.isDead) {
                    try {
                        float latestScale = (float) entry.source.getScale();
                        int latestType = entry.source.getDataWatcher()
                            .getWatchableObjectInt(11);
                        if (latestScale > 0.01F && Math.abs(latestScale - (float) sim.getScale()) > 0.01F) {
                            sim.applyInitialScale(latestScale);
                        }
                        if (latestType != sim.getType()) {
                            sim.setType(latestType);
                        }
                    } catch (Throwable ignored) {}
                } else {
                    entry.source = null;
                }
            }

            if (sim.worldObj != world) {
                sim.worldObj = world;
            }
            sim.ticksExisted++;
            sim.onUpdate();

            if (sim.isDead || sim.ticksExisted >= sim.maxAge) {
                FINISHED_IDS.add(mapEntry.getKey());
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        boolean paused = mc.isGamePaused();
        lastPaused = paused;
        syncFromWorld(mc.theWorld, paused);
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null) return;
        discoverFromWorld(mc.theWorld);
        if (ACTIVE_SIMS.isEmpty()) return;

        EntityLivingBase viewEntity = mc.renderViewEntity;
        if (viewEntity == null) return;

        double camX = viewEntity.lastTickPosX + (viewEntity.posX - viewEntity.lastTickPosX) * event.partialTicks;
        double camY = viewEntity.lastTickPosY + (viewEntity.posY - viewEntity.lastTickPosY) * event.partialTicks;
        double camZ = viewEntity.lastTickPosZ + (viewEntity.posZ - viewEntity.lastTickPosZ) * event.partialTicks;

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_FOG);

            for (TorexEntry entry : ACTIVE_SIMS.values()) {
                renderCursedTorex(entry, camX, camY, camZ, event.partialTicks);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        }
    }

    private void renderCursedTorex(TorexEntry entry, double camX, double camY, double camZ, float partialTicks) {
        CursedTorex cloud = entry.sim;
        if (!cloud.isValid() || cloud.worldObj == null) return;

        int chunkX = ((int) Math.floor(cloud.initPosX)) >> 4;
        int chunkZ = ((int) Math.floor(cloud.initPosZ)) >> 4;
        if (!cloud.worldObj.getChunkProvider()
            .chunkExists(chunkX, chunkZ)) return;

        float scale = (float) cloud.getScale();
        float flashDuration = scale * FLASH_BASE_DURATION;
        float flareDuration = scale * FLARE_BASE_DURATION;

        double relX = cloud.initPosX - camX;
        double relY = cloud.initPosY - camY;
        double relZ = cloud.initPosZ - camZ;

        doScreenShake(entry, scale * 100.0F);

        GL11.glPushMatrix();
        GL11.glTranslated(relX, relY, relZ);

        cloudletWrapper(cloud, camX, camY, camZ, partialTicks);
        if (cloud.ticksExisted < flareDuration + 1.0F) {
            flareWrapper(cloud, partialTicks, flareDuration);
        }
        flashWrapper(cloud, partialTicks, flashDuration);

        GL11.glPopMatrix();
    }

    private void doScreenShake(TorexEntry entry, float amplitude) {
        CursedTorex cloud = entry.sim;
        if (cloud.ticksExisted > 400) return;

        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        if (player == null || cloud.worldObj == null) return;

        double dx = player.posX - cloud.initPosX;
        double dy = player.posY - cloud.initPosY;
        double dz = player.posZ - cloud.initPosZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

        double shockwaveDistance = dist - cloud.ticksExisted * 1.5D * CursedTorex.animationSpeedShk
            + cloud.getScale() * FLASH_BASE_DURATION * 3.65D * CursedTorex.animationSpeedShk;
        if (shockwaveDistance > 10.0D) return;

        if (!entry.reachedPlayer) {
            entry.reachedPlayer = true;
            if (amplitude > 48.0F) {
                String soundName = "cursedexplosions:weapon.nuke";
                if (amplitude > 128.0F) {
                    if (dist <= 100.0D + Math.pow(amplitude, 0.95D)) {
                        soundName = "cursedexplosions:weapon.nuke_n";
                    } else if (dist > 300.0D + amplitude + Math.pow(amplitude, 0.8D) * 2.0D) {
                        soundName = "cursedexplosions:weapon.nuke_d";
                    }
                } else {
                    soundName = "cursedexplosions:weapon.nuke_s";
                }
                mc.getSoundHandler()
                    .playSound(
                        new PositionedSoundRecord(
                            new ResourceLocation(soundName),
                            amplitude * 15.0F,
                            0.8F + cloud.worldObj.rand.nextFloat() * 0.2F,
                            (float) cloud.initPosX,
                            (float) cloud.initPosY,
                            (float) cloud.initPosZ));

                float ampNorm = amplitude / 100.0F;
                SHAKE_INSTANCES.add(
                    new ShakeInstance(
                        cloud.initPosX,
                        cloud.initPosY,
                        cloud.initPosZ,
                        Math.max(8.0D, 8.0D * ampNorm),
                        amplitude * 12.0D,
                        24.0D,
                        0.5D,
                        4.0D,
                        false));
                SHAKE_INSTANCES.add(
                    new ShakeInstance(
                        cloud.initPosX,
                        cloud.initPosY,
                        cloud.initPosZ,
                        Math.max(15.0D, 15.0D * ampNorm),
                        amplitude * 5.0D,
                        12.0D,
                        1.8D,
                        8.0D,
                        true));
                SHAKE_INSTANCES.add(
                    new ShakeInstance(
                        cloud.initPosX,
                        cloud.initPosY,
                        cloud.initPosZ,
                        30.0D * ampNorm,
                        amplitude * 4.0D,
                        2.0D,
                        1.5D,
                        3.5D,
                        true));
                SHAKE_INSTANCES.add(
                    new ShakeInstance(
                        cloud.initPosX,
                        cloud.initPosY,
                        cloud.initPosZ,
                        60.0D * ampNorm,
                        amplitude * 4.0D,
                        0.5D,
                        0.5D,
                        2.0D,
                        true));
            } else {
                mc.getSoundHandler()
                    .playSound(
                        new PositionedSoundRecord(
                            new ResourceLocation("cursedexplosions:weapon.mukeExplosion"),
                            15.0F,
                            1.0F,
                            (float) cloud.initPosX,
                            (float) cloud.initPosY,
                            (float) cloud.initPosZ));
            }

            if (!entry.knockedBack) {
                entry.knockedBack = true;
                applyBlastKnockback(player, cloud.initPosX, cloud.initPosY + 0.5D, cloud.initPosZ, amplitude);
            }
        }

        if (shockwaveDistance < 0.0D) return;
        if (!entry.triggeredThunder) {
            entry.triggeredThunder = true;
            mc.getSoundHandler()
                .playSound(
                    new PositionedSoundRecord(
                        new ResourceLocation("ambient.weather.thunder"),
                        amplitude * 10.0F,
                        0.8F + cloud.worldObj.rand.nextFloat() * 0.2F,
                        (float) cloud.initPosX,
                        (float) cloud.initPosY,
                        (float) cloud.initPosZ));
        }
    }

    /**
     * Exact 1:1 port of NTM-Cursed-Addon LeafiaUtil.getKnockback.
     */
    public static Vec3 getKnockback(Vec3 entityPos, Vec3 blastPos, double amplitude) {
        double dx = entityPos.xCoord - blastPos.xCoord;
        double dy = entityPos.yCoord - blastPos.yCoord;
        double dz = entityPos.zCoord - blastPos.zCoord;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1.0E-4D || amplitude <= 0.0D) {
            return Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
        }
        double ratio = Math.max(amplitude - dist * 0.5D, 0.0D) / amplitude;
        float force = (float) Math.pow(ratio * ratio * amplitude, 0.9D) / 4.0F;
        return Vec3.createVectorHelper(dx / dist * force, dy / dist * force, dz / dist * force);
    }

    /**
     * Applies NTM-Cursed-Addon blast recoil and hurt-camera punch scaled by blast amplitude.
     */
    public static void applyBlastKnockback(EntityPlayer player, double blastX, double blastY, double blastZ,
        double amplitude) {
        if (player == null || amplitude <= 0.0D) return;

        double eyeY = (player.boundingBox != null ? player.boundingBox.minY : player.posY) + player.getEyeHeight();
        Vec3 entityPos = Vec3.createVectorHelper(player.posX, eyeY, player.posZ);
        Vec3 blastPos = Vec3.createVectorHelper(blastX, blastY, blastZ);
        Vec3 force = getKnockback(entityPos, blastPos, amplitude);
        double mag = Math.sqrt(force.xCoord * force.xCoord + force.yCoord * force.yCoord + force.zCoord * force.zCoord);
        if (mag <= 1.0E-4D) return;

        double pushY = Math.max(force.yCoord, mag * 0.12D);
        player.motionX += force.xCoord;
        player.motionY += pushY;
        player.motionZ += force.zCoord;
        if (mag > 0.35D) {
            player.onGround = false;
        }
        player.velocityChanged = true;

        double dist = Math.max(entityPos.distanceTo(blastPos), 1.0D);
        int duration = (int) (amplitude * Math.min(1.0D, (amplitude * amplitude) / (dist * dist)));
        if (duration > 0) {
            int swingTimer = duration << 1;
            player.hurtTime = Math.max(player.hurtTime, swingTimer);
            player.maxHurtTime = Math.max(player.maxHurtTime, duration);
            player.attackedAtYaw = 0.0F;
        }
    }

    private static void restoreCameraShake() {
        if (cameraShakeApplied && shakeSavedEntity != null) {
            shakeSavedEntity.rotationYaw = shakeSavedYaw;
            shakeSavedEntity.prevRotationYaw = shakeSavedPrevYaw;
            shakeSavedEntity.rotationPitch = shakeSavedPitch;
            shakeSavedEntity.prevRotationPitch = shakeSavedPrevPitch;
        }
        shakeSavedEntity = null;
        cameraShakeApplied = false;
    }

    private static double[] stepAndEvaluateShake(Minecraft mc, boolean paused) {
        if (SHAKE_INSTANCES.isEmpty() || mc.thePlayer == null) {
            blurSum = 0.0F;
            bloomSum = 0.0F;
            return null;
        }

        double sumBlur = 0.0D;
        double sumBloom = 0.0D;
        double pitchOffset = 0.0D;
        double yawOffset = 0.0D;

        Iterator<ShakeInstance> it = SHAKE_INSTANCES.iterator();
        while (it.hasNext()) {
            ShakeInstance inst = it.next();
            if (!inst.step(paused)) {
                it.remove();
                continue;
            }
            double dist = mc.thePlayer.getDistance(inst.posX, inst.posY, inst.posZ);
            double n = inst.sample(dist);
            if (n <= 0.0D) continue;
            pitchOffset += inst.outPitch;
            yawOffset += inst.outYaw;
            sumBlur += Math.pow(n / inst.blurDulling, inst.blurExponent) * 0.005D;
            sumBloom += Math.pow(n / inst.bloomDulling / 5.0D, inst.bloomExponent) * 0.25D;
        }

        blurSum = (float) Math.min(sumBlur, 0.11D);
        bloomSum = (float) Math.min(sumBloom, 0.85D);
        return new double[] { pitchOffset, yawOffset };
    }

    @SubscribeEvent
    public void onFogColors(EntityViewRenderEvent.FogColors event) {
        if (cameraShakeApplied) return;
        Minecraft mc = Minecraft.getMinecraft();
        double[] offsets = stepAndEvaluateShake(mc, lastPaused);
        if (offsets == null) return;

        Entity cam = event.entity;
        if (cam != null && (offsets[0] != 0.0D || offsets[1] != 0.0D)) {
            shakeSavedEntity = cam;
            shakeSavedYaw = cam.rotationYaw;
            shakeSavedPrevYaw = cam.prevRotationYaw;
            shakeSavedPitch = cam.rotationPitch;
            shakeSavedPrevPitch = cam.prevRotationPitch;
            cameraShakeApplied = true;

            cam.rotationYaw += (float) offsets[1];
            cam.prevRotationYaw += (float) offsets[1];
            cam.rotationPitch += (float) offsets[0];
            cam.prevRotationPitch += (float) offsets[0];
        }
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        restoreCameraShake();

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) {
            if (!ACTIVE_SIMS.isEmpty() || !SHAKE_INSTANCES.isEmpty() || lastWorld != null) {
                clearWorldState();
                lastWorld = null;
            }
            return;
        }

        if (event.phase != TickEvent.Phase.END) return;

        stepAndEvaluateShake(mc, mc.isGamePaused());

        if (mc.currentScreen != null) return;
        if (blurSum <= 0.0005F && bloomSum <= 0.0005F) return;
        if (!OpenGlHelper.isFramebufferEnabled()) return;

        Framebuffer mainFb = mc.getFramebuffer();
        if (mainFb == null || mainFb.framebufferTexture <= 0) return;
        if (mainFb.framebufferWidth <= 0 || mainFb.framebufferHeight <= 0) return;

        if (!ensureShadersCompiled()) return;

        int w = mainFb.framebufferWidth;
        int h = mainFb.framebufferHeight;

        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int previousVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        int previousTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int previousFilter = mainFb.framebufferFilter;

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try {
            if (!ensureSwapTarget(w, h)) return;

            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glColorMask(true, true, true, true);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_LIGHTING);

            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL30.glBindVertexArray(emptyVao);
            mainFb.setFramebufferFilter(GL11.GL_LINEAR);

            boolean doBloom = bloomSum > 0.0005F;
            boolean doBlur = blurSum > 0.0005F;

            if (doBloom && doBlur) {
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, swapFbo);
                GL11.glViewport(0, 0, w, h);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, mainFb.framebufferTexture);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

                GL20.glUseProgram(bloomProgram);
                GL20.glUniform1i(bloomTextureUniform, 0);
                GL20.glUniform1f(bloomIntensityUniform, bloomSum);
                GL20.glUniform1f(bloomExponentUniform, 0.2F);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);

                mainFb.bindFramebuffer(true);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, swapTexture);
                GL20.glUseProgram(blurProgram);
                GL20.glUniform1i(blurTextureUniform, 0);
                GL20.glUniform2f(blurInSizeUniform, (float) w, (float) h);
                GL20.glUniform1f(blurSizeUniform, blurSum);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            } else if (doBloom) {
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, swapFbo);
                GL11.glViewport(0, 0, w, h);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, mainFb.framebufferTexture);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

                GL20.glUseProgram(bloomProgram);
                GL20.glUniform1i(bloomTextureUniform, 0);
                GL20.glUniform1f(bloomIntensityUniform, bloomSum);
                GL20.glUniform1f(bloomExponentUniform, 0.2F);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);

                mainFb.bindFramebuffer(true);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, swapTexture);
                GL20.glUseProgram(blurProgram);
                GL20.glUniform1i(blurTextureUniform, 0);
                GL20.glUniform2f(blurInSizeUniform, (float) w, (float) h);
                GL20.glUniform1f(blurSizeUniform, 0.0F);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            } else {
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, swapFbo);
                GL11.glViewport(0, 0, w, h);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, mainFb.framebufferTexture);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

                GL20.glUseProgram(blurProgram);
                GL20.glUniform1i(blurTextureUniform, 0);
                GL20.glUniform2f(blurInSizeUniform, (float) w, (float) h);
                GL20.glUniform1f(blurSizeUniform, 0.0F);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);

                mainFb.bindFramebuffer(true);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, swapTexture);
                GL20.glUniform1f(blurSizeUniform, blurSum);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            }
        } catch (Throwable ignored) {
            releaseSwapTarget();
        } finally {
            mainFb.setFramebufferFilter(previousFilter);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTex0);
            GL13.glActiveTexture(previousActiveTex);
            GL30.glBindVertexArray(previousVao);
            GL20.glUseProgram(previousProgram);
            GL11.glPopAttrib();
            mainFb.bindFramebuffer(true);
        }
    }

    private static boolean ensureSwapTarget(int width, int height) {
        if (swapFbo != 0 && swapWidth == width && swapHeight == height) {
            return true;
        }
        releaseSwapTarget();

        swapTexture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, swapTexture);
        GL11.glTexImage2D(
            GL11.GL_TEXTURE_2D,
            0,
            GL11.GL_RGBA8,
            width,
            height,
            0,
            GL11.GL_RGBA,
            GL11.GL_UNSIGNED_BYTE,
            (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);

        swapFbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, swapFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, swapTexture, 0);
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            releaseSwapTarget();
            return false;
        }
        swapWidth = width;
        swapHeight = height;
        return true;
    }

    private static void releaseSwapTarget() {
        if (swapFbo != 0) {
            GL30.glDeleteFramebuffers(swapFbo);
            swapFbo = 0;
        }
        if (swapTexture != 0) {
            GL11.glDeleteTextures(swapTexture);
            swapTexture = 0;
        }
        swapWidth = 0;
        swapHeight = 0;
    }

    private static boolean ensureShadersCompiled() {
        if (shaderCompileFailed) return false;
        if (shaderCompileAttempted) return bloomProgram != 0 && blurProgram != 0 && emptyVao != 0;
        shaderCompileAttempted = true;

        try {
            String vertSrc = "#version 330 core\n" + "out vec2 v_TexCoord;\n"
                + "void main() {\n"
                + "    v_TexCoord = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);\n"
                + "    gl_Position = vec4(v_TexCoord * 2.0 - 1.0, 0.0, 1.0);\n"
                + "}\n";

            String bloomFragSrc = "#version 330 core\n" + "in vec2 v_TexCoord;\n"
                + "uniform sampler2D u_Texture;\n"
                + "uniform float u_Intensity;\n"
                + "uniform float u_Exponent;\n"
                + "out vec4 fragColor;\n"
                + "void main() {\n"
                + "    vec4 baseSample = texture(u_Texture, v_TexCoord);\n"
                + "    if (u_Intensity <= 0.0001) {\n"
                + "        fragColor = baseSample;\n"
                + "        return;\n"
                + "    }\n"
                + "    vec2 center = vec2(0.5, 0.5);\n"
                + "    vec3 accum = baseSample.rgb;\n"
                + "    int sampleCount = max(int(128.0 * u_Exponent), 1);\n"
                + "    float sampleCountF = float(sampleCount);\n"
                + "    for (int i = 1; i <= sampleCount; i++) {\n"
                + "        float scale = pow(float(i) / sampleCountF, u_Exponent);\n"
                + "        vec2 pos = clamp((v_TexCoord - center) * scale + center, 0.0, 1.0);\n"
                + "        accum += texture(u_Texture, pos).rgb * u_Intensity;\n"
                + "    }\n"
                + "    vec3 radial = accum / (sampleCountF * u_Intensity + 1.0);\n"
                + "    vec3 highlights = max(radial - vec3(0.32), vec3(0.0));\n"
                + "    vec3 lit = mix(baseSample.rgb, radial, clamp(u_Intensity * 0.9, 0.0, 0.85))\n"
                + "             * (1.0 + u_Intensity * 0.9)\n"
                + "             + highlights * (u_Intensity * 2.2);\n"
                + "    vec3 mapped = lit / (vec3(1.0) + max(lit - vec3(0.75), vec3(0.0)) * 0.65);\n"
                + "    fragColor = vec4(clamp(mapped, 0.0, 1.0), baseSample.a);\n"
                + "}\n";

            String blurFragSrc = "#version 330 core\n" + "in vec2 v_TexCoord;\n"
                + "uniform sampler2D u_Texture;\n"
                + "uniform vec2 u_InSize;\n"
                + "uniform float u_Size;\n"
                + "out vec4 fragColor;\n"
                + "void main() {\n"
                + "    vec4 baseSample = texture(u_Texture, v_TexCoord);\n"
                + "    if (u_Size <= 0.0002) {\n"
                + "        fragColor = baseSample;\n"
                + "        return;\n"
                + "    }\n"
                + "    float ratio = u_InSize.y / max(u_InSize.x, 1.0);\n"
                + "    float radius = min(u_Size, 0.11);\n"
                + "    float stepSize = max(radius / 7.0, 0.0004);\n"
                + "    vec3 mixColor = baseSample.rgb;\n"
                + "    float count = 1.0;\n"
                + "    int divisions = int(floor(6.0 + min(radius * 120.0, 14.0)));\n"
                + "    for (float d = stepSize; d <= radius; d += stepSize) {\n"
                + "        for (int i = 0; i < divisions; i++) {\n"
                + "            float theta = 6.2831853 * (float(i) / float(divisions));\n"
                + "            vec2 coord = v_TexCoord + vec2(cos(theta) * d * ratio, sin(theta) * d);\n"
                + "            if (coord.x < 0.0 || coord.x > 1.0 || coord.y < 0.0 || coord.y > 1.0) continue;\n"
                + "            mixColor += texture(u_Texture, coord).rgb;\n"
                + "            count += 1.0;\n"
                + "        }\n"
                + "    }\n"
                + "    fragColor = vec4(mixColor / count, baseSample.a);\n"
                + "}\n";

            bloomProgram = linkProgram(vertSrc, bloomFragSrc);
            blurProgram = linkProgram(vertSrc, blurFragSrc);
            if (bloomProgram == 0 || blurProgram == 0) {
                shaderCompileFailed = true;
                return false;
            }

            bloomTextureUniform = GL20.glGetUniformLocation(bloomProgram, "u_Texture");
            bloomIntensityUniform = GL20.glGetUniformLocation(bloomProgram, "u_Intensity");
            bloomExponentUniform = GL20.glGetUniformLocation(bloomProgram, "u_Exponent");

            blurTextureUniform = GL20.glGetUniformLocation(blurProgram, "u_Texture");
            blurInSizeUniform = GL20.glGetUniformLocation(blurProgram, "u_InSize");
            blurSizeUniform = GL20.glGetUniformLocation(blurProgram, "u_Size");

            emptyVao = GL30.glGenVertexArrays();
            return emptyVao != 0;
        } catch (Throwable t) {
            shaderCompileFailed = true;
            return false;
        }
    }

    private static int linkProgram(String vertSrc, String fragSrc) {
        int vs = GL20.glCreateShader(GL20.GL_VERTEX_SHADER);
        GL20.glShaderSource(vs, vertSrc);
        GL20.glCompileShader(vs);
        if (GL20.glGetShaderi(vs, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            GL20.glDeleteShader(vs);
            return 0;
        }

        int fs = GL20.glCreateShader(GL20.GL_FRAGMENT_SHADER);
        GL20.glShaderSource(fs, fragSrc);
        GL20.glCompileShader(fs);
        if (GL20.glGetShaderi(fs, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            GL20.glDeleteShader(vs);
            GL20.glDeleteShader(fs);
            return 0;
        }

        int prog = GL20.glCreateProgram();
        GL20.glAttachShader(prog, vs);
        GL20.glAttachShader(prog, fs);
        GL20.glLinkProgram(prog);
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
        if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            GL20.glDeleteProgram(prog);
            return 0;
        }
        return prog;
    }

    private void cloudletWrapper(CursedTorex cloud, double camX, double camY, double camZ, float partialTicks) {
        if (cloud.cloudlets.isEmpty()) return;

        GL11.glPushMatrix();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.0F);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDepthMask(false);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        RenderHelper.disableStandardItemLighting();

        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(CLOUDLET_TEX);

        this.sortCameraX = camX;
        this.sortCameraY = camY;
        this.sortCameraZ = camZ;
        this.sortedCloudlets.clear();
        this.sortedCloudlets.addAll(cloud.cloudlets);
        if (this.sortedCloudlets.size() > 1) {
            Collections.sort(this.sortedCloudlets, this.cloudSorter);
        }

        Tessellator tess = Tessellator.instance;
        int total = this.sortedCloudlets.size();
        for (int start = 0; start < total; start += CLOUDLET_SLICE_SIZE) {
            int end = Math.min(start + CLOUDLET_SLICE_SIZE, total);

            // Проход 1: аддитивное раскалённое свечение ядра
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            tess.startDrawingQuads();
            for (int i = start; i < end; i++) {
                Cloudlet cl = this.sortedCloudlets.get(i);
                if (cl.type == TorexType.CONDENSATION) continue;
                Vec3 vec = cl.getInterpPos(partialTicks);
                tessellateCloudlet(
                    tess,
                    0.0F,
                    vec.xCoord - cloud.initPosX,
                    vec.yCoord - cloud.initPosY,
                    vec.zCoord - cloud.initPosZ,
                    cl,
                    partialTicks,
                    true);
            }
            tess.draw();

            // Проход 2: плотный дым и конденсационные кольца
            OpenGlHelper.glBlendFunc(770, 771, 1, 0);
            tess.startDrawingQuads();
            for (int i = start; i < end; i++) {
                Cloudlet cl = this.sortedCloudlets.get(i);
                Vec3 vec = cl.getInterpPos(partialTicks);
                tessellateCloudlet(
                    tess,
                    0.35F,
                    vec.xCoord - cloud.initPosX,
                    vec.yCoord - cloud.initPosY,
                    vec.zCoord - cloud.initPosZ,
                    cl,
                    partialTicks,
                    false);
            }
            tess.draw();
        }

        this.sortedCloudlets.clear();
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_BLEND);
        RenderHelper.enableStandardItemLighting();
        GL11.glPopMatrix();
    }

    private void flareWrapper(CursedTorex cloud, float partialTicks, float flareDuration) {
        GL11.glPushMatrix();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.0F);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDepthMask(false);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        RenderHelper.disableStandardItemLighting();

        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(FLARE_TEX);

        float progress = Math.min(1.0F, (cloud.ticksExisted + partialTicks) / Math.max(flareDuration, 1.0F));
        float alpha = (float) Math.pow(1.0F - progress, 2.2D);
        Random rand = new Random(cloud.getEntityId());

        Tessellator tess = Tessellator.instance;
        tess.startDrawingQuads();
        for (int i = 0; i < 3; i++) {
            float x = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
            float y = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
            float z = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
            tessellateFlare(tess, x, y + cloud.coreHeight, z, (float) (10.0D * cloud.rollerSize), alpha);
        }
        tess.draw();

        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_BLEND);
        RenderHelper.enableStandardItemLighting();
        GL11.glPopMatrix();
    }

    private void flashWrapper(CursedTorex cloud, float interp, float flashDuration) {
        if (cloud.ticksExisted + interp > flashDuration * 6.0F) return;

        float scale = (float) cloud.getScale();
        double intensity = (cloud.ticksExisted + interp) / Math.max(flashDuration, 1.0F) * 2.0D;

        if (intensity < 1.0D) {
            double eased = 1.0D - (1.0D - intensity) * (1.0D - intensity);
            renderFlash(scale * (float) eased, 50.0D, cloud.coreHeight, 1.0D);
        } else {
            double size = Math.pow(Math.min(intensity, 20.0D), 0.5D);
            double alpha = Math.max(1.0D - Math.pow((intensity - 1.0D) / 8.0D, 0.5D), 0.0D);
            if (alpha > 0.002D) {
                renderFlash(scale * (float) size, 50.0D, cloud.coreHeight, alpha);
            }
        }
    }

    private void renderFlash(float scale, double intensity, double height, double alpha) {
        GL11.glPushMatrix();
        GL11.glScalef(0.2F, 0.2F, 0.2F);
        GL11.glTranslated(0.0D, height * 4.0D, 0.0D);

        RenderHelper.disableStandardItemLighting();
        boolean texWasEnabled = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.0F);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glDepthMask(false);

        Random random = new Random(432L);
        double[] m = new double[] { 1, 0, 0, 0, 1, 0, 0, 0, 1 };
        float a = (float) alpha;

        Tessellator tess = Tessellator.instance;
        tess.startDrawingQuads();
        for (int i = 0; i < 300; i++) {
            rotX(m, random.nextFloat() * 360.0F);
            rotY(m, random.nextFloat() * 360.0F);
            rotZ(m, random.nextFloat() * 360.0F);
            rotX(m, random.nextFloat() * 360.0F);
            rotY(m, random.nextFloat() * 360.0F);

            double vert1 = (random.nextFloat() * 20.0F + 15.0F) * (intensity * scale);
            double vert2 = (random.nextFloat() * 2.0F + 3.0F) * (intensity * scale);

            double p1x = m[0] * (-0.866D * vert2) + m[1] * vert1 + m[2] * (-0.5D * vert2);
            double p1y = m[3] * (-0.866D * vert2) + m[4] * vert1 + m[5] * (-0.5D * vert2);
            double p1z = m[6] * (-0.866D * vert2) + m[7] * vert1 + m[8] * (-0.5D * vert2);

            double p2x = m[0] * (0.866D * vert2) + m[1] * vert1 + m[2] * (-0.5D * vert2);
            double p2y = m[3] * (0.866D * vert2) + m[4] * vert1 + m[5] * (-0.5D * vert2);
            double p2z = m[6] * (0.866D * vert2) + m[7] * vert1 + m[8] * (-0.5D * vert2);

            double p3x = m[1] * vert1 + m[2] * vert2;
            double p3y = m[4] * vert1 + m[5] * vert2;
            double p3z = m[7] * vert1 + m[8] * vert2;

            addFlashTriQuad(tess, a, p1x, p1y, p1z, p2x, p2y, p2z);
            addFlashTriQuad(tess, a, p2x, p2y, p2z, p3x, p3y, p3z);
            addFlashTriQuad(tess, a, p3x, p3y, p3z, p1x, p1y, p1z);
        }
        tess.draw();

        GL11.glDepthMask(true);
        if (!cullWasEnabled) GL11.glDisable(GL11.GL_CULL_FACE);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (texWasEnabled) GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        RenderHelper.enableStandardItemLighting();
        GL11.glPopMatrix();
    }

    private static void addFlashTriQuad(Tessellator tess, float alpha, double ax, double ay, double az, double bx,
        double by, double bz) {
        tess.setColorRGBA_F(1.0F, 1.0F, 1.0F, alpha);
        tess.addVertex(0.0D, 0.0D, 0.0D);
        tess.setColorRGBA_F(1.0F, 1.0F, 1.0F, 0.0F);
        tess.addVertex(ax, ay, az);
        tess.addVertex(bx, by, bz);
        tess.addVertex(bx, by, bz);
    }

    private static void rotX(double[] m, float deg) {
        double rad = Math.toRadians(deg);
        double c = Math.cos(rad);
        double s = Math.sin(rad);
        for (int r = 0; r < 3; r++) {
            int i = r * 3;
            double m1 = m[i + 1];
            double m2 = m[i + 2];
            m[i + 1] = m1 * c + m2 * s;
            m[i + 2] = -m1 * s + m2 * c;
        }
    }

    private static void rotY(double[] m, float deg) {
        double rad = Math.toRadians(deg);
        double c = Math.cos(rad);
        double s = Math.sin(rad);
        for (int r = 0; r < 3; r++) {
            int i = r * 3;
            double m0 = m[i];
            double m2 = m[i + 2];
            m[i] = m0 * c - m2 * s;
            m[i + 2] = m0 * s + m2 * c;
        }
    }

    private static void rotZ(double[] m, float deg) {
        double rad = Math.toRadians(deg);
        double c = Math.cos(rad);
        double s = Math.sin(rad);
        for (int r = 0; r < 3; r++) {
            int i = r * 3;
            double m0 = m[i];
            double m1 = m[i + 1];
            m[i] = m0 * c + m1 * s;
            m[i + 1] = -m0 * s + m1 * c;
        }
    }

    private void tessellateCloudlet(Tessellator tess, float minBrightness, double posX, double posY, double posZ,
        Cloudlet cloud, float partialTicks, boolean additive) {
        float a = cloud.getAlpha();
        if (a <= 0.001F) return;

        float scale = cloud.getScale();
        if (scale <= 0.001F) return;

        float f1 = ActiveRenderInfo.rotationX;
        float f2 = ActiveRenderInfo.rotationZ;
        float f3 = ActiveRenderInfo.rotationYZ;
        float f4 = ActiveRenderInfo.rotationXY;
        float f5 = ActiveRenderInfo.rotationXZ;

        float brightness = cloud.type == TorexType.CONDENSATION ? 0.9F : 0.75F * cloud.colorMod;
        Vec3 color = cloud.getInterpColor(partialTicks);

        float r = Math.min(1.0F, Math.max(minBrightness, (float) color.xCoord * brightness));
        float g = Math.min(1.0F, Math.max(minBrightness, (float) color.yCoord * brightness));
        float b = Math.min(1.0F, Math.max(minBrightness, (float) color.zCoord * brightness));

        if (additive) {
            r = Math.max(r * 1.2F - 0.2F, 0.0F);
            g = Math.max(g * 1.2F - 0.2F, 0.0F);
            b = Math.max(b * 1.2F - 0.2F, 0.0F);
            if (r <= 0.002F && g <= 0.002F && b <= 0.002F) return;
        } else {
            float br2 = ((r + g + b) / 3.0F - 0.25F) * 1.5F;
            a *= Math.max(0.0F, 1.0F - Math.max(br2, 0.0F));
            if (a <= 0.001F) return;
        }

        tess.setColorRGBA_F(r, g, b, Math.min(1.0F, Math.max(0.0F, a)));
        tess.addVertexWithUV(
            posX - f1 * scale - f3 * scale,
            posY - f5 * scale,
            posZ - f2 * scale - f4 * scale,
            1.0D,
            1.0D);
        tess.addVertexWithUV(
            posX - f1 * scale + f3 * scale,
            posY + f5 * scale,
            posZ - f2 * scale + f4 * scale,
            1.0D,
            0.0D);
        tess.addVertexWithUV(
            posX + f1 * scale + f3 * scale,
            posY + f5 * scale,
            posZ + f2 * scale + f4 * scale,
            0.0D,
            0.0D);
        tess.addVertexWithUV(
            posX + f1 * scale - f3 * scale,
            posY - f5 * scale,
            posZ + f2 * scale - f4 * scale,
            0.0D,
            1.0D);
    }

    private void tessellateFlare(Tessellator tess, double posX, double posY, double posZ, float scale, float a) {
        if (a <= 0.001F || scale <= 0.001F) return;

        float f1 = ActiveRenderInfo.rotationX;
        float f2 = ActiveRenderInfo.rotationZ;
        float f3 = ActiveRenderInfo.rotationYZ;
        float f4 = ActiveRenderInfo.rotationXY;
        float f5 = ActiveRenderInfo.rotationXZ;

        tess.setColorRGBA_F(1.0F, 1.0F, 1.0F, Math.min(1.0F, Math.max(0.0F, a)));
        tess.addVertexWithUV(
            posX - f1 * scale - f3 * scale,
            posY - f5 * scale,
            posZ - f2 * scale - f4 * scale,
            1.0D,
            1.0D);
        tess.addVertexWithUV(
            posX - f1 * scale + f3 * scale,
            posY + f5 * scale,
            posZ - f2 * scale + f4 * scale,
            1.0D,
            0.0D);
        tess.addVertexWithUV(
            posX + f1 * scale + f3 * scale,
            posY + f5 * scale,
            posZ + f2 * scale + f4 * scale,
            0.0D,
            0.0D);
        tess.addVertexWithUV(
            posX + f1 * scale - f3 * scale,
            posY - f5 * scale,
            posZ + f2 * scale - f4 * scale,
            0.0D,
            1.0D);
    }
}
