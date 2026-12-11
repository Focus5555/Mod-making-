package com.example;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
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
    // ค่าเริ่มต้น (แก้ได้ในไฟล์ config/stackmod.properties)
    private static final String DEFAULTS = String.join("\n",
            "radius=6",
            "maxItems=1000",
            "maxMobs=100",
            "nameDistance=8",
            "stackItems=true",
            "stackAnimals=true",
            "stackMonsters=false",
            "# ex: mobs=minecraft:cow,minecraft:zombie (empty = use the two settings above)",
            "mobs=",
            "");
    private static double radius = 6, nameDistance = 8;
    private static int maxItems = 1000, maxMobs = 100;
    private static boolean stackItems = true, stackAnimals = true, stackMonsters = false;
    private static List<String> mobList = List.of();
    private long configTime = -1;
    // ส่วนที่เกิน 64 เก็บไว้ในป้ายชื่อ "+จำนวน"
    private static final Pattern EXTRA = Pattern.compile(" \\+(\\d+)$");
    private final Map<ItemEntity, ItemStack> tracked = new HashMap<>();

    private static final Pattern COUNT = Pattern.compile("(?:^▶ x| ✦x)(\\d+)");
    private int ticks;

    @Override
    public void onInitialize() {
        loadConfig();
        ServerEntityEvents.ENTITY_LOAD.register((e, level) -> {
            if (e instanceof ItemEntity item) tracked.put(item, item.getItem().copyWithCount(1));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> refill());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++ticks % 10 != 0) return; // ทุกครึ่งวินาที
            loadConfig(); // แก้ไฟล์แล้วมีผลเลย
            for (ServerLevel level : server.getAllLevels()) {
                List<Entity> all = new ArrayList<>();
                level.getAllEntities().forEach(all::add);
                // ของใหม่สุดมาก่อน ของเก่าจะถูกดูดมาหา
                all.sort(Comparator.comparingInt((Entity e) -> e.tickCount));
                for (Entity e : all) {
                    if (e.isRemoved()) continue;
                    if (e instanceof ItemEntity item) {
                        if (stackItems) mergeItems(level, item);
                    } else if (e instanceof Mob mob) {
                        if (canStack(mob)) mergeMobs(level, mob);
                        if (countOf(mob) > 1) showName(level, mob);
                    }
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

    private void loadConfig() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("stackmod.properties");
        try {
            if (Files.notExists(file)) Files.writeString(file, DEFAULTS);
            long time = Files.getLastModifiedTime(file).toMillis();
            if (time == configTime) return;
            configTime = time;
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(file)) {
                p.load(r);
            }
            radius = Double.parseDouble(p.getProperty("radius", "6").trim());
            nameDistance = Double.parseDouble(p.getProperty("nameDistance", "8").trim());
            maxItems = Integer.parseInt(p.getProperty("maxItems", "1000").trim());
            maxMobs = Integer.parseInt(p.getProperty("maxMobs", "100").trim());
            stackItems = Boolean.parseBoolean(p.getProperty("stackItems", "true").trim());
            stackAnimals = Boolean.parseBoolean(p.getProperty("stackAnimals", "true").trim());
            stackMonsters = Boolean.parseBoolean(p.getProperty("stackMonsters", "false").trim());
            mobList = List.of(p.getProperty("mobs", "").replace(" ", "").split(","))
                    .stream().filter(x -> !x.isEmpty()).toList();
        } catch (IOException | NumberFormatException e) {
            System.out.println("[stackmod] config error: " + e.getMessage());
        }
    }

    private static void showName(ServerLevel level, Entity e) {
        e.setCustomNameVisible(level.getNearestPlayer(e, nameDistance) != null);
    }

    private static void mergeItems(ServerLevel level, ItemEntity main) {
        for (ItemEntity other : level.getEntitiesOfClass(ItemEntity.class,
                main.getBoundingBox().inflate(radius), o -> o != main && !o.isRemoved())) {
            ItemStack a = main.getItem();
            ItemStack b = other.getItem();
            if (!ItemStack.isSameItemSameComponents(a, b)) continue;
            // ของที่สแต็กไม่ได้ เช่น ดาบ จะไม่ถูกรวม
            if (a.getMaxStackSize() <= 1) continue;
            int mainTotal = a.getCount() + extraOf(main);
            int otherTotal = b.getCount() + extraOf(other);
            int move = Math.min(maxItems - mainTotal, otherTotal);
            if (move <= 0) continue;
            setPile(main, a, mainTotal + move);
            if (move == otherTotal) {
                other.setCustomName(null); // กันของงอก
                other.discard();
            } else {
                setPile(other, b, otherTotal - move);
            }
        }
        setPile(main, main.getItem(), main.getItem().getCount() + extraOf(main));
        showName(level, main);
    }

    private static int extraOf(ItemEntity item) {
        if (!item.hasCustomName()) return 0;
        String saved = item.getCustomName().getStyle().getInsertion();
        if (saved != null) return Integer.parseInt(saved);
        Matcher match = EXTRA.matcher(item.getCustomName().getString());
        return match.find() ? Integer.parseInt(match.group(1)) : 0;
    }

    private static void setPile(ItemEntity item, ItemStack kind, int total) {
        int real = Math.min(total, kind.getMaxStackSize());
        ItemStack stack = kind.copyWithCount(real);
        if (item.getItem().getCount() != real) item.setItem(stack);
        int extra = total - real;
        item.setCustomName(label(total, stack.getHoverName(), extra));
    }

    // รูปแบบป้าย: ▶ x128 oak planks (เหลืองตามด้วยขาว)
    private static Component label(int count, Component name, int extra) {
        return Component.literal("▶ x" + count + " ")
                .withStyle(style -> style.withColor(0xFFFF55).withInsertion(String.valueOf(extra)))
                .append(Component.literal(name.getString().toLowerCase()).withColor(0xFFFFFF));
    }

    // เติมกองเมื่อถูกเก็บไปบางส่วนหรือหมด
    private void refill() {
        for (ItemEntity item : new ArrayList<>(tracked.keySet())) {
            ItemStack kind = tracked.get(item);
            int extra = extraOf(item);
            if (item.isRemoved()) {
                tracked.remove(item);
                if (extra > 0 && item.getRemovalReason() == Entity.RemovalReason.DISCARDED
                        && item.level() instanceof ServerLevel level) {
                    int real = Math.min(extra, kind.getMaxStackSize());
                    ItemEntity next = new ItemEntity(level, item.getX(), item.getY(), item.getZ(),
                            kind.copyWithCount(real));
                    next.setDefaultPickUpDelay();
                    setPile(next, kind, extra);
                    level.addFreshEntity(next);
                }
            } else if (!item.getItem().isEmpty()) {
                tracked.put(item, item.getItem().copyWithCount(1));
                if (extra > 0 && item.getItem().getCount() < item.getItem().getMaxStackSize()) {
                    setPile(item, item.getItem(), item.getItem().getCount() + extra);
                }
            }
        }
    }

    private static boolean canStack(Mob m) {
        if (!mobList.isEmpty()) {
            if (!mobList.contains(BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).toString())) return false;
        } else if (!((stackMonsters && m instanceof Enemy) || (stackAnimals && m instanceof Animal))) {
            return false;
        }
        if (!m.isAlive() || m.isBaby() || m.isLeashed() || m.isPassenger() || m.isVehicle()) return false;
        if (m.getMaxHealth() > 100) return false; // ไม่รวมบอส
        if (m instanceof OwnableEntity o && o.getOwnerReference() != null) return false; // สัตว์เลี้ยง
        // ไม่ยุ่งกับตัวที่ผู้เล่นติดป้ายชื่อเอง
        return !m.hasCustomName() || COUNT.matcher(m.getCustomName().getString()).find();
    }

    private static void mergeMobs(ServerLevel level, Mob main) {
        int count = countOf(main);
        for (Mob other : level.getEntitiesOfClass(Mob.class, main.getBoundingBox().inflate(radius),
                o -> o != main && o.getType() == main.getType() && canStack(o))) {
            int add = countOf(other);
            if (count + add > maxMobs) continue;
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
        m.setCustomName(label(count, m.getType().getDescription(), 0));
    }
}
