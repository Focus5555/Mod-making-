package com.example;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;

public class ExampleMod implements ModInitializer {
    // ปรับค่าได้ตรงนี้
    private static final double RADIUS = 6.0;
    private static final int MAX_MOBS = 100;

    private static final String MARK = " ✦x";
    private static final Pattern COUNT = Pattern.compile(" ✦x(\\d+)$");
    private int ticks;

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++ticks % 20 != 0) return; // ทุก 1 วินาที
            for (ServerLevel level : server.getAllLevels()) {
                List<Entity> all = new ArrayList<>();
                level.getAllEntities().forEach(all::add);
                for (Entity e : all) {
                    if (e.isRemoved()) continue;
                    if (e instanceof ItemEntity item) mergeItems(level, item);
                    else if (e instanceof Mob mob && canStack(mob)) mergeMobs(level, mob);
                }
            }
        });

        // ตัวในกองตาย 1 ตัว ให้เกิดกองใหม่ที่เหลือจำนวน -1
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return;
            int count = countOf(mob);
            if (count <= 1) return;
            Entity next = mob.getType().create(level, EntitySpawnReason.TRIGGERED);
            if (!(next instanceof Mob rest)) return;
            rest.snapTo(mob.getX(), mob.getY(), mob.getZ(), mob.getYRot(), mob.getXRot());
            setCount(rest, count - 1);
            level.addFreshEntity(rest);
        });
    }

    private static void mergeItems(ServerLevel level, ItemEntity main) {
        for (ItemEntity other : level.getEntitiesOfClass(ItemEntity.class,
                main.getBoundingBox().inflate(RADIUS), o -> o != main && !o.isRemoved())) {
            ItemStack a = main.getItem();
            ItemStack b = other.getItem();
            if (!ItemStack.isSameItemSameComponents(a, b)) continue;
            int move = Math.min(a.getMaxStackSize() - a.getCount(), b.getCount());
            if (move <= 0) continue;
            main.setItem(a.copyWithCount(a.getCount() + move));
            if (move == b.getCount()) other.discard();
            else other.setItem(b.copyWithCount(b.getCount() - move));
        }
        ItemStack s = main.getItem();
        main.setCustomName(s.getHoverName().copy().append(" x" + s.getCount()));
        main.setCustomNameVisible(true);
    }

    private static boolean canStack(Mob m) {
        if (!(m instanceof Enemy || m instanceof Animal)) return false;
        if (!m.isAlive() || m.isBaby() || m.isLeashed() || m.isPassenger() || m.isVehicle()) return false;
        if (m.getMaxHealth() > 100) return false; // ไม่รวมบอส
        if (m instanceof OwnableEntity o && o.getOwnerReference() != null) return false; // สัตว์เลี้ยง
        // ไม่ยุ่งกับตัวที่ผู้เล่นติดป้ายชื่อเอง
        return !m.hasCustomName() || COUNT.matcher(m.getCustomName().getString()).find();
    }

    private static void mergeMobs(ServerLevel level, Mob main) {
        int count = countOf(main);
        for (Mob other : level.getEntitiesOfClass(Mob.class, main.getBoundingBox().inflate(RADIUS),
                o -> o != main && o.getType() == main.getType() && canStack(o))) {
            int add = countOf(other);
            if (count + add > MAX_MOBS) continue;
            count += add;
            other.discard();
        }
        if (count > 1) setCount(main, count);
    }

    private static int countOf(Mob m) {
        if (!m.hasCustomName()) return 1;
        Matcher match = COUNT.matcher(m.getCustomName().getString());
        return match.find() ? Integer.parseInt(match.group(1)) : 1;
    }

    private static void setCount(Mob m, int count) {
        if (count <= 1) return;
        m.setCustomName(Component.empty().append(m.getType().getDescription()).append(MARK + count));
        m.setCustomNameVisible(true);
    }
}
