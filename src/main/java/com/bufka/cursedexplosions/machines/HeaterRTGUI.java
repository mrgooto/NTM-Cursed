// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2026 Leafia)
package com.bufka.cursedexplosions.machines;

import java.util.Collections;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.bufka.cursedexplosions.CursedExplosions;

public class HeaterRTGUI extends GuiContainer {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        CursedExplosions.MODID,
        "textures/gui/gui_heater_rtg.png");

    private final HeaterRTGTE heater;

    public HeaterRTGUI(InventoryPlayer invPlayer, HeaterRTGTE te) {
        super(new HeaterRTGContainer(invPlayer, te));
        this.heater = te;
        this.xSize = 176;
        this.ySize = 176;
    }

    private void drawTooltipIfInside(int mouseX, int mouseY, int x, int y, int width, int height, String text) {
        if (mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height) {
            this.func_146283_a(Collections.singletonList(text), mouseX, mouseY);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        drawTooltipIfInside(
            mouseX,
            mouseY,
            guiLeft + 152,
            guiTop + 21,
            16,
            52,
            String.format("%,d", Math.min(heater.heatEnergy, HeaterRTGTE.maxHeatEnergy)) + " / "
                + String.format("%,d", HeaterRTGTE.maxHeatEnergy)
                + " TU");
        drawTooltipIfInside(
            mouseX,
            mouseY,
            guiLeft + 134,
            guiTop + 21,
            16,
            52,
            String.format("%,d", heater.heatGen) + " TU/t");
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        String name = this.heater.hasCustomInventoryName() ? this.heater.getInventoryName()
            : I18n.format(this.heater.getName());
        this.fontRendererObj
            .drawString(name, this.xSize / 2 - this.fontRendererObj.getStringWidth(name) / 2, 6, 4210752);
        this.fontRendererObj.drawString(I18n.format("container.inventory"), 8, this.ySize - 96 + 2, 4210752);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(TEXTURE);
        drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);
        if (heater.hasHeatGen()) {
            int i = heater.getHeatGenScaled(52);
            drawTexturedModalRect(guiLeft + 134, guiTop + 74 - i, 176, 52 - i, 16, i);
        }
        if (heater.hasHeat()) {
            int i = heater.getHeatScaled(52);
            drawTexturedModalRect(guiLeft + 152, guiTop + 74 - i, 192, 52 - i, 16, i);
        }
    }
}
