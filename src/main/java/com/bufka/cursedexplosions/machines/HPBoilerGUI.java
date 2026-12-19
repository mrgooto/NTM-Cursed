// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2026 Leafia)
package com.bufka.cursedexplosions.machines;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.bufka.cursedexplosions.CursedExplosions;
import com.bufka.cursedexplosions.network.PacketHPBoilerCompression;
import com.hbm.inventory.gui.GuiInfoContainer;
import com.hbm.main.NTMSounds;

public class HPBoilerGUI extends GuiInfoContainer {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        CursedExplosions.MODID,
        "textures/gui/gui_hp_boiler.png");

    private final HPBoilerTE entity;
    private GuiTextField field;
    private int saveButtonCooldown = 0;

    public HPBoilerGUI(InventoryPlayer invPlayer, HPBoilerTE entity) {
        super(new HPBoilerContainer(invPlayer, entity));
        this.entity = entity;
        this.xSize = 176;
        this.ySize = 185;
    }

    @Override
    public void initGui() {
        super.initGui();
        field = new GuiTextField(this.fontRendererObj, guiLeft + 81, guiTop + 40, 24, 10);
        field.setTextColor(0x5BBC00);
        field.setDisabledTextColour(0x499500);
        field.setEnableBackgroundDrawing(false);
        field.setText(Integer.toString(entity.compression));
        field.setMaxStringLength(1);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        entity.input.renderTankInfo(this, mouseX, mouseY, guiLeft + 44, guiTop + 17, 16, 52);
        entity.output.renderTankInfo(this, mouseX, mouseY, guiLeft + 116, guiTop + 17, 16, 52);
        drawCustomInfoStat(
            mouseX,
            mouseY,
            guiLeft + 84,
            guiTop + 16,
            8,
            18,
            mouseX,
            mouseY,
            new String[] { String.format("%,d", entity.heat) + " TU" });
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        super.mouseClicked(x, y, button);
        field.mouseClicked(x, y, button);
        boolean inSaveButton = x >= guiLeft + 88 && x < guiLeft + 106 && y >= guiTop + 52 && y < guiTop + 70;
        if (button == 0 && inSaveButton && saveButtonCooldown <= 0) {
            try {
                int value = Integer.parseInt(
                    field.getText()
                        .trim());
                if (value < HPBoilerTE.MIN_COMPRESSION || value > HPBoilerTE.MAX_COMPRESSION) {
                    playDenied();
                    return;
                }
                field.setText(Integer.toString(value));
                CursedExplosions.network
                    .sendToServer(new PacketHPBoilerCompression(entity.xCoord, entity.yCoord, entity.zCoord, value));
                Minecraft.getMinecraft()
                    .getSoundHandler()
                    .playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
                saveButtonCooldown = 20;
            } catch (NumberFormatException ignored) {
                playDenied();
            }
        }
    }

    private void playDenied() {
        Minecraft.getMinecraft()
            .getSoundHandler()
            .playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation(NTMSounds.TECH_BLEEP), 1.0F));
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        String name = this.entity.hasCustomInventoryName() ? this.entity.getInventoryName()
            : I18n.format(this.entity.getName());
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

        int heatpx = entity.heatReq > 0 ? (int) Math.min(((long) entity.heat * 16L) / entity.heatReq, 16L) : 0;
        drawTexturedModalRect(guiLeft + 85, guiTop + 17 + 16 - heatpx, 194, 14 + 16 - heatpx, 6, heatpx);

        if (saveButtonCooldown > 0) {
            drawTexturedModalRect(guiLeft + 88, guiTop + 52, 176, 14, 18, 18);
            saveButtonCooldown--;
        }
        if (field.isFocused()) {
            drawTexturedModalRect(guiLeft + 72, guiTop + 36, 176, 0, 32, 14);
        }
        field.drawTextBox();
        entity.input.renderTank(guiLeft + 44, guiTop + 17 + 52, zLevel, 16, 52);
        entity.output.renderTank(guiLeft + 116, guiTop + 17 + 52, zLevel, 16, 52);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (field.isFocused() && keyCode != Keyboard.KEY_ESCAPE) {
            field.textboxKeyTyped(typedChar, keyCode);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }
}
