package com.bufka.cursedexplosions.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;

import com.bufka.cursedexplosions.machines.HPBoilerTE;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class PacketHPBoilerCompression implements IMessage {

    private int x;
    private int y;
    private int z;
    private int compression;

    public PacketHPBoilerCompression() {}

    public PacketHPBoilerCompression(int x, int y, int z, int compression) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.compression = compression;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        compression = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(compression);
    }

    public static class Handler implements IMessageHandler<PacketHPBoilerCompression, IMessage> {

        @Override
        public IMessage onMessage(PacketHPBoilerCompression msg, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || player.worldObj == null) return null;
            if (player.getDistanceSq(msg.x + 0.5D, msg.y + 0.5D, msg.z + 0.5D) > 64.0D) return null;
            TileEntity te = player.worldObj.getTileEntity(msg.x, msg.y, msg.z);
            if (te instanceof HPBoilerTE) {
                HPBoilerTE boiler = (HPBoilerTE) te;
                int clamped = Math
                    .max(HPBoilerTE.MIN_COMPRESSION, Math.min(msg.compression, HPBoilerTE.MAX_COMPRESSION));
                boiler.setFluid(boiler.input.getTankType(), clamped);
                boiler.markDirty();
                boiler.networkPackNT(25);
            }
            return null;
        }
    }
}
