package com.bufka.cursedexplosions.explosion;

import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.hbm.entity.logic.EntityBalefire;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

public class BalefireCraterFixHandler {

    @SubscribeEvent
    public void onEntityJoinWorld(EntityJoinWorldEvent event) {
        if (event.world.isRemote || event.entity == null) return;
        if (event.entity.getClass() == EntityBalefire.class) {
            EntityBalefire src = (EntityBalefire) event.entity;
            event.setCanceled(true);
            CursedEntityBalefire fixed = new CursedEntityBalefire(event.world);
            fixed.setPosition(src.posX, src.posY, src.posZ);
            fixed.destructionRange = src.destructionRange;
            fixed.antimatter = src.antimatter;
            event.world.spawnEntityInWorld(fixed);
        }
    }
}
