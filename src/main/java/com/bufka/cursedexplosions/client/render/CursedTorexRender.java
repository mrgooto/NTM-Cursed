// SPDX-FileCopyrightText: 2024 Alcater <alcater.fallout4@gmail.com>
// SPDX-FileCopyrightText: 2025-2026 Leafia
// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-FileCopyrightText: 2026 bufka2011 (1.7.10 port)
// SPDX-License-Identifier: LGPL-3.0-only

package com.bufka.cursedexplosions.client.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Random;

import org.lwjgl.opengl.GL11;

import com.bufka.cursedexplosions.torex.CursedTorex;
import com.bufka.cursedexplosions.torex.CursedTorex.Cloudlet;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Порт LCETorexRender (LGPL-3.0, NTM-Cursed-Addon) на 1.7.10.
 *
 * Отличия от 1.12.2:
 *  - GlStateManager → прямые GL11 вызовы (1.7.10 стиль NTM);
 *  - Tessellator.getInstance() → Tessellator.instance;
 *  - VertexBuffer/DefaultVertexFormats → tess.startDrawingQuads()/addVertex(...);
 *  - Render<T> → Render (без дженериков в 1.7.10);
 *  - flare-эффект через GL_QUADS как в оригинале.
 */
@SideOnly(Side.CLIENT)
public class CursedTorexRender extends net.minecraft.client.renderer.entity.Render {

	private static final ResourceLocation cloudlet = new ResourceLocation("hbm:textures/particle/particle_base.png");
	private static final ResourceLocation flare = new ResourceLocation("hbm:textures/particle/flare.png");

	public static final int flashBaseDuration = 15;
	public static final int flareBaseDuration = 600;

	private final Random rand = new Random();

	public CursedTorexRender() {
		// в 1.7.10 RenderManager передаётся через RenderManager.instance при регистрации
	}

	@Override
	public void doRender(Entity entity, double x, double y, double z, float entityYaw, float partialTicks) {
		doRender((CursedTorex) entity, x, y, z, entityYaw, partialTicks);
	}

