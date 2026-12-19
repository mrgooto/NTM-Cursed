// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2025-2026 Leafia, movblock)
package com.bufka.cursedexplosions.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

public class ParticleFleijaAntischrabA extends EntityFX {

    private static final ResourceLocation TEXTURE = new ResourceLocation("hbm:textures/particle/particle_base.png");

    private int angle;
    private final double originX;
    private final double originZ;
    private double position = 1.0D;

    public ParticleFleijaAntischrabA(World world, double x, double y, double z, int angle) {
        super(world, x, y, z);
        this.originX = x;
        this.originZ = z;
        this.particleScale = 2.0F;
        this.particleRed = 1.0F;
        this.particleGreen = 0.149F;
        this.particleBlue = 0.0F;
        this.angle = angle;
        this.noClip = true;
        this.motionX = 0.0D;
        this.motionY = 0.0D;
        this.motionZ = 0.0D;
        updatePosition();
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
    }

    private void updatePosition() {
        position = position + 2.0D / Math.pow(position, 0.35D);
        angle = angle + (int) (10.0D / Math.pow(particleAge + 1, 0.5D)) * 2;
        double theta = angle / 180.0D * Math.PI;
        this.posX = originX + Math.cos(theta) * position * 4.0D;
        this.posZ = originZ + Math.sin(theta) * position * 4.0D;
        this.posY = worldObj.getHeightValue((int) Math.floor(this.posX), (int) Math.floor(this.posZ));
    }

    @Override
    public int getFXLayer() {
        return 3;
    }

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        updatePosition();
        if (this.particleAge >= 10) {
            this.particleAlpha = (float) Math.pow(1.0F - Math.min((this.particleAge - 10.0F) / 40.0F, 1.0F), 2.0D);
        }
        if (++this.particleAge >= 50) {
            this.setDead();
        }
    }

    @Override
    public void renderParticle(Tessellator tess, float partialTicks, float rotationX, float rotationXZ, float rotationZ,
        float rotationYZ, float rotationXY) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(TEXTURE);

        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDepthMask(false);

        float rx = (float) (this.prevPosX + (this.posX - this.prevPosX) * partialTicks - interpPosX);
        float ry = (float) (this.prevPosY + (this.posY - this.prevPosY) * partialTicks - interpPosY);
        float rz = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partialTicks - interpPosZ);
        float s = this.particleScale;

        tess.startDrawingQuads();
        tess.setBrightness(15728880);
        tess.setColorRGBA_F(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha);
        tess.addVertexWithUV(
            rx - rotationX * s - rotationYZ * s,
            ry - rotationXZ * s,
            rz - rotationZ * s - rotationXY * s,
            1.0D,
            1.0D);
        tess.addVertexWithUV(
            rx - rotationX * s + rotationYZ * s,
            ry + rotationXZ * s,
            rz - rotationZ * s + rotationXY * s,
            1.0D,
            0.0D);
        tess.addVertexWithUV(
            rx + rotationX * s + rotationYZ * s,
            ry + rotationXZ * s,
            rz + rotationZ * s + rotationXY * s,
            0.0D,
            0.0D);
        tess.addVertexWithUV(
            rx + rotationX * s - rotationYZ * s,
            ry - rotationXZ * s,
            rz + rotationZ * s - rotationXY * s,
            0.0D,
            1.0D);
        tess.draw();

        GL11.glDepthMask(prevDepthMask);
        if (!prevBlend) GL11.glDisable(GL11.GL_BLEND);
        else GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        if (prevLighting) GL11.glEnable(GL11.GL_LIGHTING);
    }
}
