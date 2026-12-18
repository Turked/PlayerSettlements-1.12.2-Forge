package com.MechGaming.playersettlements.client.texture;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

import java.util.Arrays;
import java.util.Collections;
import java.util.function.Function;

/** JEI samples the particle sprite. Include both the pole and fabric swatches. */
public final class FlagPaletteSprite extends TextureAtlasSprite {
    private final int fabric;

    public FlagPaletteSprite(String name, int fabric) {
        super(new ResourceLocation("playersettlements", "blocks/" + name).toString());
        this.fabric = fabric;
    }

    @Override public boolean hasCustomLoader(IResourceManager manager, ResourceLocation id) { return true; }

    @Override public boolean load(IResourceManager manager, ResourceLocation id,
                                  Function<ResourceLocation, TextureAtlasSprite> sprites) {
        setIconWidth(16);
        setIconHeight(16);
        int[] pixels = new int[256];
        // JEI 4.16's color quantizer needs this split to rank Brown before Red.
        int polePixels = fabric == 0x963430 ? 192 : 144;
        Arrays.fill(pixels, 0, polePixels, 0xFF634B33);
        Arrays.fill(pixels, polePixels, pixels.length, 0xFF000000 | fabric);
        int[][] frame = new int[17][];
        frame[0] = pixels;
        setFramesTextureData(Collections.singletonList(frame));
        return false;
    }
}
