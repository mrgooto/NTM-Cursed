// Ported from NTM-Cursed-Addon (SPDX-FileCopyrightText: 2026 Leafia, movblock)
package com.bufka.cursedexplosions.machines;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.hbm.blocks.BlockDummyable;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.fluid.trait.FT_Heatable;
import com.hbm.inventory.fluid.trait.FT_Heatable.HeatingStep;
import com.hbm.inventory.fluid.trait.FT_Heatable.HeatingType;
import com.hbm.items.machine.IItemFluidIdentifier;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.saveddata.TomSaveData;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;

import api.hbm.fluidmk2.IFluidStandardTransceiverMK2;
import api.hbm.tile.IHeatSource;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;

public class HPBoilerTE extends TileEntityMachineBase implements IFluidStandardTransceiverMK2, IGUIProvider {

    public static int maxHeat = 128_000_000;
    public static double diffusion = 0.1D;
    public static final int MIN_COMPRESSION = 1;
    public static final int MAX_COMPRESSION = 5;

    public int heat;
    public int compression = 4;
    public boolean isOn = false;
    public FluidTank input;
    public FluidTank output;
    public int inAmt;
    public int outAmt;
    public double efficiency = 1.0D;
    public int heatReq;

    private AxisAlignedBB bb;
    private AudioWrapper audio;
    private int audioTime;
    private PortDef[] cachedPorts;

    public HPBoilerTE() {
        super(5);
        setFluid(Fluids.WATER, compression);
    }

    private static int gcd(int a, int b) {
        int x = Math.abs(a);
        int y = Math.abs(b);
        while (y != 0) {
            int t = x % y;
            x = y;
            y = t;
        }
        return x;
    }

    public void setFluid(FluidType fluid, int requestedCompression) {
        if (fluid == null || fluid == Fluids.NONE) return;
        int safeComp = Math.max(MIN_COMPRESSION, Math.min(requestedCompression, MAX_COMPRESSION));
        BoilData dat = getBoiledFluid(fluid, safeComp);
        if (dat.outType == Fluids.NONE || dat.inAmt <= 0 || dat.outAmt <= 0 || dat.heatReq <= 0) {
            return;
        }
        boolean typeChanged = input == null || output == null
            || input.getTankType() != fluid
            || output.getTankType() != dat.outType;
        if (typeChanged || this.compression != dat.compression
            || this.inAmt != dat.inAmt
            || this.outAmt != dat.outAmt) {
            int oldIn = input != null && input.getTankType() == fluid ? input.getFill() : 0;
            int oldOut = output != null && output.getTankType() == dat.outType ? output.getFill() : 0;
            input = new FluidTank(fluid, 64000 * dat.inAmt);
            output = new FluidTank(dat.outType, 64000 * dat.outAmt);
            input.setFill(Math.min(oldIn, input.getMaxFill()));
            output.setFill(Math.min(oldOut, output.getMaxFill()));
            this.compression = dat.compression;
            this.inAmt = dat.inAmt;
            this.outAmt = dat.outAmt;
            this.efficiency = dat.efficiency;
            this.heatReq = dat.heatReq;
            if (fluidInPorts != null && fluidInPorts.length > 0) {
                fluidInPorts[0].setupType(
                    input.getTankType()
                        .getNetworkProvider());
            }
            if (fluidOutPorts != null && fluidOutPorts.length > 0) {
                fluidOutPorts[0].setupType(
                    output.getTankType()
                        .getNetworkProvider());
            }
            markDirty();
        }
    }

