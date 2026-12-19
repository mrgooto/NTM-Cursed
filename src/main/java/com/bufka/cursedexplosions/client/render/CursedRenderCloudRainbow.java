// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2025-2026 Leafia, movblock)
package com.bufka.cursedexplosions.client.render;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.hbm.entity.effect.EntityCloudFleijaRainbow;
import com.hbm.main.ResourceManager;

public class CursedRenderCloudRainbow extends Render {

    private static final float[] RADII = { 0.5F, 0.6F, 0.7F, 0.8F, 0.9F };

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        EntityCloudFleijaRainbow cloud = (EntityCloudFleijaRainbow) entity;

        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);

        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean prevLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean prevTexture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);

        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_TEXTURE_2D);

        float size = cloud.scale + partialTicks;
        GL11.glScalef(size, size, size);

        for (int index = 0; index < RADII.length; index++) {
            if (index == 1) {
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            }
            GL11.glColor3f(
                cloud.worldObj.rand.nextInt(256) / 255.0F,
                cloud.worldObj.rand.nextInt(256) / 255.0F,
                cloud.worldObj.rand.nextInt(256) / 255.0F);
            float radius = RADII[index];
            GL11.glScalef(radius, radius, radius);
            ResourceManager.sphere_new.renderAll();
            GL11.glScalef(1.0F / radius, 1.0F / radius, 1.0F / radius);
        }

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (!prevBlend) GL11.glDisable(GL11.GL_BLEND);
        else GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        if (!prevCull) GL11.glDisable(GL11.GL_CULL_FACE);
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
