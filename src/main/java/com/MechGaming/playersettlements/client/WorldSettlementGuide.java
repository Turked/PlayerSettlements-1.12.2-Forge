package com.MechGaming.playersettlements.client;

import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEndRod;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import java.util.ArrayList;
import java.util.List;

/** One stationary line of vanilla particles per key press, visible for three seconds. */
@SideOnly(Side.CLIENT)
public final class WorldSettlementGuide {
    private static final Minecraft MC = Minecraft.getMinecraft();
    private static final List<Particle> PARTICLES = new ArrayList<>();
    private static Object world;
    private static NBTTagCompound boundary;
    private static int remaining;

    public static void start(NBTTagCompound settlement) {
        clear();
        if (MC.player == null || MC.world == null || !settlement.getBoolean("placed")) return;
        if (WorldSettlement.containsSnapshot(settlement, MC.player.dimension, MC.player.getPosition())) return;
        if (settlement.getInteger("dimension") != MC.player.dimension) {
            MC.player.sendStatusMessage(new TextComponentString("World Settlement is in another dimension."), true);
            return;
        }
        Vec3d origin = MC.player.getPositionEyes(1F);
        Vec3d target = new Vec3d(settlement.getInteger("x") + 0.5, origin.y, settlement.getInteger("z") + 0.5);
        Vec3d direction = target.subtract(origin);
        double distance = direction.lengthVector();
        if (distance < 0.1) return;
        Vec3d start = origin.add(MC.player.getLook(1F).scale(1.1));
        Vec3d end = origin.add(direction.normalize().scale(Math.min(14, distance)));
        for (int i = 0; i <= 28; i++) {
            Vec3d point = start.add(end.subtract(start).scale(i / 28D));
            if (!MC.world.isBlockLoaded(new BlockPos(point))) continue;
            Particle particle = new GuideParticle(MC.world, point);
            PARTICLES.add(particle);
            MC.effectRenderer.addEffect(particle);
        }
        world = MC.world;
        boundary = settlement.copy();
        remaining = 60;
    }

    public static void clear() {
        for (Particle particle : PARTICLES) particle.setExpired();
        PARTICLES.clear();
        remaining = 0;
        boundary = null;
        world = null;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || remaining <= 0) return;
        if (MC.player == null || MC.world != world || !MC.player.isEntityAlive() || --remaining <= 0
                || WorldSettlement.containsSnapshot(boundary, MC.player.dimension, MC.player.getPosition())) clear();
    }

    private static final class GuideParticle extends ParticleEndRod {
        GuideParticle(World world, Vec3d point) {
            super(world, point.x, point.y, point.z, 0, 0, 0);
            particleGravity = 0;
            canCollide = false;
            setMaxAge(60);
        }
    }
}