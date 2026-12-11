package com.example.client;

import java.util.Properties;

import com.example.ExampleMod;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class StackScreen extends Screen {
    private final Screen parent;
    private final Properties p = ExampleMod.readConfig();
    private boolean confirmReset;

    public StackScreen(Screen parent) {
        super(Component.literal("Stack Mod"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int left = width / 2 - 155, right = width / 2 + 5;
        toggle("enabled", "Enable Mod", width / 2 - 75, 8);
        toggle("stackItems", "Stack Items", left, 32);
        toggle("showNames", "Name Tags", right, 32);
        toggle("stackAnimals", "Stack Animals", left, 54);
        toggle("stackMonsters", "Stack Monsters", right, 54);
        field("maxItems", "Max Items", left, 80);
        field("maxMobs", "Max Mobs", right, 80);
        field("itemRadius", "Item Radius", left, 104);
        field("mobRadius", "Mob Radius", right, 104);
        field("nameDistance", "Name Distance", left, 128);
        toggle("itemNameThrough", "Item Names Thru Walls", left, 152);
        toggle("mobNameThrough", "Mob Names Thru Walls", right, 152);
        button("Per-Mob Settings...", left, 180, b -> minecraft.gui.setScreen(new MobScreen(this, p)));
        button("Reset to Defaults", right, 180, b -> {
            if (!confirmReset) {
                confirmReset = true;
                b.setMessage(Component.literal("Click again to confirm"));
                return;
            }
            confirmReset = false;
            p.clear();
            p.putAll(ExampleMod.defaults());
            rebuildWidgets();
        });
        button("Save & Back", width / 2 - 75, 204, b -> {
            ExampleMod.writeConfig(p);
            onClose();
        });
    }

    private void button(String text, int x, int y, Button.OnPress action) {
        addRenderableWidget(Button.builder(Component.literal(text), action).bounds(x, y, 150, 20).build());
    }

    private void toggle(String key, String text, int x, int y) {
        button(label(key, text), x, y, b -> {
            p.setProperty(key, String.valueOf(!Boolean.parseBoolean(p.getProperty(key))));
            b.setMessage(Component.literal(label(key, text)));
        });
    }

    private String label(String key, String text) {
        return text + ": " + (Boolean.parseBoolean(p.getProperty(key)) ? "ON" : "OFF");
    }

    private void field(String key, String text, int x, int y) {
        addRenderableWidget(new StringWidget(x, y + 5, 90, 10, Component.literal(text), font));
        EditBox box = new EditBox(font, x + 94, y, 56, 20, Component.literal(text));
        box.setMaxLength(6);
        box.setValue(p.getProperty(key));
        box.setResponder(value -> p.setProperty(key, value));
        addRenderableWidget(box);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
