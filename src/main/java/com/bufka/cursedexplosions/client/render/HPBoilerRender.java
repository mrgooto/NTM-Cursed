// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2026 Leafia)
package com.bufka.cursedexplosions.client.render;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.model.IModelCustom;

import org.lwjgl.opengl.GL11;

import com.bufka.cursedexplosions.CursedExplosions;
import com.hbm.blocks.BlockDummyable;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.tileentity.IItemRendererProvider;

public class HPBoilerRender extends TileEntitySpecialRenderer implements IItemRendererProvider {

    private static final IModelCustom MODEL = new HFRWavefrontObject(
        new ResourceLocation(CursedExplosions.MODID, "models/hpboiler/boiler.obj")).asVBO();
    private static final ResourceLocation TEX = new ResourceLocation(
        CursedExplosions.MODID,
        "textures/models/hpboiler/boiler.png");

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partialTicks) {
        GL11.glPushMatrix();
        GL11.glTranslated(x + 0.5D, y, z + 0.5D);
        GL11.glEnable(GL11.GL_LIGHTING);
        switch (te.getBlockMetadata() - BlockDummyable.offset) {
            case 2:
                GL11.glRotatef(180, 0F, 1F, 0F);
                break;
            case 3:
                GL11.glRotatef(0, 0F, 1F, 0F);
                break;
            case 4:
                GL11.glRotatef(270, 0F, 1F, 0F);
                break;
            case 5:
                GL11.glRotatef(90, 0F, 1F, 0F);
                break;
            default:
                break;
        }
        GL11.glShadeModel(GL11.GL_SMOOTH);
        bindTexture(TEX);
        MODEL.renderAll();
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glPopMatrix();
    }

    @Override
    public Item getItemForRenderer() {
        return Item.getItemFromBlock(CursedExplosions.hpBoiler);
    }

    @Override
    public IItemRenderer getRenderer() {
        return new ItemRenderBase() {

            @Override
            public void renderInventory() {
                GL11.glTranslated(0, -3, 0);
                GL11.glScaled(3, 3, 3);
            }

            @Override
            public void renderCommon() {
                GL11.glRotatef(90, 0F, 1F, 0F);
                GL11.glShadeModel(GL11.GL_SMOOTH);
                bindTexture(TEX);
                MODEL.renderAll();
                GL11.glShadeModel(GL11.GL_FLAT);
            }
        };
    }
}
