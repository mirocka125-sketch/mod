package com.blockshow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

public class Client {
    static final ResourceLocation SKIN = BlockShow.id("textures/entity/host.png");
    static final int GOLD = 0xFFFFC928, PANEL = 0xE0101018, WHITE = 0xFFFFFFFF, GREEN = 0xFF55E675;
    static Net.State state;
    static String line = "";
    static long lineUntil;

    static void receive(Net.State s) {
        state = s;
        if (!s.line().isEmpty()) {
            line = s.line();
            lineUntil = System.currentTimeMillis() + 7000;
        }
        if (s.menu()) Minecraft.getInstance().setScreen(new Menu());
    }

    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + 2, y + h, GOLD);
    }

    static void hud(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (state == null || mc.options.hideGui) return;
        Font f = mc.font;
        panel(g, width - 126, 6, 120, 28);
        g.drawString(f, "Деньги", width - 118, 10, 0xFFAAAAAA);
        g.drawString(f, String.format("$%,d", state.money()), width - 118, 21, GREEN);

        if (state.active() >= 0) {
            Challenge c = Challenge.values()[state.active()];
            panel(g, width - 166, 40, 160, 42);
            g.drawString(f, c.title, width - 158, 45, GOLD);
            String status = c.timed ? "Осталось " + time(c.goal - state.progress())
                    : state.progress() + " / " + c.goal;
            g.drawString(f, status, width - 158, 57, WHITE);
            int bar = (int) (144 * Math.min(1F, state.progress() / (float) c.goal));
            g.fill(width - 158, 71, width - 14, 76, 0xFF444455);
            g.fill(width - 158, 71, width - 158 + bar, 76, GREEN);
        }

        if (System.currentTimeMillis() < lineUntil) {
            var rows = f.split(Component.literal(line), 190);
            int h = Math.max(40, 22 + rows.size() * 10);
            int y = height - 60 - h;
            panel(g, 8, y, 238, h);
            // лицо ведущего из текстуры
            g.blit(SKIN, 16, y + 6, 28, 28, 8, 8, 8, 8, 64, 64);
            g.drawString(f, "МИСТЕР ДЖЕКПОТ", 50, y + 6, GOLD);
            for (int i = 0; i < rows.size(); i++) g.drawString(f, rows.get(i), 50, y + 18 + i * 10, WHITE);
        }
    }

    static String time(int ticks) {
        int s = Math.max(0, ticks / 20);
        return String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
    }

    static class Menu extends Screen {
        Menu() { super(Component.literal("Шоу Мистера Джекпота")); }

        @Override
        protected void init() {
            Challenge[] all = Challenge.values();
            for (int i = 0; i < all.length; i++) {
                int index = i;
                boolean done = (state.done() & (1 << i)) != 0;
                Button b = Button.builder(Component.literal((done ? "✔ " : "") + all[i].title + "  $" + all[i].reward), btn -> {
                    Net.choose(index);
                    onClose();
                }).bounds(width / 2 - 154 + (i % 2) * 156, 50 + (i / 2) * 26, 152, 20)
                        .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(all[i].text)))
                        .build();
                b.active = state.active() < 0;
                addRenderableWidget(b);
            }
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            renderBackground(g);
            panel(g, width / 2 - 162, 20, 324, 140);
            g.drawCenteredString(font, title, width / 2, 30, GOLD);
            super.render(g, mouseX, mouseY, partial);
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }

    /** Большая голова, как у мультяшного ведущего. */
    static class BigHead extends HumanoidModel<HostEntity> {
        BigHead(ModelPart root) { super(root); }

        @Override
        public void setupAnim(HostEntity e, float a, float b, float c, float d, float pitch) {
            super.setupAnim(e, a, b, c, d, pitch);
            for (ModelPart p : new ModelPart[]{head, hat}) {
                p.xScale = p.yScale = p.zScale = 1.45F;
            }
        }
    }

    @Mod.EventBusSubscriber(modid = BlockShow.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Setup {
        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(BlockShow.HOST.get(), ctx ->
                    new HumanoidMobRenderer<HostEntity, BigHead>(ctx, new BigHead(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5F) {
                        @Override
                        public ResourceLocation getTextureLocation(HostEntity entity) { return SKIN; }
                    });
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("show_hud", (gui, g, partial, w, h) -> hud(g, w, h));
        }
    }

    @Mod.EventBusSubscriber(modid = BlockShow.ID, value = Dist.CLIENT)
    public static class Logout {
        @SubscribeEvent
        public static void out(ClientPlayerNetworkEvent.LoggingOut e) {
            state = null;
            lineUntil = 0;
        }
    }
}