    public PortDef[] getPorts() {
        if (cachedPorts == null) {
            ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset)
                .getRotation(ForgeDirection.UP);
            cachedPorts = new PortDef[] { PortDef.make(xCoord + dir.offsetX, yCoord + 1, zCoord + dir.offsetZ, dir),
                PortDef.make(xCoord - dir.offsetX, yCoord + 1, zCoord - dir.offsetZ, dir.getOpposite()) };
        }
        return cachedPorts;
    }

    @Override
    public void updateEntity() {
        if (!worldObj.isRemote) {
            this.setupFluidPorts(getPorts());
            this.updatePortFIFO();

            isOn = false;
            input.loadTank(0, 1, slots);
            output.unloadTank(2, 3, slots);

            ItemStack idStack = slots[4];
            if (idStack != null && idStack.getItem() instanceof IItemFluidIdentifier) {
                FluidType target = ((IItemFluidIdentifier) idStack.getItem())
                    .getType(worldObj, xCoord, yCoord, zCoord, idStack);
                if (target != null && target != input.getTankType()) {
                    setFluid(target, compression);
                }
            }

            int light = this.worldObj.getSavedLightValue(EnumSkyBlock.Sky, this.xCoord, this.yCoord, this.zCoord);
            if (light > 7 && TomSaveData.forWorld(worldObj).fire > 1e-5) {
                this.heat += (int) ((maxHeat - heat) * 0.000005D);
            }

            tryPullHeat();
            tryConvert();
            networkPackNT(25);
        } else {
            tickSound();
        }
    }

    private void tickSound() {
        int remaining = isOn ? 20 : audioTime;
        if (remaining == 0) {
            stopAudio();
            return;
        }
        audioTime = remaining - 1;
        if (audio == null) {
            audio = createAudioLoop();
            audio.startSound();
        } else if (!audio.isPlaying()) {
            audio = rebootAudio(audio);
        }
        audio.updateVolume(getVolume(1.0F));
        audio.keepAlive();
    }

    private void stopAudio() {
        AudioWrapper prev = audio;
        audio = null;
        if (prev != null) prev.stopSound();
    }

    protected void tryPullHeat() {
        TileEntity con = worldObj.getTileEntity(xCoord, yCoord - 1, zCoord);
        if (con instanceof IHeatSource) {
            IHeatSource source = (IHeatSource) con;
            int diff = source.getHeatStored() - this.heat;
            if (diff == 0) return;
            if (diff > 0) {
                diff = (int) Math.ceil(diff * diffusion);
                diff = Math.min(diff, maxHeat - this.heat);
                source.useUpHeat(diff);
                this.heat += diff;
                if (this.heat > maxHeat) this.heat = maxHeat;
                return;
            }
        }
        this.heat = Math.max(this.heat - Math.max(this.heat / 1000, 1), 0);
    }

    public void tryConvert() {
        if (inAmt <= 0 || outAmt <= 0 || heatReq <= 0) return;
        int inputOps = input.getFill() / inAmt;
        int outputOps = (output.getMaxFill() - output.getFill()) / outAmt;
        int heatOps = (int) (this.heat * efficiency) / heatReq;
        int ops = Math.min(inputOps, Math.min(outputOps, heatOps));
        if (ops <= 0) return;

        input.setFill(input.getFill() - inAmt * ops);
        output.setFill(output.getFill() + outAmt * ops);
        this.heat = Math.max(0, this.heat - heatReq * ops);
        if (worldObj.rand.nextInt(400) == 0) {
            worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 2.0D, zCoord + 0.5D, NTMSounds.BOILER_GROAN, 0.5F, 1.0F);
        }
        this.isOn = true;
    }

    public static class BoilData {

        public final FluidType outType;
        public final int compression;
        public final int inAmt;
        public final int outAmt;
        public final double efficiency;
        public final int heatReq;

        public BoilData(FluidType outType, int comp, int inAmt, int outAmt, double efficiency, int heatReq) {
            this.outType = outType;
            this.compression = comp;
            this.inAmt = inAmt;
            this.outAmt = outAmt;
            this.efficiency = efficiency;
            this.heatReq = heatReq;
        }
    }

    public BoilData getBoiledFluid(FluidType fluid, int maxComp) {
        int clamped = Math.max(MIN_COMPRESSION, Math.min(maxComp, MAX_COMPRESSION));

        // В HBM-Space 1.7.10 все 4 ступени пара описаны внутри WATER (Fluids.java:824-828),
        // а у STEAM/HOTSTEAM/SUPERHOTSTEAM нет отдельного FT_Heatable.
        if (fluid == Fluids.WATER) {
            int tier = Math.min(clamped, 4);
            FluidType outType;
            int reqIn;
            int prodOut;
            int reqHeat;
            switch (tier) {
                case 1:
                    outType = Fluids.STEAM;
                    reqIn = 1;
                    prodOut = 100;
                    reqHeat = 200;
                    break;
                case 2:
                    outType = Fluids.HOTSTEAM;
                    reqIn = 1;
                    prodOut = 10;
                    reqHeat = 220;
                    break;
                case 3:
                    outType = Fluids.SUPERHOTSTEAM;
                    reqIn = 1;
                    prodOut = 1;
                    reqHeat = 238;
                    break;
                case 4:
                default:
                    outType = Fluids.ULTRAHOTSTEAM;
                    reqIn = 10;
                    prodOut = 1;
                    reqHeat = 2500;
                    break;
            }
            reqHeat = Math.max(1, (int) (reqHeat / Math.pow(1.5D, tier - 1)));
            int div = gcd(gcd(reqIn, prodOut), reqHeat);
            if (div > 1) {
                reqIn /= div;
                prodOut /= div;
                reqHeat /= div;
            }
            return new BoilData(outType, tier, reqIn, prodOut, 1.0D, reqHeat);
        }

        FluidType cur = fluid;
        FluidType outType = Fluids.NONE;
        int comp = 0;
        int reqIn = 0;
        int prodOut = 0;
        int reqHeat = 0;

        for (int i = 0; i < clamped; i++) {
            FT_Heatable trait = cur.getTrait(FT_Heatable.class);
            if (trait == null) break;
            double stepEff = trait.getEfficiency(HeatingType.BOILER);
            if (stepEff <= 0.0D) break;
            HeatingStep step = trait.getFirstStep();
            if (step == null || step.typeProduced == null) break;
            if (comp == 0) {
                reqIn = step.amountReq;
                prodOut = step.amountProduced;
                reqHeat = step.heatReq;
            } else {
                int prevOut = prodOut;
                int g = gcd(prevOut, step.amountReq);
                if (g <= 0) break;
                int prefixMul = step.amountReq / g;
                int stepMul = prevOut / g;
                reqIn *= prefixMul;
                prodOut = step.amountProduced * stepMul;
                reqHeat = reqHeat * prefixMul + step.heatReq * stepMul;
            }
            comp++;
            outType = cur = step.typeProduced;
        }
        if (comp <= 0) {
            return new BoilData(Fluids.NONE, 0, 0, 0, 1.0D, 0);
        }
        reqHeat = Math.max(1, (int) (reqHeat / Math.pow(1.5D, comp - 1)));
        int div = gcd(gcd(reqIn, prodOut), reqHeat);
        if (div > 1) {
            reqIn /= div;
            prodOut /= div;
            reqHeat /= div;
        }
        return new BoilData(outType, comp, reqIn, prodOut, 1.0D, reqHeat);
    }

    @Override
    public AudioWrapper createAudioLoop() {
        return MainRegistry.proxy
            .getLoopedSound(NTMSounds.BOILER_LOOP, xCoord, yCoord, zCoord, 0.125F, 10.0F, 1.0F, 20);
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        stopAudio();
    }

    @Override
    public void invalidate() {
        super.invalidate();
        stopAudio();
    }

    @Override
    public String getName() {
        return "tile.hp_boiler.name";
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (stack == null) return false;
        if (slot == 4) return stack.getItem() instanceof IItemFluidIdentifier;
        return slot >= 0 && slot <= 3;
    }

    @Override
    public FluidTank[] getReceivingTanks() {
        return new FluidTank[] { input };
    }

    @Override
    public FluidTank[] getSendingTanks() {
        return new FluidTank[] { output };
    }

    @Override
    public FluidTank[] getAllTanks() {
        return new FluidTank[] { input, output };
    }

    @Override
    public void serialize(ByteBuf buf) {
        super.serialize(buf);
        input.serialize(buf);
        output.serialize(buf);
        buf.writeInt(compression);
        buf.writeInt(heat);
        buf.writeBoolean(isOn);
        buf.writeInt(heatReq);
        buf.writeInt(inAmt);
        buf.writeInt(outAmt);
    }

    @Override
    public void deserialize(ByteBuf buf) {
        super.deserialize(buf);
        input.deserialize(buf);
        output.deserialize(buf);
        compression = buf.readInt();
        heat = buf.readInt();
        isOn = buf.readBoolean();
        heatReq = buf.readInt();
        inAmt = buf.readInt();
        outAmt = buf.readInt();
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setString(
            "fluid",
            input.getTankType()
                .getName());
        nbt.setInteger("compression", compression);
        nbt.setInteger("heat", heat);
        input.writeToNBT(nbt, "input");
        output.writeToNBT(nbt, "output");
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        int savedComp = nbt.getInteger("compression");
        compression = savedComp <= 0 ? 4 : Math.max(MIN_COMPRESSION, Math.min(savedComp, MAX_COMPRESSION));
        heat = nbt.getInteger("heat");
        FluidType saved = Fluids.fromName(nbt.getString("fluid"));
        setFluid(saved != null && saved != Fluids.NONE ? saved : Fluids.WATER, compression);
        input.readFromNBT(nbt, "input");
        output.readFromNBT(nbt, "output");
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        if (bb == null) {
            bb = AxisAlignedBB.getBoundingBox(xCoord - 1, yCoord, zCoord - 1, xCoord + 2, yCoord + 4, zCoord + 2);
        }
        return bb;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public double getMaxRenderDistanceSquared() {
        return 65536.0D;
    }

    @Override
    public Container provideContainer(int id, EntityPlayer player, World world, int x, int y, int z) {
        return new HPBoilerContainer(player.inventory, this);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Object provideGUI(int id, EntityPlayer player, World world, int x, int y, int z) {
        return new HPBoilerGUI(player.inventory, this);
    }
}
