// SPDX-FileCopyrightText: 2026 bufka2011
// SPDX-License-Identifier: LGPL-3.0-only
package com.bufka.cursedexplosions.client;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent17;

import org.lwjgl.opengl.GL11;

import com.bufka.cursedexplosions.CursedExplosions;
import com.bufka.cursedexplosions.client.render.CursedTorexRender;
import com.bufka.cursedexplosions.explosion.CursedEntityBalefire;
import com.bufka.cursedexplosions.torex.CursedTorex;
import com.bufka.cursedexplosions.torex.CursedTorex.Cloudlet;
import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.entity.logic.EntityBalefire;
import com.hbm.main.MainRegistry;
import com.hbm.main.ModEventHandlerClient;
import com.hbm.particle.ParticleMukeFlash;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class CursedEffectsHandler {

    private static final int FLASH_BASE_DURATION = 15;
    private static final int FLARE_BASE_DURATION = 600;

    private static final ResourceLocation CLOUDLET_TEX = new ResourceLocation(
        "hbm:textures/particle/particle_base.png");
    private static final ResourceLocation FLARE_TEX = new ResourceLocation("hbm:textures/particle/flare.png");

    private static final ResourceLocation CURSED_MUKE_SOUND = new ResourceLocation(
        CursedExplosions.MODID,
        "weapon.mukeExplosion");
    private static final ResourceLocation CURSED_MUKE_OGG = new ResourceLocation(
        CursedExplosions.MODID,
        "sounds/weapon/mukeexplosion.ogg");

    private static final Field FX_LAYERS_FIELD = findFieldSafe(EffectRenderer.class, "fxLayers", "field_78876_b");
    private static final Field MUKE_BF_FIELD = findFieldSafe(ParticleMukeFlash.class, "bf");

    private final ConcurrentLinkedQueue<double[]> pendingSoundMush = new ConcurrentLinkedQueue<double[]>();
    private final Map<ParticleMukeFlash, Boolean> seenFlashes = new WeakHashMap<ParticleMukeFlash, Boolean>();
    private final List<MushEntry> activeMushSims = new ArrayList<MushEntry>();
    private final ArrayList<Cloudlet> sortedCloudlets = new ArrayList<Cloudlet>();

    private double sortCameraX;
    private double sortCameraY;
    private double sortCameraZ;

    private final Comparator<Cloudlet> cloudSorter = new Comparator<Cloudlet>() {

        @Override
        public int compare(Cloudlet first, Cloudlet second) {
            double fx = sortCameraX - first.initPosX;
            double fy = sortCameraY - first.initPosY;
            double fz = sortCameraZ - first.initPosZ;
            double sx = sortCameraX - second.initPosX;
            double sy = sortCameraY - second.initPosY;
            double sz = sortCameraZ - second.initPosZ;
            return Double.compare(sx * sx + sy * sy + sz * sz, fx * fx + fy * fy + fz * fz);
        }
    };

    private World lastWorld;
    private Boolean hasCustomMukeOgg;

    // Дельта-тряска камеры
    private long shakeEndMs = 0L;
    private long shakeDurationMs = 1L;
    private float shakeMaxDeg = 0.0F;
    private boolean shakeApplied = false;
    private float appliedYaw = 0.0F;
    private float appliedPitch = 0.0F;

    // Короткая вспышка экрана
    private long flashEndMs = 0L;
    private long flashDurationMs = 1L;
    private float flashPeakAlpha = 0.0F;
    private boolean flashBalefire = false;

    public CursedEffectsHandler() {}

    public CursedEffectsHandler(CursedTorexRender torexRender) {
        // Оставлено для обратной совместимости с ClientProxy
    }

    private static Field findFieldSafe(Class<?> clazz, String... names) {
        try {
            return ReflectionHelper.findField(clazz, names);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean isCustomMukeSoundPresent(Minecraft mc) {
        if (hasCustomMukeOgg == null) {
            try {
                mc.getResourceManager()
                    .getResource(CURSED_MUKE_OGG);
                hasCustomMukeOgg = Boolean.TRUE;
            } catch (Throwable ignored) {
                hasCustomMukeOgg = Boolean.FALSE;
            }
        }
        return hasCustomMukeOgg.booleanValue();
    }

    @SubscribeEvent
    public void onPlaySound(PlaySoundEvent17 event) {
        if (event.sound == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) return;

        ResourceLocation loc = event.sound.getPositionedSoundLocation();
        if (loc == null || !"hbm".equals(loc.getResourceDomain())) return;

        float sx = event.sound.getXPosF();
        float sy = event.sound.getYPosF();
        float sz = event.sound.getZPosF();

        String path = loc.getResourcePath();
        if ("weapon.mukeExplosion".equals(path)) {
            // Надёжно ставим в очередь создание гриба даже без рефлексии fxLayers
            pendingSoundMush.add(new double[] { sx, sy, sz });

            if (isCustomMukeSoundPresent(mc)) {
                event.result = new PositionedSoundRecord(
                    CURSED_MUKE_SOUND,
                    event.sound.getVolume(),
                    event.sound.getPitch(),
                    sx,
                    sy,
                    sz);
            }
        } else if ("weapon.explosionLargeNear".equals(path) || "weapon.explosionLargeFar".equals(path)) {
            // Обычная (CONVENTIONAL) разорвавшаяся бомба (радиус 35F) и крупные фугасные взрывы
            double dx = mc.thePlayer.posX - sx;
            double dy = mc.thePlayer.posY - sy;
            double dz = mc.thePlayer.posZ - sz;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist < 96.0D) {
                float deg = Math.min(8.5F, (float) (42.0D / Math.max(5.0D, dist)));
                triggerCameraShake(deg, 950L);
                if (dist < 70.0D) {
                    CursedTorexRender.applyBlastKnockback(mc.thePlayer, sx, sy, sz, 35.0D);
                }
            }
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getMinecraft();
        World world = mc.theWorld;
        EntityPlayer player = mc.thePlayer;

        if (world == null || player == null) {
            resetAll();
            return;
        }
        if (world != lastWorld) {
            resetAll();
            lastWorld = world;
        }
        if (mc.isGamePaused()) return;

        drainPendingSoundMush(world, player);
        scanMukeFlashes(mc, world, player);
        tickMushSimulations(world, player);
    }

    private void drainPendingSoundMush(World world, EntityPlayer player) {
        double[] pos;
        while ((pos = pendingSoundMush.poll()) != null) {
            double x = pos[0];
            double y = pos[1];
            double z = pos[2];
            if (hasNearbyEntityNukeTorex(world, x, y, z)) continue;
            if (findNearbyMush(x, y, z, 144.0D) != null) continue;

            boolean nearBf = hasNearbyEntityBalefire(world, x, y, z);
            spawnCursedMush(world, player, x, y, z, nearBf, nearBf ? 0.72F : 0.50F);
        }
    }

    @SuppressWarnings("unchecked")
    private void scanMukeFlashes(Minecraft mc, World world, EntityPlayer player) {
        if (FX_LAYERS_FIELD == null || mc.effectRenderer == null) return;

        List<?>[] fxLayers;
        try {
            fxLayers = (List<?>[]) FX_LAYERS_FIELD.get(mc.effectRenderer);
        } catch (Throwable ignored) {
            return;
        }
        if (fxLayers == null || fxLayers.length <= 3 || fxLayers[3] == null || fxLayers[3].isEmpty()) return;

        List<ParticleMukeFlash> newlyDetected = null;
        List<?> layer3 = fxLayers[3];
        for (int i = 0; i < layer3.size(); i++) {
            Object obj = layer3.get(i);
            if (!(obj instanceof ParticleMukeFlash)) continue;
            ParticleMukeFlash flash = (ParticleMukeFlash) obj;
            if (flash.isDead || seenFlashes.containsKey(flash)) continue;
            seenFlashes.put(flash, Boolean.TRUE);
            if (newlyDetected == null) newlyDetected = new ArrayList<ParticleMukeFlash>();
            newlyDetected.add(flash);
        }

        if (newlyDetected == null) return;

        for (int i = 0; i < newlyDetected.size(); i++) {
            ParticleMukeFlash flash = newlyDetected.get(i);
            if (hasNearbyEntityNukeTorex(world, flash.posX, flash.posY, flash.posZ)) continue;

            boolean isBalefire = false;
            if (MUKE_BF_FIELD != null) {
                try {
                    isBalefire = MUKE_BF_FIELD.getBoolean(flash);
                } catch (Throwable ignored) {}
            }
            boolean nearBf = hasNearbyEntityBalefire(world, flash.posX, flash.posY, flash.posZ);
            if (nearBf) isBalefire = true;

            MushEntry existing = findNearbyMush(flash.posX, flash.posY, flash.posZ, 144.0D);
            if (existing != null) {
                if (isBalefire && existing.torex.getType() != 1) {
                    existing.torex.setType(1);
                    flashBalefire = true;
                }
                ((EntityFX) flash).setDead();
                continue;
            }

            float scale = nearBf ? 0.72F : (isBalefire ? 0.58F : 0.50F);
            spawnCursedMush(world, player, flash.posX, flash.posY, flash.posZ, isBalefire, scale);
            ((EntityFX) flash).setDead();
        }
    }

    private MushEntry findNearbyMush(double x, double y, double z, double maxDistSq) {
        for (int i = 0; i < activeMushSims.size(); i++) {
            MushEntry e = activeMushSims.get(i);
            if (e.torex.ticksExisted > 30) continue;
            double dx = e.torex.initPosX - x;
            double dy = e.torex.initPosY - y;
            double dz = e.torex.initPosZ - z;
            if (dx * dx + dy * dy + dz * dz < maxDistSq) {
                return e;
            }
        }
        return null;
    }

    private void spawnCursedMush(World world, EntityPlayer player, double x, double y, double z, boolean isBalefire,
        float scale) {
        CursedTorex sim = new CursedTorex(world);
        sim.setPosition(x, y, z);
        sim.initPosX = x;
        sim.initPosY = y;
        sim.initPosZ = z;
        sim.lastSpawnY = y - 3.0D;
        sim.setScale(scale);
        sim.setType(isBalefire ? 1 : 0);
        sim.stemDensity = 3.0F;
        sim.ticksExisted = 1;
        sim.onUpdate();

        activeMushSims.add(new MushEntry(sim));

        double dist = player.getDistance(x, y, z);
        if (dist < 130.0D) {
            if (System.currentTimeMillis() - ModEventHandlerClient.flashTimestamp > 1_000L) {
                ModEventHandlerClient.flashTimestamp = System.currentTimeMillis();
            }
            float alpha = (float) Math.max(0.10D, Math.min(0.68D, (scale * 1.05D) * (1.0D - dist / 130.0D)));
            triggerFlash(alpha, (long) (1100 + scale * 1000), isBalefire);
            if (dist < 24.0D) {
                triggerCameraShake(Math.min(8.0F, scale * 13.0F), 750L);
            }
        }
    }

    private boolean hasNearbyEntityNukeTorex(World world, double x, double y, double z) {
        List<?> entities = world.loadedEntityList;
        for (int i = 0; i < entities.size(); i++) {
            Object obj = entities.get(i);
            if (obj instanceof EntityNukeTorex) {
                EntityNukeTorex t = (EntityNukeTorex) obj;
                double dx = t.posX - x;
                double dy = t.posY - y;
                double dz = t.posZ - z;
                if (dx * dx + dy * dy + dz * dz < 256.0D) return true;
            }
        }
        return false;
    }

    private boolean hasNearbyEntityBalefire(World world, double x, double y, double z) {
        List<?> entities = world.loadedEntityList;
        for (int i = 0; i < entities.size(); i++) {
            Object obj = entities.get(i);
            if (obj instanceof EntityBalefire || obj instanceof CursedEntityBalefire) {
                Entity bf = (Entity) obj;
                double dx = bf.posX - x;
                double dy = bf.posY - y;
                double dz = bf.posZ - z;
                if (dx * dx + dy * dy + dz * dz < 144.0D) return true;
            }
        }
        return false;
    }

    private void tickMushSimulations(World world, EntityPlayer player) {
        Iterator<MushEntry> it = activeMushSims.iterator();
        while (it.hasNext()) {
            MushEntry entry = it.next();
            CursedTorex cloud = entry.torex;
            if (cloud.worldObj != world) {
                it.remove();
                continue;
            }

            cloud.ticksExisted++;
            cloud.onUpdate();

            if (!entry.shocked && cloud.ticksExisted <= 300) {
                double dx = player.posX - cloud.initPosX;
                double dy = player.posY - cloud.initPosY;
                double dz = player.posZ - cloud.initPosZ;
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                double shockwaveDistance = dist - cloud.ticksExisted * 1.5D * CursedTorex.animationSpeedShk
                    + cloud.getScale() * FLASH_BASE_DURATION * 3.2D * CursedTorex.animationSpeedShk;

                if (shockwaveDistance <= 10.0D) {
                    entry.shocked = true;
                    cloud.reachedPlayer = true;
                    double amplitude = cloud.getScale() * 100.0D;

                    if (System.currentTimeMillis() - ModEventHandlerClient.shakeTimestamp > 1_000L) {
                        ModEventHandlerClient.shakeTimestamp = System.currentTimeMillis();
                    }

                    MainRegistry.proxy.playSoundClient(
                        cloud.initPosX,
                        cloud.initPosY,
                        cloud.initPosZ,
                        "ambient.weather.thunder",
                        Math.min(75.0F, (float) amplitude),
                        0.82F + world.rand.nextFloat() * 0.16F);

                    if (dist < amplitude * 2.0D) {
                        CursedTorexRender.applyBlastKnockback(
                            player,
                            cloud.initPosX,
                            cloud.initPosY + 0.5D,
                            cloud.initPosZ,
                            amplitude);
                        float deg = Math.min(13.5F, (float) (amplitude / Math.max(8.0D, dist * 0.25D)));
                        triggerCameraShake(deg, 2000L);
                    }
                }
            }

            if (cloud.isDead || cloud.ticksExisted > cloud.maxAge) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (activeMushSims.isEmpty()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null) return;

        EntityLivingBase view = mc.renderViewEntity != null ? mc.renderViewEntity : mc.thePlayer;
        if (view == null) return;

        double rx = view.prevPosX + (view.posX - view.prevPosX) * event.partialTicks;
        double ry = view.prevPosY + (view.posY - view.prevPosY) * event.partialTicks;
        double rz = view.prevPosZ + (view.posZ - view.prevPosZ) * event.partialTicks;

        for (int i = 0; i < activeMushSims.size(); i++) {
            CursedTorex cloud = activeMushSims.get(i).torex;
            if (cloud.worldObj != mc.theWorld || !cloud.isValid()) continue;

            int cx = ((int) Math.floor(cloud.initPosX)) >> 4;
            int cz = ((int) Math.floor(cloud.initPosZ)) >> 4;
            if (!mc.theWorld.getChunkProvider()
                .chunkExists(cx, cz)) continue;

            renderMushTorex(
                mc,
                cloud,
                cloud.initPosX - rx,
                cloud.initPosY - ry,
                cloud.initPosZ - rz,
                event.partialTicks);
        }
    }

    private void renderMushTorex(Minecraft mc, CursedTorex cloud, double x, double y, double z, float partialTicks) {
        float scale = (float) cloud.getScale();
        float flashDuration = scale * FLASH_BASE_DURATION;
        float flareDuration = scale * FLARE_BASE_DURATION;

        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);

        boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
        if (fog) GL11.glDisable(GL11.GL_FOG);

        renderCloudlets(mc, cloud, partialTicks);
        if (cloud.ticksExisted < flareDuration + 1.0F) {
            renderFlares(mc, cloud, partialTicks, flareDuration);
        }
        renderFlashWrapper(cloud, partialTicks, flashDuration);

        if (fog) GL11.glEnable(GL11.GL_FOG);
        GL11.glPopMatrix();
    }

    private void renderCloudlets(Minecraft mc, CursedTorex cloud, float partialTicks) {
        if (cloud.cloudlets.isEmpty()) return;

        GL11.glPushMatrix();
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.0F);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDepthMask(false);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        RenderHelper.disableStandardItemLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

        mc.getTextureManager()
            .bindTexture(CLOUDLET_TEX);

        EntityLivingBase cam = mc.renderViewEntity != null ? mc.renderViewEntity : mc.thePlayer;
        if (cam != null) {
            sortCameraX = cam.posX;
            sortCameraY = cam.posY;
            sortCameraZ = cam.posZ;
        } else {
            sortCameraX = cloud.initPosX;
            sortCameraY = cloud.initPosY;
            sortCameraZ = cloud.initPosZ;
        }

        sortedCloudlets.clear();
        sortedCloudlets.addAll(cloud.cloudlets);
        sortedCloudlets.sort(cloudSorter);

        Tessellator tess = Tessellator.instance;

        // Проход 1: базовый дым и конденсационные кольца
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        tess.startDrawingQuads();
        for (int i = 0; i < sortedCloudlets.size(); i++) {
            Cloudlet c = sortedCloudlets.get(i);
            Vec3 vec = c.getInterpPos(partialTicks);
            tessellateCloudlet(
                tess,
                0.35F,
                vec.xCoord - cloud.initPosX,
                vec.yCoord - cloud.initPosY,
                vec.zCoord - cloud.initPosZ,
                c,
                partialTicks,
                false);
        }
        tess.draw();

        // Проход 2: аддитивное раскалённое свечение ядра
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        tess.startDrawingQuads();
        for (int i = 0; i < sortedCloudlets.size(); i++) {
            Cloudlet c = sortedCloudlets.get(i);
            if (c.type == CursedTorex.TorexType.CONDENSATION) continue;
            Vec3 vec = c.getInterpPos(partialTicks);
            tessellateCloudlet(
                tess,
                0.0F,
                vec.xCoord - cloud.initPosX,
                vec.yCoord - cloud.initPosY,
                vec.zCoord - cloud.initPosZ,
                c,
                partialTicks,
                true);
        }
        tess.draw();

        sortedCloudlets.clear();
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_LIGHTING);
        if (cullWasEnabled) GL11.glEnable(GL11.GL_CULL_FACE);
        RenderHelper.enableStandardItemLighting();
        GL11.glPopMatrix();
    }

    private void tessellateCloudlet(Tessellator tess, float minBrightness, double posX, double posY, double posZ,
        Cloudlet cloud, float partialTicks, boolean additive) {
        float a = cloud.getAlpha();
        if (a <= 0.001F) return;

        float scale = cloud.getScale();
        float f1 = ActiveRenderInfo.rotationX;
        float f2 = ActiveRenderInfo.rotationZ;
        float f3 = ActiveRenderInfo.rotationYZ;
        float f4 = ActiveRenderInfo.rotationXY;
        float f5 = ActiveRenderInfo.rotationXZ;

        float brightness = cloud.type == CursedTorex.TorexType.CONDENSATION ? 0.9F : 0.75F * cloud.colorMod;
        Vec3 color = cloud.getInterpColor(partialTicks);

        float r = Math.min(1F, Math.max(minBrightness, (float) color.xCoord * brightness));
        float g = Math.min(1F, Math.max(minBrightness, (float) color.yCoord * brightness));
        float b = Math.min(1F, Math.max(minBrightness, (float) color.zCoord * brightness));

        if (additive) {
            r = Math.max(r * 1.2F - 0.2F, 0F);
            g = Math.max(g * 1.2F - 0.2F, 0F);
            b = Math.max(b * 1.2F - 0.2F, 0F);
            if (r <= 0.002F && g <= 0.002F && b <= 0.002F) return;
        } else {
            float br2 = ((r + g + b) / 3F - 0.25F) * 1.5F;
            a *= Math.max(0F, 1F - Math.max(br2, 0F));
            if (a <= 0.001F) return;
        }

        tess.setColorRGBA_F(r, g, b, a);
        tess.addVertexWithUV(posX - f1 * scale - f3 * scale, posY - f5 * scale, posZ - f2 * scale - f4 * scale, 1, 1);
        tess.addVertexWithUV(posX - f1 * scale + f3 * scale, posY + f5 * scale, posZ - f2 * scale + f4 * scale, 1, 0);
        tess.addVertexWithUV(posX + f1 * scale + f3 * scale, posY + f5 * scale, posZ + f2 * scale + f4 * scale, 0, 0);
        tess.addVertexWithUV(posX + f1 * scale - f3 * scale, posY - f5 * scale, posZ + f2 * scale - f4 * scale, 0, 1);
    }

    private void renderFlares(Minecraft mc, CursedTorex cloud, float partialTicks, float flareDuration) {
        GL11.glPushMatrix();
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.0F);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDepthMask(false);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        RenderHelper.disableStandardItemLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

        mc.getTextureManager()
            .bindTexture(FLARE_TEX);

        Tessellator tess = Tessellator.instance;
        tess.startDrawingQuads();

        double age = Math.min(cloud.ticksExisted + partialTicks, flareDuration);
        float alpha = (float) Math.min(1D, (flareDuration - age) / flareDuration);
        float f1 = ActiveRenderInfo.rotationX;
        float f2 = ActiveRenderInfo.rotationZ;
        float f3 = ActiveRenderInfo.rotationYZ;
        float f4 = ActiveRenderInfo.rotationXY;
        float f5 = ActiveRenderInfo.rotationXZ;

        Random rand = new Random(cloud.getEntityId());
        for (int i = 0; i < 3; i++) {
            float fx = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
            float fy = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize + cloud.coreHeight);
            float fz = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
            float sc = (float) (10.0D * cloud.rollerSize);
            tess.setColorRGBA_F(1F, 1F, 1F, alpha);
            tess.addVertexWithUV(fx - f1 * sc - f3 * sc, fy - f5 * sc, fz - f2 * sc - f4 * sc, 1, 1);
            tess.addVertexWithUV(fx - f1 * sc + f3 * sc, fy + f5 * sc, fz - f2 * sc + f4 * sc, 1, 0);
            tess.addVertexWithUV(fx + f1 * sc + f3 * sc, fy + f5 * sc, fz + f2 * sc + f4 * sc, 0, 0);
            tess.addVertexWithUV(fx + f1 * sc - f3 * sc, fy - f5 * sc, fz + f2 * sc - f4 * sc, 0, 1);
        }
        tess.draw();

        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_LIGHTING);
        if (cullWasEnabled) GL11.glEnable(GL11.GL_CULL_FACE);
        RenderHelper.enableStandardItemLighting();
        GL11.glPopMatrix();
    }

    private void renderFlashWrapper(CursedTorex cloud, float interp, float flashDuration) {
        if (cloud.ticksExisted + interp > flashDuration * 6.0F) return;
        float scale = (float) cloud.getScale();
        double intensity = (cloud.ticksExisted + interp) / flashDuration * 2.0D;
        if (intensity < 1.0D) {
            double eased = 1.0D - (1.0D - intensity) * (1.0D - intensity);
            renderFlash(scale * (float) eased, 50.0D, cloud.coreHeight, 1.0D);
        } else {
            double size = Math.pow(Math.min(intensity, 20.0D), 0.5D);
            double alpha = Math.max(1.0D - Math.pow((intensity - 1.0D) / 8.0D, 0.5D), 0.0D);
            if (alpha > 0.002D) {
                renderFlash(scale * (float) size, 50.0D, cloud.coreHeight, alpha);
            }
        }
    }

    private void renderFlash(float scale, double intensity, double height, double alpha) {
        GL11.glPushMatrix();
        GL11.glScalef(0.2F, 0.2F, 0.2F);
        GL11.glTranslated(0, height * 4.0D, 0);

        RenderHelper.disableStandardItemLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

        boolean texWasEnabled = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.0F);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glDepthMask(false);

        Random random = new Random(432L);
        double[] m = new double[] { 1, 0, 0, 0, 1, 0, 0, 0, 1 };
        float a = (float) alpha;

        Tessellator tess = Tessellator.instance;
        tess.startDrawingQuads();
        for (int i = 0; i < 300; i++) {
            rotX(m, random.nextFloat() * 360.0F);
            rotY(m, random.nextFloat() * 360.0F);
            rotZ(m, random.nextFloat() * 360.0F);
            rotX(m, random.nextFloat() * 360.0F);
            rotY(m, random.nextFloat() * 360.0F);

            double vert1 = (random.nextFloat() * 20.0F + 15.0F) * (intensity * scale);
            double vert2 = (random.nextFloat() * 2.0F + 3.0F) * (intensity * scale);

            double p1x = m[0] * (-0.866D * vert2) + m[1] * vert1 + m[2] * (-0.5D * vert2);
            double p1y = m[3] * (-0.866D * vert2) + m[4] * vert1 + m[5] * (-0.5D * vert2);
            double p1z = m[6] * (-0.866D * vert2) + m[7] * vert1 + m[8] * (-0.5D * vert2);

            double p2x = m[0] * (0.866D * vert2) + m[1] * vert1 + m[2] * (-0.5D * vert2);
            double p2y = m[3] * (0.866D * vert2) + m[4] * vert1 + m[5] * (-0.5D * vert2);
            double p2z = m[6] * (0.866D * vert2) + m[7] * vert1 + m[8] * (-0.5D * vert2);

            double p3x = m[1] * vert1 + m[2] * vert2;
            double p3y = m[4] * vert1 + m[5] * vert2;
            double p3z = m[7] * vert1 + m[8] * vert2;

            addFlashTriQuad(tess, a, p1x, p1y, p1z, p2x, p2y, p2z);
            addFlashTriQuad(tess, a, p2x, p2y, p2z, p3x, p3y, p3z);
            addFlashTriQuad(tess, a, p3x, p3y, p3z, p1x, p1y, p1z);
        }
        tess.draw();

        GL11.glDepthMask(true);
        if (!cullWasEnabled) GL11.glDisable(GL11.GL_CULL_FACE);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        if (texWasEnabled) GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glEnable(GL11.GL_LIGHTING);
        RenderHelper.enableStandardItemLighting();
        GL11.glPopMatrix();
    }

    private static void addFlashTriQuad(Tessellator tess, float alpha, double ax, double ay, double az, double bx,
        double by, double bz) {
        tess.setColorRGBA_F(1.0F, 1.0F, 1.0F, alpha);
        tess.addVertex(0D, 0D, 0D);
        tess.setColorRGBA_F(1.0F, 1.0F, 1.0F, 0.0F);
        tess.addVertex(ax, ay, az);
        tess.addVertex(bx, by, bz);
        tess.addVertex(bx, by, bz);
    }

    private static void rotX(double[] m, float deg) {
        double rad = Math.toRadians(deg);
        double c = Math.cos(rad);
        double s = Math.sin(rad);
        for (int r = 0; r < 3; r++) {
            int i = r * 3;
            double m1 = m[i + 1];
            double m2 = m[i + 2];
            m[i + 1] = m1 * c + m2 * s;
            m[i + 2] = -m1 * s + m2 * c;
        }
    }

    private static void rotY(double[] m, float deg) {
        double rad = Math.toRadians(deg);
        double c = Math.cos(rad);
        double s = Math.sin(rad);
        for (int r = 0; r < 3; r++) {
            int i = r * 3;
            double m0 = m[i];
            double m2 = m[i + 2];
            m[i] = m0 * c - m2 * s;
            m[i + 2] = m0 * s + m2 * c;
        }
    }

    private static void rotZ(double[] m, float deg) {
        double rad = Math.toRadians(deg);
        double c = Math.cos(rad);
        double s = Math.sin(rad);
        for (int r = 0; r < 3; r++) {
            int i = r * 3;
            double m0 = m[i];
            double m1 = m[i + 1];
            m[i] = m0 * c + m1 * s;
            m[i + 1] = -m0 * s + m1 * c;
        }
    }

    private void triggerCameraShake(float maxDeg, long durationMs) {
        if (maxDeg <= 0.05F) return;
        this.shakeMaxDeg = Math.max(this.shakeMaxDeg, maxDeg);
        this.shakeDurationMs = Math.max(1L, durationMs);
        this.shakeEndMs = System.currentTimeMillis() + this.shakeDurationMs;
    }

    private void triggerFlash(float alpha, long durationMs, boolean balefire) {
        this.flashPeakAlpha = Math.max(this.flashPeakAlpha, alpha);
        this.flashDurationMs = Math.max(1L, durationMs);
        this.flashEndMs = System.currentTimeMillis() + this.flashDurationMs;
        this.flashBalefire = balefire;
    }

    @SubscribeEvent
    public void onFogColors(EntityViewRenderEvent.FogColors event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        if (player == null || mc.theWorld == null) return;

        if (shakeApplied) {
            restoreCameraShake(player);
        }

        long now = System.currentTimeMillis();
        if (now < shakeEndMs && shakeDurationMs > 0L) {
            float progress = (float) (shakeEndMs - now) / (float) shakeDurationMs;
            float amp = shakeMaxDeg * progress * progress;
            double t = now * 0.045D;
            float dyaw = (float) (Math.sin(t * 1.7D) * amp);
            float dpitch = (float) (Math.cos(t * 2.3D) * amp * 0.85F);

            player.rotationYaw += dyaw;
            player.prevRotationYaw += dyaw;
            player.rotationPitch += dpitch;
            player.prevRotationPitch += dpitch;
            appliedYaw = dyaw;
            appliedPitch = dpitch;
            shakeApplied = true;
        } else {
            shakeMaxDeg = 0.0F;
        }
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        if (player == null || mc.theWorld == null) {
            shakeApplied = false;
            appliedYaw = 0.0F;
            appliedPitch = 0.0F;
            return;
        }

        if (shakeApplied) {
            restoreCameraShake(player);
        }

        if (mc.currentScreen == null) {
            long now = System.currentTimeMillis();
            if (now < flashEndMs && flashDurationMs > 0L && flashPeakAlpha > 0.002F) {
                float p = (float) (flashEndMs - now) / (float) flashDurationMs;
                float a = flashPeakAlpha * p * p;
                renderFlashOverlay(mc, a, flashBalefire);
            } else {
                flashPeakAlpha = 0.0F;
            }
        }
    }

    private void restoreCameraShake(EntityPlayer player) {
        player.rotationYaw -= appliedYaw;
        player.prevRotationYaw -= appliedYaw;
        player.rotationPitch -= appliedPitch;
        player.prevRotationPitch -= appliedPitch;
        appliedYaw = 0.0F;
        appliedPitch = 0.0F;
        shakeApplied = false;
    }

    private void renderFlashOverlay(Minecraft mc, float alpha, boolean balefire) {
        ScaledResolution sr = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        double w = sr.getScaledWidth_double();
        double h = sr.getScaledHeight_double();

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glOrtho(0.0D, w, h, 0.0D, 1000.0D, 3000.0D);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glTranslated(0.0D, 0.0D, -2000.0D);

        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);

        if (balefire) {
            GL11.glColor4f(0.60F, 1.00F, 0.45F, alpha);
        } else {
            GL11.glColor4f(1.00F, 0.92F, 0.72F, alpha);
        }

        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2d(0.0D, 0.0D);
        GL11.glVertex2d(0.0D, h);
        GL11.glVertex2d(w, h);
        GL11.glVertex2d(w, 0.0D);
        GL11.glEnd();

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDepthMask(true);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopAttrib();
    }

    private void resetAll() {
        pendingSoundMush.clear();
        activeMushSims.clear();
        seenFlashes.clear();
        shakeEndMs = 0L;
        shakeMaxDeg = 0.0F;
        shakeApplied = false;
        appliedYaw = 0.0F;
        appliedPitch = 0.0F;
        flashEndMs = 0L;
        flashPeakAlpha = 0.0F;
    }

    private static final class MushEntry {

        final CursedTorex torex;
        boolean shocked = false;

        MushEntry(CursedTorex torex) {
            this.torex = torex;
        }
    }
}
