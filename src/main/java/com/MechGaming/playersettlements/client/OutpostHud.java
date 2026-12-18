package com.MechGaming.playersettlements.client;

import com.MechGaming.playersettlements.PlayerSettlements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.toasts.IToast;
import net.minecraft.client.gui.toasts.SystemToast;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.Loader;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Locale;

final class OutpostHud {
    private static final ResourceLocation CLOCK = new ResourceLocation(PlayerSettlements.MODID,
            "textures/gui/outpost_clock.png");
    private static final int BLUE = 0x5555FF;
    private static final int ICON = 10;
    private static final int GAP = 3;
    private static final int MARGIN = 4;
    private static float positionX = 1, positionY = 0, scale = 1;
    private static long preferencesChanged = Long.MIN_VALUE;
    private static long nextPreferencesCheck;
    private static ResourceLocation blueClock;

    private OutpostHud() {}

    static void draw(Minecraft mc, ScaledResolution screen, long millis, long duration) {
        if (millis <= 0 || !mc.player.isEntityAlive() || mc.gameSettings.showDebugInfo) return;
        boolean noSolo = Loader.isModLoaded("nosoloplay");
        if (noSolo) loadNoSoloPreferences(mc);
        int width = (int) Math.ceil((ICON + GAP + mc.fontRenderer.getStringWidth("00:00:00") + 1) * scale);
        int height = (int) Math.ceil((Math.max(ICON, mc.fontRenderer.FONT_HEIGHT) + 1) * scale);
        int x = MARGIN + Math.round(Math.max(0, screen.getScaledWidth() - 2 * MARGIN - width) * positionX);
        int y = MARGIN + Math.round(Math.max(0, screen.getScaledHeight() - 2 * MARGIN - height) * positionY);
        if (positionX == 1 && positionY == 0 && hasToast(mc)) x = Math.max(MARGIN, x - 160);
        if (noSolo) {
            int below = y + height + 2;
            y = below + height <= screen.getScaledHeight() ? below : Math.max(MARGIN, y - height - 2);
        }
        long seconds = 1 + (millis - 1) / 1000;
        String label = String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        int frame = duration <= 0 ? 0 :
                (int) Math.round((1 - MathHelper.clamp(millis / (double) duration, 0, 1)) * 8) & 7;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(scale, scale, 1);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(clock(mc));
        Gui.drawScaledCustomSizeModalRect(0, 0, frame * 16, 0, 16, 16, ICON, ICON, 128, 16);
        mc.fontRenderer.drawStringWithShadow(label, ICON + GAP, (ICON - mc.fontRenderer.FONT_HEIGHT) / 2, BLUE);
        GlStateManager.popMatrix();
        GlStateManager.color(1, 1, 1, 1);
    }

    private static ResourceLocation clock(Minecraft mc) {
        if (blueClock != null) return blueClock;
        try (IResource resource = mc.getResourceManager().getResource(CLOCK)) {
            BufferedImage sprite = TextureUtil.readBufferedImage(resource.getInputStream());
            for (int y = 0; y < sprite.getHeight(); y++) {
                for (int x = 0; x < sprite.getWidth(); x++) {
                    int pixel = sprite.getRGB(x, y);
                    if ((pixel >>> 24) != 0 && (pixel & 0xFFFFFF) == 0)
                        sprite.setRGB(x, y, (pixel & 0xFF000000) | BLUE);
                }
            }
            blueClock = mc.getTextureManager().getDynamicTextureLocation("playersettlements_outpost_clock",
                    new DynamicTexture(sprite));
        } catch (IOException e) {
            PlayerSettlements.LOGGER.warn("Could not recolor the Outpost timer asset", e);
            blueClock = CLOCK;
        }
        return blueClock;
    }

    private static void loadNoSoloPreferences(Minecraft mc) {
        long now = System.nanoTime();
        if (nextPreferencesCheck != 0 && now - nextPreferencesCheck < 0) return;
        nextPreferencesCheck = now + 1_000_000_000L;
        File file = new File(mc.mcDataDir, "config/nosoloplay-client.cfg");
        long modified = file.lastModified();
        if (!file.isFile() || modified == preferencesChanged) return;
        preferencesChanged = modified;
        Configuration preferences = new Configuration(file);
        positionX = number(preferences, "x", 1, 0, 1);
        positionY = number(preferences, "y", 0, 0, 1);
        scale = number(preferences, "scale", 1, 0.75F, 2.5F);
    }

    private static float number(Configuration preferences, String key, float fallback, float min, float max) {
        float value = (float) preferences.get("hud", key, (double) fallback).getDouble(fallback);
        return Float.isFinite(value) ? MathHelper.clamp(value, min, max) : fallback;
    }

    private static boolean hasToast(Minecraft mc) {
        if (mc.getToastGui().getToast(IToast.class, IToast.NO_TOKEN) != null) return true;
        for (SystemToast.Type type : SystemToast.Type.values())
            if (mc.getToastGui().getToast(SystemToast.class, type) != null) return true;
        return false;
    }
}
