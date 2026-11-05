package com.MechGaming.playersettlements.verification;

import com.MechGaming.playersettlements.network.PlannerAppearance;
import com.MechGaming.playersettlements.network.PlannerSelection;
import com.MechGaming.playersettlements.network.PlanningPreviewMessage;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.UUID;

/** Actual wire-codec checks, without loading any client rendering classes. */
public final class PlannerAppearanceVerification {
    private static int checks;

    public static void run() {
        UUID player = UUID.randomUUID();
        for (int selection = PlannerSelection.NONE; selection <= PlannerSelection.HAND; selection++) {
            ByteBuf bytes = Unpooled.buffer();
            try {
                new PlannerSelection(selection).toBytes(bytes);
                PlannerSelection request = new PlannerSelection();
                request.fromBytes(bytes);
                check(request.selection() == selection, "Planner selection round trip");
            } finally { bytes.release(); }
            bytes = Unpooled.buffer();
            try {
                new PlannerAppearance(player, -1, selection).toBytes(bytes);
                PlannerAppearance appearance = new PlannerAppearance();
                appearance.fromBytes(bytes);
                check(appearance.player().equals(player) && appearance.dimension() == -1
                        && appearance.selection() == selection, "Player identity, dimension and appearance round trip");
            } finally { bytes.release(); }
        }
        ByteBuf colored = Unpooled.buffer();
        try {
            new PlannerAppearance(player, 0, PlannerSelection.FLAG, true).toBytes(colored);
            PlannerAppearance decoded = new PlannerAppearance(); decoded.fromBytes(colored);
            check(decoded.world() && decoded.selection() == PlannerSelection.FLAG, "World flag color survives tracking synchronization");
        } finally { colored.release(); }
        NBTTagList previews = new NBTTagList();
        NBTTagCompound row = new NBTTagCompound(); row.setString("id", player.toString()); row.setInteger("radius", 123); row.setBoolean("world", true); previews.appendTag(row);
        ByteBuf previewBytes = Unpooled.buffer();
        try {
            new PlanningPreviewMessage(previews).toBytes(previewBytes);
            PlanningPreviewMessage decoded = new PlanningPreviewMessage(); decoded.fromBytes(previewBytes);
            check(decoded.previews().equals(previews), "Live moving proposal snapshot round trip");
        } finally { previewBytes.release(); }
        rejects(new byte[] {3}, true);
        rejects(new byte[] {-1}, true);
        rejects(new byte[0], true);
        rejects(new byte[2], true);
        rejects(new byte[20], false);
        rejects(new byte[23], false);
        byte[] invalid = new byte[22]; invalid[20] = 3;
        rejects(invalid, false);
        invalid = new byte[22]; invalid[20] = PlannerSelection.FLAG; invalid[21] = 2; rejects(invalid, false);
        invalid = new byte[22]; invalid[20] = PlannerSelection.HAND; invalid[21] = 1; rejects(invalid, false);
        System.out.println("Passed " + checks + " planner appearance packet checks.");
    }

    private static void rejects(byte[] payload, boolean request) {
        ByteBuf bytes = Unpooled.wrappedBuffer(payload);
        boolean rejected = false;
        try {
            if (request) new PlannerSelection().fromBytes(bytes);
            else new PlannerAppearance().fromBytes(bytes);
        } catch (IllegalArgumentException expected) { rejected = true; }
        finally { bytes.release(); }
        check(rejected, "Invalid planner packet rejected");
    }

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}
