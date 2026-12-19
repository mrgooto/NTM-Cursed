// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2025-2026 Leafia, movblock)
package com.bufka.cursedexplosions.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import com.hbm.entity.effect.EntityCloudFleija;

public class ParticleFleijaCloud extends EntityFX {

    private static final ResourceLocation TEXTURE = new ResourceLocation("hbm:textures/particle/particle_base.png");

    private final EntityCloudFleija cloud;
    private final Vec3 lookVector;
    private final Vec3 rightVector;

    public ParticleFleijaCloud(World world, Vec3 forward, Vec3 right, EntityCloudFleija cloud) {
        super(world, cloud.posX, cloud.posY, cloud.posZ);
        this.cloud = cloud;
        this.lookVector = forward;
        this.rightVector = right;
        this.particleScale = 3.0F;
        this.particleRed = this.particleGreen = this.particleBlue = 0.9F + world.rand.nextFloat() * 0.05F;
        this.noClip = true;
        this.motionX = 0.0D;
        this.motionY = 0.0D;
        this.motionZ = 0.0D;
        updatePosition();
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        this.particleAlpha = 0.0F;
    }

    private void updatePosition() {
        double s = cloud.scale * 1.4D;
        this.posX = cloud.posX + lookVector.xCoord * s + rightVector.xCoord * s;
        this.posY = cloud.posY + lookVector.yCoord * s + rightVector.yCoord * s;
        this.posZ = cloud.posZ + lookVector.zCoord * s + rightVector.zCoord * s;
    }

    @Override
    public int getFXLayer() {
        return 3;
    }

    @Override
    public void onUpdate() {
        if (cloud == null || cloud.isDead) {
            this.setDead();
            return;
        }
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        updatePosition();
        if (this.particleAge <= 10) {
            this.particleAlpha = this.particleAge / 10.0F;
        }
        if (this.particleAge >= 40) {
            this.particleAlpha = (float) Math.pow(1.0F - Math.min((this.particleAge - 40.0F) / 20.0F, 1.0F), 1.5D);
        }
        if (++this.particleAge >= 60) {
            this.setDead();
        }
    }

    @Override
    public void renderParticle(Tessellator tess, float partialTicks, float rotationX, float rotationXZ, float rotationZ,
        float rotationYZ, float rotationXY) {
        if (this.particleAlpha <= 0.001F) {
            return;
        }
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(TEXTURE);

        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int prevAlphaFunc = GL11.glGetInteger(GL11.GL_ALPHA_TEST_FUNC);
        float prevAlphaRef = GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF);

        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.0F);
        GL11.glDepthMask(false);

        float rx = (float) (this.prevPosX + (this.posX - this.prevPosX) * partialTicks - interpPosX);
        float ry = (float) (this.prevPosY + (this.posY - this.prevPosY) * partialTicks - interpPosY);
        float rz = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partialTicks - interpPosZ);
        float scale = this.particleScale;

        tess.startDrawingQuads();
        tess.setBrightness(15728880);
        tess.setColorRGBA_F(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha);
        tess.addVertexWithUV(
            rx - rotationX * scale - rotationYZ * scale,
            ry - rotationXZ * scale,
            rz - rotationZ * scale - rotationXY * scale,
            1.0D,
            1.0D);
        tess.addVertexWithUV(
            rx - rotationX * scale + rotationYZ * scale,
            ry + rotationXZ * scale,
            rz - rotationZ * scale + rotationXY * scale,
            1.0D,
            0.0D);
        tess.addVertexWithUV(
            rx + rotationX * scale + rotationYZ * scale,
            ry + rotationXZ * scale,
            rz + rotationZ * scale + rotationXY * scale,
            0.0D,
            0.0D);
        tess.addVertexWithUV(
            rx + rotationX * scale - rotationYZ * scale,
            ry - rotationXZ * scale,
            rz + rotationZ * scale - rotationXY * scale,
            0.0D,
            1.0D);
        tess.draw();

        GL11.glAlphaFunc(prevAlphaFunc, prevAlphaRef);
        GL11.glDepthMask(prevDepthMask);
        if (!prevBlend) GL11.glDisable(GL11.GL_BLEND);
        else GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        if (prevLighting) GL11.glEnable(GL11.GL_LIGHTING);
    }
}
