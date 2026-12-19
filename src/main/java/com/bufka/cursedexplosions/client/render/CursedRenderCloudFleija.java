// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2025 Leafia, movblock)
package com.bufka.cursedexplosions.client.render;

import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;

import org.lwjgl.opengl.GL11;

import com.bufka.cursedexplosions.client.particle.ParticleFleijaCloud;
import com.hbm.entity.effect.EntityCloudFleija;
import com.hbm.main.ResourceManager;

public class CursedRenderCloudFleija extends Render {

    private final WeakHashMap<EntityCloudFleija, Integer> lastParticleTick = new WeakHashMap<EntityCloudFleija, Integer>();

    private static double expoIn(double x) {
        double t = MathHelper.clamp_double(x, 0.0D, 1.0D);
        return t <= 0.0D ? 0.0D : Math.pow(2.0D, (t - 1.0D) * 10.0D);
    }

    private void spawnRingParticles(EntityCloudFleija cloud, double radius) {
        if (radius <= 0.1D || cloud.worldObj == null) {
            return;
        }
        float yaw = cloud.worldObj.rand.nextFloat() * 360.0F;
        float pitch = cloud.worldObj.rand.nextFloat() * 120.0F - 60.0F;
        Vec3 forwardDir = fromPitchYaw(pitch, yaw);
        Vec3 rightVec = fromPitchYaw(0.0F, yaw + 90.0F);
        double length = radius * 0.8D;
        double theta = 1.0D / (2.0D * radius * Math.PI);
        double step = 1.0D / theta;
        for (double offs = 0.0D; offs < length / theta; offs += step) {
            double c = Math.cos(theta * offs);
            double sn = Math.sin(theta * offs);
            Vec3 forward = Vec3.createVectorHelper(forwardDir.xCoord * c, forwardDir.yCoord * c, forwardDir.zCoord * c);
            Vec3 right = Vec3.createVectorHelper(rightVec.xCoord * sn, rightVec.yCoord * sn, rightVec.zCoord * sn);
            int limit = (offs == 0.0D) ? 1 : -1;
            for (int i = -1; i <= limit; i++) {
                Minecraft.getMinecraft().effectRenderer
                    .addEffect(new ParticleFleijaCloud(cloud.worldObj, forward, right, cloud));
            }
        }
    }

    private static Vec3 fromPitchYaw(float pitch, float yaw) {
        float f = MathHelper.cos(-yaw * 0.017453292F - (float) Math.PI);
        float f1 = MathHelper.sin(-yaw * 0.017453292F - (float) Math.PI);
        float f2 = -MathHelper.cos(-pitch * 0.017453292F);
        float f3 = MathHelper.sin(-pitch * 0.017453292F);
        return Vec3.createVectorHelper(f1 * f2, f3, f * f2);
    }

    private void tickParticles(EntityCloudFleija cloud) {
        Integer prev = lastParticleTick.get(cloud);
        if (prev == null) {
            lastParticleTick.put(cloud, cloud.ticksExisted);
            spawnRingParticles(cloud, 5.0D);
            spawnRingParticles(cloud, 4.0D);
            spawnRingParticles(cloud, 7.0D);
            spawnRingParticles(cloud, 6.0D);
            return;
        }
        if (cloud.ticksExisted != prev.intValue()) {
            lastParticleTick.put(cloud, cloud.ticksExisted);
            if (cloud.worldObj.rand.nextInt(16) == 0) {
                spawnRingParticles(cloud, cloud.scale * 0.75D);
            }
        }
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float entityYaw, float partialTicks) {
        EntityCloudFleija cloud = (EntityCloudFleija) entity;
        tickParticles(cloud);

        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y, (float) z);

        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean prevLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean prevTexture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);

        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        float s = cloud.scale + partialTicks;
        GL11.glScalef(s, s, s);

        int maxAge = Math.max(cloud.getMaxAge(), 1);
        float fadeDuration = (float) Math.ceil(10.0D + Math.pow(maxAge, 0.5D));
        float current = cloud.age + partialTicks;
        float finishStart = maxAge - fadeDuration;
        boolean finishing = maxAge > fadeDuration && current >= finishStart;

        float alpha = 1.0F;
        if (finishing) {
            float elapsed = current - finishStart;
            float s3 = (float) (1.0D - expoIn(elapsed / fadeDuration));
            alpha = (float) Math.pow(1.0D - MathHelper.clamp_double(elapsed / 20.0D, 0.0D, 1.0D), 2.0D);
            float a2 = alpha * alpha;
            GL11.glPushMatrix();
            GL11.glColor4f(
                (float) (Math.pow(0.20D, 1.0D - a2 * 0.75D) * a2),
                (float) (Math.pow(0.92D, 1.0D - a2 * 0.75D) * a2),
                (float) (Math.pow(0.83D, 1.0D - a2 * 0.75D) * a2),
                1.0F);
            GL11.glScalef(s3, s3, s3);
            ResourceManager.sphere_new.renderAll();
            GL11.glPopMatrix();
        } else {
            GL11.glColor4f(
                (float) Math.pow(0.20D, 0.25D),
                (float) Math.pow(0.92D, 0.25D),
                (float) Math.pow(0.83D, 0.25D),
                1.0F);
            ResourceManager.sphere_new.renderAll();
        }

        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        for (int i = 1; i <= 3; i++) {
            GL11.glColor4f(0.20F, 0.92F, 0.83F, (float) Math.pow(1.0F - i / 3.0F, 1.5D) * alpha);
            float s2 = 1.0F + (i * 0.1F);
            GL11.glScalef(s2, s2, s2);
            ResourceManager.sphere_new.renderAll();
            GL11.glScalef(1.0F / s2, 1.0F / s2, 1.0F / s2);
        }

        if (alpha >= 1.0F) {
            GL11.glColor4f(
                (float) Math.pow(0.20D, 0.5D),
                (float) Math.pow(0.92D, 0.5D),
                (float) Math.pow(0.83D, 0.5D),
                1.0F);
            ResourceManager.sphere_new.renderAll();
        }

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (!prevBlend) GL11.glDisable(GL11.GL_BLEND);
        else GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        if (prevCull) GL11.glEnable(GL11.GL_CULL_FACE);
        if (prevTexture) GL11.glEnable(GL11.GL_TEXTURE_2D);
        if (prevLighting) GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
    }

    @Override
    public void doRenderShadowAndFire(Entity entity, double x, double y, double z, float yaw, float partialTicks) {}

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return null;
    }
}
