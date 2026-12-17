// SPDX-FileCopyrightText: 2024 Alcater <alcater.fallout4@gmail.com>
// SPDX-FileCopyrightText: 2025-2026 Leafia
// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-FileCopyrightText: 2026 bufka2011 (1.7.10 port)
// SPDX-License-Identifier: LGPL-3.0-only
package com.bufka.cursedexplosions.client.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Random;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;

import org.lwjgl.opengl.GL11;

import com.bufka.cursedexplosions.torex.CursedTorex;
import com.bufka.cursedexplosions.torex.CursedTorex.Cloudlet;
import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.main.MainRegistry;
import com.hbm.main.ModEventHandlerClient;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class CursedTorexRender extends Render {

    private static final ResourceLocation cloudletTex = new ResourceLocation("hbm:textures/particle/particle_base.png");
    private static final ResourceLocation flareTex = new ResourceLocation("hbm:textures/particle/flare.png");

    public static final int flashBaseDuration = 15;
    public static final int flareBaseDuration = 600;

    private final WeakHashMap<EntityNukeTorex, CursedTorex> simCache = new WeakHashMap<EntityNukeTorex, CursedTorex>();
    private final ArrayList<Cloudlet> sortedCloudlets = new ArrayList<Cloudlet>();
    private double sortCameraX;
    private double sortCameraY;
    private double sortCameraZ;

    private long shakeEndMs = 0L;
    private long shakeDurationMs = 1L;
    private float shakeMaxDeg = 0F;
    private boolean shakeApplied = false;
    private float savedYaw;
    private float savedPrevYaw;
    private float savedPitch;
    private float savedPrevPitch;

    private final Comparator<Cloudlet> cloudSorter = new Comparator<Cloudlet>() {

        @Override
        public int compare(Cloudlet first, Cloudlet second) {
            double fx = sortCameraX - first.initPosX;
            double fy = sortCameraY - first.initPosY;
            double fz = sortCameraZ - first.initPosZ;
            double sx = sortCameraX - second.initPosX;
            double sy = sortCameraY - second.initPosY;
            double sz = sortCameraZ - second.initPosZ;
            double d1 = fx * fx + fy * fy + fz * fz;
            double d2 = sx * sx + sy * sy + sz * sz;
            return Double.compare(d2, d1);
        }
    };

    public CursedTorexRender() {
        this.shadowSize = 0.0F;
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float entityYaw, float partialTicks) {
        if (entity instanceof EntityNukeTorex) {
            renderOrigTorex((EntityNukeTorex) entity, x, y, z, partialTicks);
        } else if (entity instanceof CursedTorex) {
            renderCursed((CursedTorex) entity, null, x, y, z, partialTicks);
        }
    }

    private void renderOrigTorex(EntityNukeTorex orig, double x, double y, double z, float partialTicks) {
        if (orig.worldObj == null) return;

        CursedTorex sim = simCache.get(orig);
        if (sim == null || sim.worldObj != orig.worldObj || orig.ticksExisted < sim.ticksExisted) {
            sim = new CursedTorex(orig.worldObj);
            sim.setPosition(orig.posX, orig.posY, orig.posZ);
            sim.initPosX = orig.posX;
            sim.initPosY = orig.posY;
            sim.initPosZ = orig.posZ;
            sim.lastSpawnY = orig.posY - 3.0D;
            sim.setScale((float) orig.getScale());
            sim.setType(
                orig.getDataWatcher()
                    .getWatchableObjectInt(11));
            simCache.put(orig, sim);
        } else if (orig.ticksExisted <= 10) {
            float syncedScale = (float) orig.getScale();
            if (Math.abs((float) sim.getScale() - syncedScale) > 0.001F) {
                sim.setScale(syncedScale);
            }
            int syncedType = orig.getDataWatcher()
                .getWatchableObjectInt(11);
            if (sim.getType() != (byte) syncedType) {
                sim.setType(syncedType);
            }
        }

        int target = Math.max(1, orig.ticksExisted);
        int guard = 0;
        while (sim.ticksExisted < target && guard < 40) {
            sim.ticksExisted++;
            sim.onUpdate();
            guard++;
        }

        renderCursed(sim, orig, x, y, z, partialTicks);
    }

    private void renderCursed(CursedTorex cloud, EntityNukeTorex orig, double x, double y, double z,
        float partialTicks) {
        if (!cloud.isValid()) return;

        Minecraft mc = Minecraft.getMinecraft();
        float scale = (float) cloud.getScale();
        float flashDuration = scale * flashBaseDuration;
        float flareDuration = scale * flareBaseDuration;

        if (cloud.ticksExisted < 10 && System.currentTimeMillis() - ModEventHandlerClient.flashTimestamp > 1_000L) {
            ModEventHandlerClient.flashTimestamp = System.currentTimeMillis();
        }

        doScreenShake(cloud, orig, scale * 100F);

        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);

        boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
        if (fog) GL11.glDisable(GL11.GL_FOG);

        cloudletWrapper(mc, cloud, partialTicks);

        if (cloud.ticksExisted < flareDuration + 1) {
            flareWrapper(mc, cloud, partialTicks, flareDuration);
        }

        flashWrapper(cloud, partialTicks, flashDuration);

        if (fog) GL11.glEnable(GL11.GL_FOG);
        GL11.glPopMatrix();
    }

    private void doScreenShake(CursedTorex cloud, EntityNukeTorex orig, float amplitude) {
        if (cloud.ticksExisted > 300) return;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        if (player == null) return;

        double dx = player.posX - cloud.initPosX;
        double dy = player.posY - cloud.initPosY;
        double dz = player.posZ - cloud.initPosZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double shockwaveDistance = dist - cloud.ticksExisted * 1.5D * CursedTorex.animationSpeedShk
            + cloud.getScale() * flashBaseDuration * 6.0D * CursedTorex.animationSpeedShk;
        if (shockwaveDistance > 10.0D) return;

        if (!cloud.reachedPlayer) {
            cloud.reachedPlayer = true;

            if (System.currentTimeMillis() - ModEventHandlerClient.shakeTimestamp > 1_000L) {
                ModEventHandlerClient.shakeTimestamp = System.currentTimeMillis();
            }

            if (orig == null || !orig.didPlaySound) {
                if (orig != null) orig.didPlaySound = true;
                String explosionSound = amplitude > 48F ? "hbm:weapon.nuclearExplosion" : "hbm:weapon.mukeExplosion";
                MainRegistry.proxy.playSoundClient(
                    cloud.initPosX,
                    cloud.initPosY,
                    cloud.initPosZ,
                    explosionSound,
                    amplitude > 48F ? 10_000F : 15F,
                    0.85F + mc.theWorld.rand.nextFloat() * 0.15F);
            }

            MainRegistry.proxy.playSoundClient(
                cloud.initPosX,
                cloud.initPosY,
                cloud.initPosZ,
                "ambient.weather.thunder",
                Math.min(100F, amplitude),
                0.8F + mc.theWorld.rand.nextFloat() * 0.2F);

            double safeDist = Math.max(dist, 1.0D);
            double push = Math.min(2.2D, (amplitude * 0.015D) / Math.max(1.0D, safeDist * 0.05D));
            player.motionX += (dx / safeDist) * push;
            player.motionY += Math.min(0.65D, push * 0.35D);
            player.motionZ += (dz / safeDist) * push;

            float deg = Math.min(16.0F, (float) (amplitude / Math.max(10.0D, dist * 0.25D)));
            triggerCameraShake(deg, 2200L);

            player.hurtTime = 15;
            player.maxHurtTime = 15;
            player.attackedAtYaw = 0F;
        }
    }

    private void triggerCameraShake(float maxDeg, long durationMs) {
        if (maxDeg <= 0.05F) return;
        this.shakeMaxDeg = Math.max(this.shakeMaxDeg, maxDeg);
        this.shakeDurationMs = durationMs;
        this.shakeEndMs = System.currentTimeMillis() + durationMs;
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        if (player == null || mc.theWorld == null) {
            shakeApplied = false;
            return;
        }

        if (event.phase == TickEvent.Phase.START) {
            long now = System.currentTimeMillis();
            if (now < shakeEndMs && shakeDurationMs > 0L) {
                float progress = (float) (shakeEndMs - now) / (float) shakeDurationMs;
                float amp = shakeMaxDeg * progress * progress;
                double t = now * 0.045D;
                float dyaw = (float) (Math.sin(t * 1.7D) * amp);
                float dpitch = (float) (Math.cos(t * 2.3D) * amp * 0.85F);

                savedYaw = player.rotationYaw;
                savedPrevYaw = player.prevRotationYaw;
                savedPitch = player.rotationPitch;
                savedPrevPitch = player.prevRotationPitch;

                player.rotationYaw += dyaw;
                player.prevRotationYaw += dyaw;
                player.rotationPitch += dpitch;
                player.prevRotationPitch += dpitch;
                shakeApplied = true;
            } else {
                shakeMaxDeg = 0F;
            }
        } else if (shakeApplied) {
            player.rotationYaw = savedYaw;
            player.prevRotationYaw = savedPrevYaw;
            player.rotationPitch = savedPitch;
            player.prevRotationPitch = savedPrevPitch;
            shakeApplied = false;
        }
    }

    private void cloudletWrapper(Minecraft mc, CursedTorex cloud, float partialTicks) {
        if (cloud.cloudlets.isEmpty()) return;

        GL11.glPushMatrix();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.0F);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDepthMask(false);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        RenderHelper.disableStandardItemLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

        mc.getTextureManager()
            .bindTexture(cloudletTex);

        EntityLivingBase cam = mc.renderViewEntity != null ? mc.renderViewEntity : mc.thePlayer;
        if (cam != null) {
            sortCameraX = cam.posX;
            sortCameraY = cam.posY;
            sortCameraZ = cam.posZ;
        } else {
            sortCameraX = cloud.initPosX;
            sortCameraY = cloud.initPosY;
            sortCameraZ = cloud.initPosZ;
        }

        sortedCloudlets.clear();
        sortedCloudlets.addAll(cloud.cloudlets);
        sortedCloudlets.sort(cloudSorter);

        Tessellator tess = Tessellator.instance;

        // Проход 1: базовый дым и конденсационные кольца
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        tess.startDrawingQuads();
        for (int i = 0; i < sortedCloudlets.size(); i++) {
            Cloudlet c = sortedCloudlets.get(i);
            Vec3 vec = c.getInterpPos(partialTicks);
            tessellateCloudlet(
                tess,
                0.35F,
                vec.xCoord - cloud.initPosX,
                vec.yCoord - cloud.initPosY,
                vec.zCoord - cloud.initPosZ,
                c,
                partialTicks,
                false);
        }
        tess.draw();

        // Проход 2: аддитивное раскалённое свечение ядра (HDR)
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        tess.startDrawingQuads();
        for (int i = 0; i < sortedCloudlets.size(); i++) {
            Cloudlet c = sortedCloudlets.get(i);
            if (c.type == CursedTorex.TorexType.CONDENSATION) continue;
            Vec3 vec = c.getInterpPos(partialTicks);
            tessellateCloudlet(
                tess,
                0.0F,
                vec.xCoord - cloud.initPosX,
                vec.yCoord - cloud.initPosY,
                vec.zCoord - cloud.initPosZ,
                c,
                partialTicks,
                true);
        }
        tess.draw();

        sortedCloudlets.clear();

        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_BLEND);
        RenderHelper.enableStandardItemLighting();
        GL11.glPopMatrix();
    }

    private void tessellateCloudlet(Tessellator tess, float minBrightness, double posX, double posY, double posZ,
        Cloudlet cloud, float partialTicks, boolean additive) {
        float a = cloud.getAlpha();
        if (a <= 0.001F) return;

        float scale = cloud.getScale();
        float f1 = ActiveRenderInfo.rotationX;
        float f2 = ActiveRenderInfo.rotationZ;
        float f3 = ActiveRenderInfo.rotationYZ;
        float f4 = ActiveRenderInfo.rotationXY;
        float f5 = ActiveRenderInfo.rotationXZ;

        float brightness = cloud.type == CursedTorex.TorexType.CONDENSATION ? 0.9F : 0.75F * cloud.colorMod;
        Vec3 color = cloud.getInterpColor(partialTicks);

        float r = Math.max(minBrightness, (float) color.xCoord * brightness);
        float g = Math.max(minBrightness, (float) color.yCoord * brightness);
        float b = Math.max(minBrightness, (float) color.zCoord * brightness);

        r = Math.min(1F, r);
        g = Math.min(1F, g);
        b = Math.min(1F, b);

        if (additive) {
            r = Math.max(r * 1.2F - 0.2F, 0F);
            g = Math.max(g * 1.2F - 0.2F, 0F);
            b = Math.max(b * 1.2F - 0.2F, 0F);
            if (r <= 0.002F && g <= 0.002F && b <= 0.002F) return;
        } else {
            float br2 = ((r + g + b) / 3F - 0.25F) * 1.5F;
            a *= Math.max(0F, 1F - Math.max(br2, 0F));
            if (a <= 0.001F) return;
        }

        tess.setColorRGBA_F(r, g, b, a);
        tess.addVertexWithUV(posX - f1 * scale - f3 * scale, posY - f5 * scale, posZ - f2 * scale - f4 * scale, 1, 1);
        tess.addVertexWithUV(posX - f1 * scale + f3 * scale, posY + f5 * scale, posZ - f2 * scale + f4 * scale, 1, 0);
        tess.addVertexWithUV(posX + f1 * scale + f3 * scale, posY + f5 * scale, posZ + f2 * scale + f4 * scale, 0, 0);
        tess.addVertexWithUV(posX + f1 * scale - f3 * scale, posY - f5 * scale, posZ + f2 * scale - f4 * scale, 0, 1);
    }

    private void flareWrapper(Minecraft mc, CursedTorex cloud, float partialTicks, float flareDuration) {
        GL11.glPushMatrix();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.0F);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDepthMask(false);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        RenderHelper.disableStandardItemLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

        mc.getTextureManager()
            .bindTexture(flareTex);

        Tessellator tess = Tessellator.instance;
        tess.startDrawingQuads();

        double age = Math.min(cloud.ticksExisted + partialTicks, flareDuration);
        float alpha = (float) Math.min(1D, (flareDuration - age) / flareDuration);
        Random rand = new Random(cloud.getEntityId());

        for (int i = 0; i < 3; i++) {
            float fx = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
            float fy = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
            float fz = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
            tessellateFlare(tess, fx, fy + cloud.coreHeight, fz, (float) (10 * cloud.rollerSize), alpha);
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

    private void tessellateFlare(Tessellator tess, double posX, double posY, double posZ, float scale, float a) {
        float f1 = ActiveRenderInfo.rotationX;
        float f2 = ActiveRenderInfo.rotationZ;
        float f3 = ActiveRenderInfo.rotationYZ;
        float f4 = ActiveRenderInfo.rotationXY;
        float f5 = ActiveRenderInfo.rotationXZ;

        tess.setColorRGBA_F(1F, 1F, 1F, a);
        tess.addVertexWithUV(posX - f1 * scale - f3 * scale, posY - f5 * scale, posZ - f2 * scale - f4 * scale, 1, 1);
        tess.addVertexWithUV(posX - f1 * scale + f3 * scale, posY + f5 * scale, posZ - f2 * scale + f4 * scale, 1, 0);
        tess.addVertexWithUV(posX + f1 * scale + f3 * scale, posY + f5 * scale, posZ + f2 * scale + f4 * scale, 0, 0);
        tess.addVertexWithUV(posX + f1 * scale - f3 * scale, posY - f5 * scale, posZ + f2 * scale - f4 * scale, 0, 1);
    }

    private void flashWrapper(CursedTorex cloud, float interp, float flashDuration) {
        if (cloud.ticksExisted + interp > flashDuration * 6.0F) return;

        float scale = (float) cloud.getScale();
        double intensity = (cloud.ticksExisted + interp) / flashDuration * 2.0D;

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
        GL11.glTranslated(0, height * 4.0D, 0);

        RenderHelper.disableStandardItemLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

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

        // Все 300 3D-лучей вспышки собираем одним батчем GL_QUADS (без GL_TRIANGLE_FAN — 100% совместимо с Angelica)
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
        GL11.glColor4f(1F, 1F, 1F, 1F);
        if (texWasEnabled) GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        RenderHelper.enableStandardItemLighting();
        GL11.glPopMatrix();
    }

    private static void addFlashTriQuad(Tessellator tess, float alpha, double ax, double ay, double az, double bx,
        double by, double bz) {
        tess.setColorRGBA_F(1.0F, 1.0F, 1.0F, alpha);
        tess.addVertex(0D, 0D, 0D);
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

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return cloudletTex;
    }
}