	public void doRender(CursedTorex cloud, double x, double y, double z, float entityYaw, float partialTicks) {
		if (!cloud.isValid()) return;
		float scale = (float) cloud.getScale();
		float flashDuration = scale * flashBaseDuration;
		float flareDuration = scale * flareBaseDuration;

		Minecraft mc = Minecraft.getMinecraft();

		// ---- FLASH: короткая вспышка в начале ----
		if (cloud.ticksExisted < flashDuration) {
			GL11.glPushMatrix();
			GL11.glTranslated(x, y, z);
			GL11.glDisable(GL11.GL_FOG);
			GL11.glDisable(GL11.GL_LIGHTING);
			GL11.glDisable(GL11.GL_ALPHA_TEST);
			GL11.glEnable(GL11.GL_BLEND);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
			GL11.glDepthMask(false);
			float flashAlpha = 1F - (cloud.ticksExisted + partialTicks) / flashDuration;
			bindTexture(flare);
			Tessellator tess = Tessellator.instance;
			tess.startDrawingQuads();
			tess.setBrightness(15728880);
			tess.setColorRGBA_F(1, 1, 1, flashAlpha);
			double r = 300 * scale;
			tess.addVertex(-r, 0, -r);
			tess.addVertex(-r, 0, r);
			tess.addVertex(r, 0, r);
			tess.addVertex(r, 0, -r);
			tess.draw();
			GL11.glDepthMask(true);
			GL11.glEnable(GL11.GL_ALPHA_TEST);
			GL11.glDisable(GL11.GL_BLEND);
			GL11.glEnable(GL11.GL_FOG);
			GL11.glEnable(GL11.GL_LIGHTING);
			GL11.glPopMatrix();
		}

		// ---- FLARE: долгое свечение столба ----
		if (cloud.ticksExisted < flareDuration) {
			GL11.glPushMatrix();
			GL11.glTranslated(x, y, z);
			GL11.glDisable(GL11.GL_FOG);
			GL11.glDisable(GL11.GL_LIGHTING);
			GL11.glDisable(GL11.GL_ALPHA_TEST);
			GL11.glEnable(GL11.GL_BLEND);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
			GL11.glDepthMask(false);
			float flareAlpha = (1F - (cloud.ticksExisted + partialTicks) / flareDuration) * 0.5F;
			bindTexture(flare);
			Tessellator tess = Tessellator.instance;
			double height = 400 * scale;
			double width = 40 * scale;
			tess.startDrawingQuads();
			tess.setBrightness(15728880);
			tess.setColorRGBA_F(1, 1, 0.9F, flareAlpha);
			tess.addVertex(-width, 0, 0);
			tess.addVertex(width, 0, 0);
			tess.addVertex(width, height, 0);
			tess.addVertex(-width, height, 0);
			tess.addVertex(0, 0, -width);
			tess.addVertex(0, 0, width);
			tess.addVertex(0, height, width);
			tess.addVertex(0, height, -width);
			tess.draw();
			GL11.glDepthMask(true);
			GL11.glEnable(GL11.GL_ALPHA_TEST);
			GL11.glDisable(GL11.GL_BLEND);
			GL11.glEnable(GL11.GL_FOG);
			GL11.glEnable(GL11.GL_LIGHTING);
			GL11.glPopMatrix();
		}

		// ---- CLOUDLETS: основное облако ----
		if (cloud.cloudlets.isEmpty()) return;

		GL11.glPushMatrix();
		GL11.glTranslated(x, y, z);
		GL11.glDisable(GL11.GL_FOG);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glDepthMask(false);

		bindTexture(cloudlet);
		Tessellator tess = Tessellator.instance;

		// Сортировка: ближние клаттеры рисуются последними (1.12-оригинал сортировал по дистанции)
		ArrayList<Cloudlet> sorted = new ArrayList<>(cloud.cloudlets);
		final double camX = x;
		final double camZ = z;
		sorted.sort(new Comparator<Cloudlet>() {
			@Override
			public int compare(Cloudlet a, Cloudlet b) {
				double da = (a.initPosX - camX) * (a.initPosX - camX) + (a.initPosZ - camZ) * (a.initPosZ - camZ);
				double db = (b.initPosX - camX) * (b.initPosX - camX) + (b.initPosZ - camZ) * (b.initPosZ - camZ);
				return Double.compare(db, da); // дальние сначала
			}
		});

		// Проход 1: аддитивное ядро (яркие раскалённые клаттеры)
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		tess.startDrawingQuads();
		tess.setBrightness(15728880);
		for (Cloudlet c : sorted) {
			Vec3 vec = c.getInterpPos(partialTicks);
			Vec3 col = c.getInterpColor(partialTicks);
			float alpha = c.getAlpha();
			float s = c.getScale();
			if (col.xCoord > 1 || col.yCoord > 1 || col.zCoord > 1) {
				drawCloudlet(tess, vec, col, alpha, s, 1.0F);
			}
		}
		tess.draw();

		// Проход 2: обычный альфа-блендинг (дым)
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		tess.startDrawingQuads();
		tess.setBrightness(15728880);
		for (Cloudlet c : sorted) {
			Vec3 vec = c.getInterpPos(partialTicks);
			Vec3 col = c.getInterpColor(partialTicks);
			float alpha = c.getAlpha();
			float s = c.getScale();
			drawCloudlet(tess, vec, col, alpha, s, 1.0F);
		}
		tess.draw();

		GL11.glDepthMask(true);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_FOG);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glPopMatrix();
	}

	private void drawCloudlet(Tessellator tess, Vec3 pos, Vec3 col, float alpha, float scale, float sizeMod) {
		if (alpha <= 0.001F) return;
		float r = (float) Math.min(col.xCoord, 2);
		float g = (float) Math.min(col.yCoord, 2);
		float b = (float) Math.min(col.zCoord, 2);
		float a = Math.min(alpha, 1);
		double s = scale * sizeMod;
		// Billboard-квад, повёрнутый к камереYaw/XZ — упрощённый вариант:
		// в 1.12-оригинале квад поворачивался по XZ к игроку
		Minecraft mc = Minecraft.getMinecraft();
		double dx = pos.xCoord - mc.thePlayer.posX;
		double dz = pos.zCoord - mc.thePlayer.posZ;
		float yaw = (float) (Math.atan2(dz, dx));
		double cos = Math.cos(yaw) * s;
		double sin = Math.sin(yaw) * s;
		tess.setColorRGBA_F(r, g, b, a);
		tess.addVertex(pos.xCoord + cos, pos.yCoord - s, pos.zCoord - sin);
		tess.addVertex(pos.xCoord - cos, pos.yCoord - s, pos.zCoord + sin);
		tess.addVertex(pos.xCoord - cos, pos.yCoord + s, pos.zCoord + sin);
		tess.addVertex(pos.xCoord + cos, pos.yCoord + s, pos.zCoord - sin);
	}

	@Override
	protected ResourceLocation getEntityTexture(Entity entity) {
		return cloudlet;
	}
}
