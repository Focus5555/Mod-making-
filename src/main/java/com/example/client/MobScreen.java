package com.example.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;

public class MobScreen extends Screen {
    private final Screen parent;
    private final Properties p;
    private final Map<String, String> values = new TreeMap<>();
    private final List<AbstractWidget> rows = new ArrayList<>();
    private String query = "";
    private int page;

    public MobScreen(Screen parent, Properties p) {
        super(Component.literal("ตั้งค่ารายตัว"));
        this.parent = parent;
        this.p = p;
        for (String entry : p.getProperty("overrides", "").split(",")) {
            String[] kv = entry.trim().split("=");
            if (kv.length == 2) values.put(kv[0].contains(":") ? kv[0] : "minecraft:" + kv[0], kv[1]);
        }
    }

    @Override
    protected void init() {
        rows.clear();
        EditBox search = new EditBox(font, width / 2 - 110, 8, 220, 20, Component.literal("ค้นหา"));
        search.setHint(Component.literal("ค้นหาชื่อม็อบ (อังกฤษ)"));
        search.setValue(query);
        search.setResponder(text -> {
            query = text;
            page = 0;
            showRows();
        });
        addRenderableWidget(search);
        add(width / 2 - 110, height - 24, 50, "<", () -> {
            page--;
            showRows();
        });
        add(width / 2 - 55, height - 24, 110, "กลับ", this::onClose);
        add(width / 2 + 60, height - 24, 50, ">", () -> {
            page++;
            showRows();
        });
        showRows();
    }

    private Button add(int x, int y, int w, String text, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(text), b -> action.run())
                .bounds(x, y, w, 20).build());
    }

    private void showRows() {
        rows.forEach(this::removeWidget);
        rows.clear();
        List<EntityType<?>> found = new ArrayList<>();
        String q = query.toLowerCase().trim();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
            if (!DefaultAttributes.hasSupplier(type) || id.equals("minecraft:player")
                    || id.equals("minecraft:armor_stand")) continue;
            if (id.contains(q) || type.getDescription().getString().toLowerCase().contains(q)) found.add(type);
        }
        int perPage = Math.max(1, (height - 62) / 22);
        page = Math.max(0, Math.min(page, (found.size() - 1) / perPage));
        int y = 34;
        for (int i = page * perPage; i < Math.min(found.size(), (page + 1) * perPage); i++) {
            EntityType<?> type = found.get(i);
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
            rows.add(addRenderableWidget(new StringWidget(width / 2 - 110, y + 5, 110, 10,
                    type.getDescription(), font)));
            EditBox box = new EditBox(font, width / 2 + 4, y, 52, 20, type.getDescription());
            box.setMaxLength(4);
            box.setHint(Component.literal("กลาง"));
            box.setValue(values.getOrDefault(id, ""));
            box.setResponder(text -> {
                if (text.matches("\\d+")) values.put(id, text);
                else values.remove(id);
            });
            rows.add(addRenderableWidget(box));
            rows.add(add(width / 2 + 60, y, 50, "รีเซ็ต", () -> box.setValue("")));
            y += 22;
        }
    }

    @Override
    public void onClose() {
        List<String> out = new ArrayList<>();
        values.forEach((id, number) -> out.add(id + "=" + number));
        p.setProperty("overrides", String.join(",", out));
        minecraft.gui.setScreen(parent);
    }
}
