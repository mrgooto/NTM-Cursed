// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2026 Leafia)
package com.bufka.cursedexplosions.client.render;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;

import com.bufka.cursedexplosions.CursedExplosions;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.tileentity.IItemRendererProvider;

public class HeaterRTGRender extends TileEntitySpecialRenderer implements IItemRendererProvider {

    public static final ResourceLocation TEX = new ResourceLocation(
        CursedExplosions.MODID,
        "textures/models/radiothermal.png");

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partialTicks) {
        GL11.glPushMatrix();
        GL11.glTranslated(x + 0.5D, y, z + 0.5D);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        bindTexture(TEX);
        ResourceManager.heater_oilburner.renderAll();
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glPopMatrix();
    }

    @Override
    public Item getItemForRenderer() {
        return Item.getItemFromBlock(CursedExplosions.heaterRTG);
    }

    @Override
    public IItemRenderer getRenderer() {
        return new ItemRenderBase() {

            @Override
            public void renderInventory() {
                GL11.glTranslated(0, -1.5, 0);
                GL11.glScaled(3.25, 3.25, 3.25);
            }

            @Override
            public void renderCommon() {
                GL11.glRotated(180, 0, 1, 0);
                GL11.glShadeModel(GL11.GL_SMOOTH);
                bindTexture(TEX);
                ResourceManager.heater_oilburner.renderAll();
                GL11.glShadeModel(GL11.GL_FLAT);
            }
        };
    }
}
