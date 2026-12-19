// SPDX-FileCopyrightText: 2026 bufka2011
// SPDX-License-Identifier: LGPL-3.0-only
package com.bufka.cursedexplosions.client;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.bufka.cursedexplosions.CursedExplosions;
import com.bufka.cursedexplosions.client.particle.ParticleCursedWeld;
import com.hbm.particle.ParticleHadron;
import com.hbm.particle.ParticleSpark;
import com.hbm.tileentity.machine.TileEntityMachineArcWelder;
import com.hbm.tileentity.machine.TileEntityMachineSolderingStation;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class MachineEffectsHandler {

    private static final double EFFECT_RANGE_SQ = 26.0D * 26.0D;

    // Звуковые события NTM-Cursed (подключаются, если .ogg лежат в assets/cursedexplosions/sounds/external/)
    private static final ResourceLocation CURSED_WELDER_LOOP = new ResourceLocation(
        CursedExplosions.MODID,
        "external.arc_welder");
    private static final ResourceLocation CURSED_WELDER_START = new ResourceLocation(
        CursedExplosions.MODID,
        "external.arc_welder_start");
    private static final ResourceLocation CURSED_WELDER_STOP = new ResourceLocation(
        CursedExplosions.MODID,
        "external.arc_welder_stop");
    private static final ResourceLocation CURSED_SOLDER_LOOP = new ResourceLocation(
        CursedExplosions.MODID,
        "external.crafting_tech1_part");

    private static final ResourceLocation CURSED_WELDER_LOOP_OGG = new ResourceLocation(
        CursedExplosions.MODID,
        "sounds/external/stationeers_welder_dualmix_2.ogg");
    private static final ResourceLocation CURSED_WELDER_START_OGG = new ResourceLocation(
        CursedExplosions.MODID,
        "sounds/external/stationeers_welder_arc_start.ogg");
    private static final ResourceLocation CURSED_WELDER_STOP_OGG = new ResourceLocation(
        CursedExplosions.MODID,
        "sounds/external/stationeers_welder_arc_stop.ogg");
    private static final ResourceLocation CURSED_SOLDER_LOOP_OGG = new ResourceLocation(
        CursedExplosions.MODID,
        "sounds/external/crafting_tech1_part.ogg");

    // Запасные звуки HBM на случай отсутствия .ogg
    private static final ResourceLocation ELECTRIC_HUM = new ResourceLocation("hbm:block.electricHum");
    private static final ResourceLocation TESLA_START = new ResourceLocation("hbm:weapon.teslaShoot");
    private static final ResourceLocation TESLA_ARC = new ResourceLocation("hbm:weapon.tesla");
    private static final ResourceLocation SPARK_SFX = new ResourceLocation("hbm:block.spark");
    private static final ResourceLocation FIZZ_SFX = new ResourceLocation("random.fizz");

    private static final Field FX_LAYERS_FIELD = findFieldSafe(EffectRenderer.class, "fxLayers", "field_78876_b");

    private final Map<Long, MachineState> activeMachines = new HashMap<Long, MachineState>();
    private final List<double[]> activeTips = new ArrayList<double[]>();
    private World lastWorld;
    private long tickCounter = 0L;

    private Boolean hasWelderLoopOgg;
    private Boolean hasWelderStartOgg;
    private Boolean hasWelderStopOgg;
    private Boolean hasSolderLoopOgg;

    private static Field findFieldSafe(Class<?> clazz, String... names) {
        try {
            return ReflectionHelper.findField(clazz, names);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean resourceExists(Minecraft mc, ResourceLocation loc) {
        try {
            mc.getResourceManager()
                .getResource(loc);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean hasWelderLoop(Minecraft mc) {
        if (hasWelderLoopOgg == null) hasWelderLoopOgg = Boolean.valueOf(resourceExists(mc, CURSED_WELDER_LOOP_OGG));
        return hasWelderLoopOgg.booleanValue();
    }

    private boolean hasWelderStart(Minecraft mc) {
        if (hasWelderStartOgg == null) hasWelderStartOgg = Boolean.valueOf(resourceExists(mc, CURSED_WELDER_START_OGG));
        return hasWelderStartOgg.booleanValue();
    }

    private boolean hasWelderStop(Minecraft mc) {
        if (hasWelderStopOgg == null) hasWelderStopOgg = Boolean.valueOf(resourceExists(mc, CURSED_WELDER_STOP_OGG));
        return hasWelderStopOgg.booleanValue();
    }

    private boolean hasSolderLoop(Minecraft mc) {
        if (hasSolderLoopOgg == null) hasSolderLoopOgg = Boolean.valueOf(resourceExists(mc, CURSED_SOLDER_LOOP_OGG));
        return hasSolderLoopOgg.booleanValue();
    }

    private static long packPos(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38) | (((long) z & 0x3FFFFFFL) << 12) | ((long) y & 0xFFFL);
    }

    private static ForgeDirection safeFacing(int meta) {
        int raw = meta >= 10 ? meta - 10 : meta;
        ForgeDirection dir = ForgeDirection.getOrientation(raw);
        if (dir == ForgeDirection.UNKNOWN || dir == ForgeDirection.UP || dir == ForgeDirection.DOWN) {
            return ForgeDirection.NORTH;
        }
        return dir;
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getMinecraft();
        World world = mc.theWorld;
        EntityPlayer player = mc.thePlayer;

        if (world == null || player == null) {
            stopAllSounds(mc);
            return;
        }
        if (world != lastWorld) {
            stopAllSounds(mc);
            lastWorld = world;
        }
        if (mc.isGamePaused()) return;

        tickCounter++;
        activeTips.clear();

        List<?> tiles = world.loadedTileEntityList;
        for (int i = 0; i < tiles.size(); i++) {
            Object obj = tiles.get(i);
            if (!(obj instanceof TileEntityMachineArcWelder) && !(obj instanceof TileEntityMachineSolderingStation)) {
                continue;
            }

            TileEntity te = (TileEntity) obj;
            if (te.isInvalid()) continue;

            double dx = player.posX - (te.xCoord + 0.5D);
            double dy = player.posY - (te.yCoord + 0.5D);
            double dz = player.posZ - (te.zCoord + 0.5D);
            if (dx * dx + dy * dy + dz * dz > EFFECT_RANGE_SQ) continue;

            boolean isWelder = te instanceof TileEntityMachineArcWelder;
            int progress = isWelder ? ((TileEntityMachineArcWelder) te).progress
                : ((TileEntityMachineSolderingStation) te).progress;

            long key = packPos(te.xCoord, te.yCoord, te.zCoord);
            MachineState state = activeMachines.get(key);
            if (state == null) {
                state = new MachineState(te, isWelder);
                activeMachines.put(key, state);
            }
            state.seenTick = tickCounter;

            if (progress > 0) {
                if (progress == state.lastProgress) {
                    state.staleTicks++;
                } else {
                    state.staleTicks = 0;
                    state.lastProgress = progress;
                }
            } else {
                state.staleTicks = 0;
                state.lastProgress = 0;
            }

            boolean rawActive = progress > 0 && state.staleTicks < 8;
            if (rawActive) {
                state.graceTicks = 2;
            } else if (state.graceTicks > 0) {
                state.graceTicks--;
            }

            boolean working = state.graceTicks > 0;
            ForgeDirection dir = safeFacing(te.getBlockMetadata());

            double tipX;
            double tipY;
            double tipZ;
            if (isWelder) {
                tipX = te.xCoord + 0.5D - dir.offsetX * 0.5D;
                tipY = te.yCoord + 1.25D;
                tipZ = te.zCoord + 0.5D - dir.offsetZ * 0.5D;
            } else {
                ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
                tipX = te.xCoord + 0.5D - dir.offsetX * 0.5D + rot.offsetX * 0.5D;
                tipY = te.yCoord + 1.125D;
                tipZ = te.zCoord + 0.5D - dir.offsetZ * 0.5D + rot.offsetZ * 0.5D;
            }

            if (working) {
                activeTips.add(new double[] { tipX, tipY, tipZ });

                if (!state.wasWorking) {
                    startMachineAudio(mc, state, te.xCoord + 0.5F, te.yCoord + 0.5F, te.zCoord + 0.5F);
                } else if (state.loopSound == null || state.loopSound.isDonePlaying()) {
                    startLoopSound(mc, state);
                }

                if (isWelder) {
                    spawnArcWelderEffects(mc, world, state, tipX, tipY, tipZ, !hasWelderLoop(mc));
                } else {
                    spawnSolderingEffects(mc, world, state, tipX, tipY, tipZ, !hasSolderLoop(mc));
                }
            } else if (state.wasWorking) {
                stopMachineAudio(mc, state, te.xCoord + 0.5F, te.yCoord + 0.5F, te.zCoord + 0.5F);
            }

            state.wasWorking = working;
        }

        Iterator<Map.Entry<Long, MachineState>> it = activeMachines.entrySet()
            .iterator();
        while (it.hasNext()) {
            MachineState st = it.next()
                .getValue();
            if (st.seenTick != tickCounter || st.te.isInvalid()) {
                stopLoopOnly(mc, st);
                it.remove();
            }
        }

        if (!activeTips.isEmpty()) {
            suppressDefaultHbmSparks(mc);
        }
    }

    private void startMachineAudio(Minecraft mc, MachineState state, float sx, float sy, float sz) {
        if (state.isWelder) {
            if (hasWelderStart(mc)) {
                mc.getSoundHandler()
                    .playSound(new PositionedSoundRecord(CURSED_WELDER_START, 1.4F, 1.0F, sx, sy, sz));
            } else if (!hasWelderLoop(mc)) {
                playAttenuatedOneShot(
                    mc,
                    TESLA_START,
                    0.55F,
                    1.12F + mc.theWorld.rand.nextFloat() * 0.16F,
                    22.0F,
                    sx,
                    sy,
                    sz);
            }
        } else if (!hasSolderLoop(mc)) {
            playAttenuatedOneShot(mc, FIZZ_SFX, 0.18F, 1.75F + mc.theWorld.rand.nextFloat() * 0.2F, 14.0F, sx, sy, sz);
        }
        startLoopSound(mc, state);
    }

    private void startLoopSound(Minecraft mc, MachineState state) {
        stopLoopOnly(mc, state);
        if (state.isWelder) {
            if (hasWelderLoop(mc)) {
                state.loopSound = new MachineLoopSound(CURSED_WELDER_LOOP, state.te, 1.4F, 1.0F, 22.4F, true);
            } else {
                state.loopSound = new MachineLoopSound(ELECTRIC_HUM, state.te, 0.36F, 1.35F, 20.0F, false);
            }
        } else {
            if (hasSolderLoop(mc)) {
                state.loopSound = new MachineLoopSound(CURSED_SOLDER_LOOP, state.te, 1.0F, 1.0F, 16.0F, true);
            } else {
                state.loopSound = new MachineLoopSound(ELECTRIC_HUM, state.te, 0.15F, 1.75F, 14.0F, false);
            }
        }
        mc.getSoundHandler()
            .playSound(state.loopSound);
    }

    private void stopMachineAudio(Minecraft mc, MachineState state, float sx, float sy, float sz) {
        boolean wasLoopPlaying = state.loopSound != null && !state.loopSound.isDonePlaying();
        stopLoopOnly(mc, state);
        if (state.isWelder && wasLoopPlaying) {
            if (hasWelderStop(mc)) {
                mc.getSoundHandler()
                    .playSound(new PositionedSoundRecord(CURSED_WELDER_STOP, 1.4F, 1.0F, sx, sy, sz));
            } else if (!hasWelderLoop(mc)) {
                playAttenuatedOneShot(
                    mc,
                    FIZZ_SFX,
                    0.28F,
                    1.10F + mc.theWorld.rand.nextFloat() * 0.18F,
                    18.0F,
                    sx,
                    sy,
                    sz);
            }
        }
    }

    private void stopLoopOnly(Minecraft mc, MachineState state) {
        if (state.loopSound != null) {
            state.loopSound.stopSound();
            mc.getSoundHandler()
                .stopSound(state.loopSound);
            state.loopSound = null;
        }
    }

    private void stopAllSounds(Minecraft mc) {
        for (MachineState st : activeMachines.values()) {
            stopLoopOnly(mc, st);
        }
        activeMachines.clear();
        activeTips.clear();
    }

    private void spawnArcWelderEffects(Minecraft mc, World world, MachineState state, double x, double y, double z,
        boolean fallbackAudio) {
        Random rand = world.rand;

        if (tickCounter % 2 == 0 || rand.nextInt(3) == 0) {
            float size = 0.24F + rand.nextFloat() * 0.16F;
            mc.effectRenderer.addEffect(
                new ParticleCursedWeld(
                    world,
                    x + rand.nextGaussian() * 0.025D,
                    y + rand.nextGaussian() * 0.025D,
                    z + rand.nextGaussian() * 0.025D,
                    0.0D,
                    0.0D,
                    0.0D,
                    ParticleCursedWeld.TYPE_ARC_FLASH,
                    3 + rand.nextInt(2),
                    size,
                    size * 1.15F,
                    0.78F,
                    0.94F,
                    1.00F,
                    0.90F));
        }

        if (tickCounter % 2 == rand.nextInt(2)) {
            int count = 1 + rand.nextInt(3);
            for (int i = 0; i < count; i++) {
                double theta = rand.nextDouble() * Math.PI * 2.0D;
                double speed = 0.14D + rand.nextDouble() * 0.22D;
                double mx = Math.cos(theta) * speed;
                double my = 0.08D + rand.nextDouble() * 0.16D;
                double mz = Math.sin(theta) * speed;
                mc.effectRenderer.addEffect(
                    new ParticleCursedWeld(
                        world,
                        x + rand.nextGaussian() * 0.04D,
                        y + rand.nextGaussian() * 0.02D,
                        z + rand.nextGaussian() * 0.04D,
                        mx,
                        my,
                        mz,
                        ParticleCursedWeld.TYPE_SPARK,
                        10 + rand.nextInt(10),
                        0.022F + rand.nextFloat() * 0.012F,
                        0.015F,
                        1.0F,
                        0.93F,
                        0.50F,
                        0.95F));
            }
        }

        int smokeAmt = 1 + rand.nextInt(2);
        for (int i = 0; i < smokeAmt; i++) {
            mc.effectRenderer.addEffect(
                new ParticleCursedWeld(
                    world,
                    x + rand.nextGaussian() * 0.04D,
                    y + 0.04D,
                    z + rand.nextGaussian() * 0.04D,
                    rand.nextGaussian() * 0.012D,
                    0.025D + rand.nextDouble() * 0.020D,
                    rand.nextGaussian() * 0.012D,
                    ParticleCursedWeld.TYPE_SMOKE,
                    28 + rand.nextInt(14),
                    0.12F,
                    0.52F,
                    0.80F,
                    0.925F,
                    0.95F,
                    0.36F));
        }

        if (fallbackAudio && --state.soundCooldown <= 0) {
            state.soundCooldown = 3 + rand.nextInt(4);
            boolean useTesla = rand.nextInt(3) == 0;
            playAttenuatedOneShot(
                mc,
                useTesla ? TESLA_ARC : SPARK_SFX,
                useTesla ? 0.42F : 0.50F,
                0.85F + rand.nextFloat() * 0.40F,
                20.0F,
                (float) x,
                (float) y,
                (float) z);
        }
    }

    private void spawnSolderingEffects(Minecraft mc, World world, MachineState state, double x, double y, double z,
        boolean fallbackAudio) {
        Random rand = world.rand;

        if (tickCounter % 4 == rand.nextInt(4)) {
            int count = 1 + rand.nextInt(3);
            for (int i = 0; i < count; i++) {
                double theta = rand.nextDouble() * Math.PI * 2.0D;
                double speed = 0.05D + rand.nextDouble() * 0.09D;
                mc.effectRenderer.addEffect(
                    new ParticleCursedWeld(
                        world,
                        x + rand.nextGaussian() * 0.03D,
                        y + rand.nextGaussian() * 0.02D,
                        z + rand.nextGaussian() * 0.03D,
                        Math.cos(theta) * speed,
                        0.03D + rand.nextDouble() * 0.08D,
                        Math.sin(theta) * speed,
                        ParticleCursedWeld.TYPE_SPARK,
                        6 + rand.nextInt(7),
                        0.014F,
                        0.010F,
                        1.0F,
                        0.93F,
                        0.50F,
                        0.90F));
            }
        }

        if (tickCounter % 3 == 0) {
            mc.effectRenderer.addEffect(
                new ParticleCursedWeld(
                    world,
                    x + rand.nextGaussian() * 0.03D,
                    y + 0.03D,
                    z + rand.nextGaussian() * 0.03D,
                    rand.nextGaussian() * 0.008D,
                    0.018D + rand.nextDouble() * 0.014D,
                    rand.nextGaussian() * 0.008D,
                    ParticleCursedWeld.TYPE_SMOKE,
                    22 + rand.nextInt(10),
                    0.07F,
                    0.28F,
                    0.88F,
                    0.88F,
                    0.85F,
                    0.26F));
        }

        if (fallbackAudio && --state.soundCooldown <= 0) {
            state.soundCooldown = 8 + rand.nextInt(7);
            boolean fizz = rand.nextInt(3) != 0;
            playAttenuatedOneShot(
                mc,
                fizz ? FIZZ_SFX : SPARK_SFX,
                fizz ? 0.16F : 0.22F,
                fizz ? (1.55F + rand.nextFloat() * 0.40F) : (1.30F + rand.nextFloat() * 0.35F),
                14.0F,
                (float) x,
                (float) y,
                (float) z);
        }
    }

    private void playAttenuatedOneShot(Minecraft mc, ResourceLocation loc, float maxVol, float pitch, float range,
        float x, float y, float z) {
        EntityPlayer player = mc.thePlayer;
        if (player == null) return;
        double dist = Math.sqrt(
            (player.posX - x) * (player.posX - x) + (player.posY - y) * (player.posY - y)
                + (player.posZ - z) * (player.posZ - z));
        if (dist >= range) return;
        float vol = (float) (maxVol * (1.0D - dist / range));
        if (vol <= 0.01F) return;
        mc.getSoundHandler()
            .playSound(new PositionedSoundRecord(loc, vol, pitch, x, y, z));
    }

    @SuppressWarnings("unchecked")
    private void suppressDefaultHbmSparks(Minecraft mc) {
        if (FX_LAYERS_FIELD == null || mc.effectRenderer == null) return;
        List<?>[] fxLayers;
        try {
            fxLayers = (List<?>[]) FX_LAYERS_FIELD.get(mc.effectRenderer);
        } catch (Throwable ignored) {
            return;
        }
        if (fxLayers == null || fxLayers.length <= 3 || fxLayers[3] == null || fxLayers[3].isEmpty()) return;

        List<?> layer3 = fxLayers[3];
        for (int i = 0; i < layer3.size(); i++) {
            Object obj = layer3.get(i);
            if (!(obj instanceof ParticleHadron) && !(obj instanceof ParticleSpark)) continue;
            EntityFX fx = (EntityFX) obj;
            if (fx.isDead) continue;

            for (int t = 0; t < activeTips.size(); t++) {
                double[] tip = activeTips.get(t);
                double dx = fx.posX - tip[0];
                double dy = fx.posY - tip[1];
                double dz = fx.posZ - tip[2];
                if (dx * dx + dy * dy + dz * dz < 1.44D) {
                    fx.setDead();
                    break;
                }
            }
        }
    }

    private static final class MachineState {

        final TileEntity te;
        final boolean isWelder;
        long seenTick = 0L;
        int lastProgress = 0;
        int staleTicks = 0;
        int graceTicks = 0;
        boolean wasWorking = false;
        int soundCooldown = 0;
        MachineLoopSound loopSound = null;

        MachineState(TileEntity te, boolean isWelder) {
            this.te = te;
            this.isWelder = isWelder;
        }
    }

    private static final class MachineLoopSound extends PositionedSound implements ITickableSound {

        private final TileEntity te;
        private final float maxVolume;
        private final float range;
        private final boolean linearAttenuation;
        private boolean done = false;

        MachineLoopSound(ResourceLocation loc, TileEntity te, float maxVolume, float pitch, float range,
            boolean linearAttenuation) {
            super(loc);
            this.te = te;
            this.maxVolume = maxVolume;
            this.range = range;
            this.linearAttenuation = linearAttenuation;
            this.repeat = true;
            this.field_147665_h = 0;
            this.field_147663_c = pitch;
            this.field_147666_i = linearAttenuation ? AttenuationType.LINEAR : AttenuationType.NONE;
            this.xPosF = te.xCoord + 0.5F;
            this.yPosF = te.yCoord + 0.5F;
            this.zPosF = te.zCoord + 0.5F;
            this.volume = maxVolume;
            if (!linearAttenuation) {
                update();
            }
        }

        @Override
        public void update() {
            Minecraft mc = Minecraft.getMinecraft();
            EntityPlayer player = mc.thePlayer;
            if (te == null || te.isInvalid() || mc.theWorld == null || player == null) {
                done = true;
                volume = 0.0F;
                return;
            }
            if (!linearAttenuation) {
                double dist = Math.sqrt(
                    (player.posX - xPosF) * (player.posX - xPosF) + (player.posY - yPosF) * (player.posY - yPosF)
                        + (player.posZ - zPosF) * (player.posZ - zPosF));
                volume = (float) Math.max(0.0D, maxVolume * (1.0D - dist / range));
            }
        }

        @Override
        public boolean isDonePlaying() {
            return done;
        }

        void stopSound() {
            done = true;
        }
    }
}
