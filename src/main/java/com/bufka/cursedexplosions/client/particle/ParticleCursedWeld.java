// SPDX-FileCopyrightText: 2026 bufka2011
// SPDX-License-Identifier: LGPL-3.0-only
package com.bufka.cursedexplosions.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class ParticleCursedWeld extends EntityFX {

    public static final int TYPE_SPARK = 0;
    public static final int TYPE_ARC_FLASH = 1;
    public static final int TYPE_SMOKE = 2;

    private static final ResourceLocation BASE_TEX = new ResourceLocation("hbm:textures/particle/particle_base.png");
    private static final ResourceLocation FLARE_TEX = new ResourceLocation("hbm:textures/particle/flare.png");

    private final int mode;
    private float startScale;
    private float endScale;

    public ParticleCursedWeld(World world, double x, double y, double z, double mx, double my, double mz, int mode,
        int maxAge, float startScale, float endScale, float r, float g, float b, float alpha) {
        super(world, x, y, z, mx, my, mz);
        this.mode = mode;
        this.motionX = mx;
        this.motionY = my;
        this.motionZ = mz;
        this.particleMaxAge = Math.max(2, maxAge);
        this.startScale = startScale;
        this.endScale = endScale;
        this.particleScale = startScale;
        this.particleRed = r;
        this.particleGreen = g;
        this.particleBlue = b;
        this.particleAlpha = alpha;
        this.noClip = (mode != TYPE_SPARK);
        if (mode == TYPE_SPARK) {
            this.setSize(0.02F, 0.02F);
        }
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

        if (this.particleAge++ >= this.particleMaxAge) {
            this.setDead();
            return;
        }

        if (mode == TYPE_SPARK) {
            this.motionY -= 0.036D;
            this.motionX *= 0.96D;
            this.motionY *= 0.96D;
            this.motionZ *= 0.96D;
            double lastY = this.motionY;
            this.moveEntity(this.motionX, this.motionY, this.motionZ);
            if (this.onGround) {
                this.onGround = false;
                this.motionY = -lastY * 0.52D;
                this.motionX *= 0.78D;
                this.motionZ *= 0.78D;
            }
        } else if (mode == TYPE_SMOKE) {
            this.motionY += 0.0022D;
            this.motionX *= 0.93D;
            this.motionY *= 0.95D;
            this.motionZ *= 0.93D;
            this.posX += this.motionX;
            this.posY += this.motionY;
            this.posZ += this.motionZ;
        }
    }

    @Override
    public void renderParticle(Tessellator tess, float interp, float x, float y, float z, float tx, float tz) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.getTextureManager()
            .bindTexture(mode == TYPE_ARC_FLASH ? FLARE_TEX : BASE_TEX);

        float life = MathHelper.clamp_float((this.particleAge + interp) / (float) this.particleMaxAge, 0.0F, 1.0F);
        float px = (float) (this.prevPosX + (this.posX - this.prevPosX) * interp - interpPosX);
        float py = (float) (this.prevPosY + (this.posY - this.prevPosY) * interp - interpPosY);
        float pz = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * interp - interpPosZ);

        boolean fogWasEnabled = GL11.glIsEnabled(GL11.GL_FOG);
        if (fogWasEnabled && mode != TYPE_SMOKE) GL11.glDisable(GL11.GL_FOG);

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.0F);
        GL11.glDepthMask(false);
        RenderHelper.disableStandardItemLighting();

        if (mode == TYPE_SMOKE) {
            OpenGlHelper.glBlendFunc(770, 771, 1, 0);
            float a = this.particleAlpha * (1.0F - life * life);
            if (a > 0.002F) {
                float s = this.startScale + (this.endScale - this.startScale) * life;
                tess.startDrawingQuads();
                tess.setBrightness(this.getBrightnessForRender(interp));
                tess.setColorRGBA_F(this.particleRed, this.particleGreen, this.particleBlue, a);
                addBillboardQuad(tess, px, py, pz, x, y, z, tx, tz, s);
                tess.draw();
            }
        } else if (mode == TYPE_ARC_FLASH) {
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            float pulse = (float) Math.sin(life * Math.PI);
            float a = this.particleAlpha * pulse;
            if (a > 0.002F) {
                float s = this.startScale + (this.endScale - this.startScale) * life;
                tess.startDrawingQuads();
                tess.setBrightness(240);
                tess.setColorRGBA_F(this.particleRed, this.particleGreen, this.particleBlue, a);
                addBillboardQuad(tess, px, py, pz, x, y, z, tx, tz, s);
                tess.draw();
            }
        } else {
            // Искры: вытянутый светящийся шлейф вдоль вектора скорости
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);

            float fade = 1.0F - life;
            float r = 1.0F;
            float g = Math.max(0.25F, this.particleGreen * (1.0F - life * 0.55F));
            float b = Math.max(0.05F, this.particleBlue * (1.0F - life * 0.85F));
            float a = this.particleAlpha * fade;

            double vx = this.motionX;
            double vy = this.motionY;
            double vz = this.motionZ;
            double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
            double tailLen = Math.max(0.06D, Math.min(0.32D, speed * 1.45D));

            double dx = speed > 1e-5D ? vx / speed : 0.0D;
            double dy = speed > 1e-5D ? vy / speed : 1.0D;
            double dz = speed > 1e-5D ? vz / speed : 0.0D;

            // Перпендикуляр в плоскости камеры
            double sx = dy * pz - dz * py;
            double sy = dz * px - dx * pz;
            double sz = dx * py - dy * px;
            double sl = Math.sqrt(sx * sx + sy * sy + sz * sz);
            float hw = this.startScale * (0.6F + 0.4F * fade);
            if (sl > 1e-5D) {
                sx = (sx / sl) * hw;
                sy = (sy / sl) * hw;
                sz = (sz / sl) * hw;
            } else {
                sx = x * hw;
                sy = y * hw;
                sz = z * hw;
            }

            double txp = px - dx * tailLen;
            double typ = py - dy * tailLen;
            double tzp = pz - dz * tailLen;

            tess.startDrawingQuads();
            tess.setBrightness(240);
            tess.setColorRGBA_F(r, g, b, a);
            tess.addVertexWithUV(txp - sx, typ - sy, tzp - sz, 1.0D, 1.0D);
            tess.addVertexWithUV(px - sx, py - sy, pz - sz, 1.0D, 0.0D);
            tess.addVertexWithUV(px + sx, py + sy, pz + sz, 0.0D, 0.0D);
            tess.addVertexWithUV(txp + sx, typ + sy, tzp + sz, 0.0D, 1.0D);
            tess.draw();
        }

        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (fogWasEnabled && mode != TYPE_SMOKE) GL11.glEnable(GL11.GL_FOG);
        RenderHelper.enableStandardItemLighting();
    }

    private static void addBillboardQuad(Tessellator tess, float px, float py, float pz, float x, float y, float z,
        float tx, float tz, float scale) {
        tess.addVertexWithUV(px - x * scale - tx * scale, py - y * scale, pz - z * scale - tz * scale, 1.0D, 1.0D);
        tess.addVertexWithUV(px - x * scale + tx * scale, py + y * scale, pz - z * scale + tz * scale, 1.0D, 0.0D);
        tess.addVertexWithUV(px + x * scale + tx * scale, py + y * scale, pz + z * scale + tz * scale, 0.0D, 0.0D);
        tess.addVertexWithUV(px + x * scale - tx * scale, py - y * scale, pz + z * scale - tz * scale, 0.0D, 1.0D);
    }
}
