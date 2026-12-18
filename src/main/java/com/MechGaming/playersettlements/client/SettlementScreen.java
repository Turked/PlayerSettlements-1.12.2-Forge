package com.MechGaming.playersettlements.client;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small vanilla GUI with server-authoritative actions; no inventory/container is opened. */
@SideOnly(Side.CLIENT)
public final class SettlementScreen extends GuiScreen {
    private enum Page { HOME, WORLD, WORLD_DISBAND_CONFIRM, SETTLEMENTS, INBOX, PROPOSE, CONFIRM, LEAVE, CONFIG, ZONES, ZONE, BLUEPRINT, WAR, WAR_OFFER, ROOM }
    private static final String[] CONFIG_KEYS = { "worldSettlement", "onlyWorldSettlement", "showFlagCount", "respawnOnlyInSettlements",
            "makeWorldSettlementWorldSpawn", "worldSettlementRequireRespawnPoints", "countWaystones", "worldSettlementSize", "worldSettlementSizeUnit", "worldSettlementMinimumPlayers", "worldSettlementFlags", "worldSettlementRequiredBlocks", "settlementRequiredBlocks", "radius", "requiredFlags", "requiredPlayers", "maxPlayers", "defaultAllowed", "protectClaims",
            "preventBuildOutsideZones", "decayOutsideZones", "advancedZoneSettings", "mobsAttackSettlement", "requireMobZone",
            "raidsWithoutRuin", "warsWithoutRuin", "spawnMinDistance", "spawnMaxDistance", "mobDestruction", "mobPlacement", "autoRepair",
            "enableNpcs", "maxNpcs", "maxBlueprintVolume", "raidWaves", "raidMobsPerWave", "raidRewardEmeralds",
            "firstSettlementDistance", "decaySeconds", "blacklist", "warGhostProtection" };
    private static final String[] CONFIG_LABELS = { "World Settlement", "Only World Settlement", "Show flag counts", "Bed respawns only inside settlements",
            "Make world settlement world spawn", "Require World respawn points", "Count Waystones", "World size", "World size unit (settlements/blocks/chunks)", "Minimum online World players", "Shared World flags", "World required blocks (IDs/counts)", "Settlement required blocks (IDs/counts)", "Settlement radius", "Flags required", "Settlemates required", "Maximum Settlemates", "Unzoned land allowed",
            "Protect member claims", "Prevent building in restricted land", "Decay in restricted land", "Advanced per-zone settings",
            "Mobs attack settlements", "Require a mob spawning zone", "Raids without ruin", "Wars without ruin", "Minimum mob spawn distance",
            "Maximum mob spawn distance", "Raid mobs may destroy blocks", "Raid mobs may place blocks", "Repair using inventory materials",
            "Enable room-based NPCs", "Maximum NPCs per settlement", "Maximum blueprint volume", "Raid waves", "Mobs per raid wave", "Raid reward emeralds",
            "Distance from first settlement (0 off)", "Restricted block decay delay (seconds)", "Restricted block blacklist (IDs)",
            "Protect opted-out members in their war claim" };
    private final ClientState state = ClientState.INSTANCE;
    private final GuiScreen parent;
    private final Page page;
    private final NBTTagCompound selected;
    private final BlockPos position;
    private final Map<Integer, Runnable> actions = new LinkedHashMap<>();
    private final Map<String, String> values = new LinkedHashMap<>();
    private final Map<String, Boolean> toggles = new LinkedHashMap<>();
    private final Map<String, GuiTextField> fields = new LinkedHashMap<>();
    private final List<String> lines = new ArrayList<>();
    private int index;
    private int left;
    private int top;
    private int rows;
    private int nextId;
    private float panelScale;
    private String status = "";
    private NBTTagCompound lastSnapshot;
    private boolean submitted;

    private SettlementScreen(GuiScreen parent, Page page, NBTTagCompound selected, BlockPos position) {
        this.parent = parent;
        this.page = page;
        this.selected = selected == null ? new NBTTagCompound() : selected.copy();
        this.position = position == null ? BlockPos.ORIGIN : position;
        if (page == Page.CONFIG) {
            NBTTagCompound config = state.config();
            for (String key : CONFIG_KEYS) {
                if (state.snapshot().getBoolean("onlyWorldSettlement")
                        && com.MechGaming.playersettlements.config.SettlementConfig.regularOnlySetting(key)) continue;
                if (isText(key)) values.put(key, config.getString(key));
                else if (isNumber(key)) values.put(key, Integer.toString(config.getInteger(key)));
                else toggles.put(key, config.hasKey(key) ? config.getBoolean(key)
                        : "countWaystones".equals(key) || "makeWorldSettlementWorldSpawn".equals(key));
            }
        } else if (page == Page.ZONE) {
            for (String key : new String[] { "allowed", "preventBuild", "decay" }) toggles.put(key, this.selected.getBoolean(key));
            values.put("blacklist", this.selected.getString("blacklist"));
        }
    }

    public static SettlementScreen home(GuiScreen parent) { return new SettlementScreen(parent, Page.HOME, null, null); }
    public static SettlementScreen home(GuiScreen parent, NBTTagCompound context) { return new SettlementScreen(parent, Page.HOME, context, null); }
    public static SettlementScreen world(GuiScreen parent) { return new SettlementScreen(parent, Page.WORLD, null, null); }
    public static SettlementScreen config(GuiScreen parent) { return new SettlementScreen(parent, Page.CONFIG, null, null); }
    public static SettlementScreen zones(GuiScreen parent) { return new SettlementScreen(parent, Page.ZONES, null, null); }
    public static SettlementScreen zone(GuiScreen parent, NBTTagCompound zone) { return new SettlementScreen(parent, Page.ZONE, zone, null); }
    public static SettlementScreen propose(BlockPos pos) { return propose(pos, false); }
    public static SettlementScreen propose(BlockPos pos, boolean world) {
        NBTTagCompound selection = new NBTTagCompound();
        selection.setBoolean("world", world);
        return new SettlementScreen(null, Page.PROPOSE, selection, pos);
    }
    public boolean isProposalScreen() { return page == Page.PROPOSE; }
    public boolean isWorldProposal() { return isProposalScreen() && selected.getBoolean("world"); }
    private boolean isWorldScreen() { return page == Page.WORLD || page == Page.WORLD_DISBAND_CONFIRM; }

    @Override
    public void initGui() {
        if (page == Page.WORLD && state.worldPending()) {
            mc.displayGuiScreen(null);
            ClientEvents.equipPlanner(0);
            return;
        }
        if (isWorldScreen() && !state.insideWorld()) {
            mc.displayGuiScreen(null);
            return;
        }
        rememberFields();
        buttonList.clear();
        actions.clear();
        fields.clear();
        lines.clear();
        nextId = 1;
        panelScale = Math.min(1F, (width - 20) / 410F);
        left = width / 2 - Math.round(205 * panelScale);
        top = 43;
        rows = Math.max(2, Math.min(7, (height - 135) / 25));
        lastSnapshot = state.snapshot();
        Keyboard.enableRepeatEvents(true);
        if (page != Page.WORLD_DISBAND_CONFIRM) button(left, height - 29, 95, "Back", () -> mc.displayGuiScreen(parent));
        switch (page) {
            case HOME: homePage(); break;
            case WORLD: worldPage(); break;
            case WORLD_DISBAND_CONFIRM: confirmWorldDisband(); break;
            case SETTLEMENTS: settlementsPage(); break;
            case INBOX: inboxPage(); break;
            case PROPOSE: proposePage(); break;
            case CONFIRM: confirmPage(); break;
            case LEAVE: leavePage(); break;
            case CONFIG: configPage(); break;
            case ZONES: zonesPage(); break;
            case ZONE: zonePage(); break;
            case BLUEPRINT: blueprintPage(); break;
            case WAR: warPage(); break;
            case WAR_OFFER: warOfferPage(); break;
            case ROOM: roomPage(); break;
            default: break;
        }
    }

    private static final class HomeAction {
        final String label;
        final Runnable run;
        HomeAction(String label, Runnable run) { this.label = label; this.run = run; }
    }

    private void homePage() {
        NBTTagCompound affiliation = selected.hasNoTags() ? state.affiliation() : ClientState.byId(state.entries(), selected.getString("id"));
        boolean established = !affiliation.hasNoTags() && !affiliation.getBoolean("proposal");
        boolean owner = established && affiliation.getBoolean("owned");
        boolean member = established && (owner || affiliation.getBoolean("member"));
        lines.add(affiliation.hasNoTags() ? "You do not belong to a settlement yet."
                : (affiliation.getBoolean("proposal") ? "Proposal: " : "Settlement: ") + affiliation.getString("name"));
        List<HomeAction> options = new ArrayList<>();
        options.add(new HomeAction("Boundaries: " + (state.boundaries ? "shown" : "hidden"), () -> {
            state.boundaries = !state.boundaries;
            initGui();
        }));
        options.add(new HomeAction("Refresh", () -> state.send("sync", "")));
        if (owner) {
            options.add(new HomeAction("Inbox (" + affiliation.getTagList("requests", 10).tagCount() + ")",
                    () -> mc.displayGuiScreen(new SettlementScreen(this, Page.INBOX, affiliation, null))));
            options.add(new HomeAction("Accepting: " + (affiliation.getBoolean("accepting") ? "yes" : "no"),
                    () -> state.send("accepting", BlockPos.ORIGIN, affiliation.getBoolean("accepting") ? 0 : 1, "", settlementPayload(affiliation))));
            options.add(new HomeAction("Disband settlement...", () -> mc.displayGuiScreen(new SettlementScreen(this, Page.CONFIRM, affiliation, null))));
        } else if (member) {
            options.add(new HomeAction("Leave settlement...", () -> mc.displayGuiScreen(new SettlementScreen(this, Page.LEAVE, affiliation, null))));
        } else if (established) {
            NBTTagCompound membership = state.affiliation();
            boolean alreadyMember = !membership.hasNoTags() && !membership.getBoolean("proposal");
            String label = alreadyMember ? "Already in another settlement" : affiliation.getBoolean("full") ? "Can't join, settlement full"
                    : affiliation.getBoolean("accepting") ? "Become Settlemate" : "Closed to membership requests";
            options.add(new HomeAction(label, () -> {
                if (!alreadyMember && !affiliation.getBoolean("full") && affiliation.getBoolean("accepting")) {
                    mc.displayGuiScreen(null);
                    ClientEvents.equipPlanner(1);
                }
            }));
        } else if (affiliation.getBoolean("proposal") && affiliation.getBoolean("owned")) {
            options.add(new HomeAction("Cancel my proposal", () -> state.send("cancel", "")));
        }
        if (member) {
            NBTTagCompound enabled = state.snapshot().getCompoundTag("featureFlags");
            if (enabled.getBoolean("autoRepair")) options.add(new HomeAction("Blueprints and repair",
                    () -> mc.displayGuiScreen(new SettlementScreen(this, Page.BLUEPRINT, affiliation, null))));
            if (enabled.getBoolean("enableNpcs")) options.add(new HomeAction("NPC rooms",
                    () -> mc.displayGuiScreen(new SettlementScreen(this, Page.ROOM, affiliation, null))));
            if (owner && enabled.getBoolean("mobsAttackSettlement")) {
                options.add(new HomeAction("Start a defense raid", () -> homeFeature("feature_raid_start", affiliation)));
                options.add(new HomeAction("Stop the current raid", () -> homeFeature("feature_raid_stop", affiliation)));
            }
            if (enabled.getBoolean("warsWithoutRuin")) options.add(new HomeAction("Wars without ruin",
                    () -> mc.displayGuiScreen(new SettlementScreen(this, Page.WAR, affiliation, null))));
        }
        options.add(new HomeAction("PlayerSettlements", () -> mc.displayGuiScreen(new SettlementScreen(this, Page.SETTLEMENTS, null, null))));
        int perPage = Math.max(2, (height - top - 89) / 24 * 2);
        if (index >= options.size()) index = 0;
        for (int i = index; i < options.size() && i < index + perPage; i++) {
            HomeAction option = options.get(i);
            int cell = i - index;
            button(left + cell % 2 * 210, top + 32 + cell / 2 * 24, 200, option.label, option.run);
        }
        pagination(options.size(), perPage);
    }

    private void homeFeature(String action, NBTTagCompound entry) {
        state.send(action, mc.player.getPosition(), 0, "", settlementPayload(entry));
        status = "Request sent.";
    }

    private void worldPage() {
        NBTTagCompound world = state.snapshot().getCompoundTag("worldSettlement");
        if (!state.snapshot().getBoolean("worldSettlementEnabled")) {
            lines.add("World Settlement is disabled.");
            return;
        }
        lines.add(world.getString("name"));
        lines.add("Center: " + world.getInteger("x") + ", " + world.getInteger("z") + " | Dimension " + world.getInteger("dimension"));
        int side = world.hasKey("sizeBlocks", 3) ? world.getInteger("sizeBlocks") : world.getInteger("radius") * 2 + 1;
        lines.add("Boundary: " + side + " x " + side + " blocks");
        if (!state.snapshot().getBoolean("onlyWorldSettlement")) lines.add("New settlements must fit within this boundary.");
        if (state.snapshot().getBoolean("showFlagCount")) lines.add("Shared World flags: " + state.snapshot().getInteger("worldFlags"));
        button(left, top + 100, 200, "Boundaries: " + (state.boundaries ? "shown" : "hidden"), () -> {
            state.boundaries = !state.boundaries;
            initGui();
        });
        button(left + 210, top + 100, 200, "Vote to disband", () ->
                mc.displayGuiScreen(new SettlementScreen(this, Page.WORLD_DISBAND_CONFIRM, world, null)));
    }

    private void confirmWorldDisband() {
        lines.add("Start a vote to disband " + selected.getString("name") + "?");
        button(left, top + 46, 200, "Yes", () -> {
            NBTTagCompound payload = new NBTTagCompound();
            payload.setLong("created", selected.getLong("created"));
            state.send("world_disband_start", BlockPos.fromLong(selected.getLong("flag")), 0, "", payload);
            mc.displayGuiScreen(null);
        });
        button(left + 210, top + 46, 200, "No", () -> mc.displayGuiScreen(parent));
    }

    private void settlementsPage() {
        List<NBTTagCompound> entries = new ArrayList<>();
        for (int i = 0; i < state.entries().tagCount(); i++) {
            NBTTagCompound entry = state.entries().getCompoundTagAt(i);
            if (mc.player != null && entry.getInteger("dimension") == mc.player.dimension) entries.add(entry);
        }
        if (entries.isEmpty()) lines.add("No settlements yet.");
        for (int i = index; i < entries.size() && i < index + rows; i++) {
            NBTTagCompound entry = entries.get(i);
            String kind = entry.getBoolean("proposal") ? "Proposed" : entry.getBoolean("full") ? "Full" : "Established";
            button(left, top + 16 + (i - index) * 25, 410, entry.getString("name") + " | " + kind, () -> {
                if (entry.getBoolean("proposal")) state.send("support", entry.getString("id"));
                else {
                    state.activeSettlementId = entry.getString("id");
                    if (entry.getBoolean("owned")) state.activeOwnedId = entry.getString("id");
                    state.send("sync", "");
                    mc.displayGuiScreen(home(parent, entry));
                }
            });
        }
        pagination(entries.size(), rows);
    }

    private void inboxPage() {
        NBTTagCompound owned = ClientState.byId(state.entries(), selected.getString("id"));
        NBTTagList requests = owned.getTagList("requests", 10);
        if (requests.tagCount() == 0) lines.add("No pending requests.");
        for (int i = index; i < requests.tagCount() && i < index + rows; i++) {
            NBTTagCompound request = requests.getCompoundTagAt(i);
            int y = top + 14 + (i - index) * 25;
            lines.add(request.getString("name"));
            button(left + 200, y, 100, "Accept", () -> state.send("accept", BlockPos.ORIGIN, 0, request.getString("id"), settlementPayload(owned)));
            button(left + 305, y, 100, "Deny", () -> state.send("deny", BlockPos.ORIGIN, 0, request.getString("id"), settlementPayload(owned)));
        }
        pagination(requests.tagCount(), rows);
    }

    private void proposePage() {
        lines.add("Settlement at " + position.getX() + ", " + position.getY() + ", " + position.getZ());
        if (!values.containsKey("name")) values.put("name", isWorldProposal() ? "World Settlement" : mc.player.getName() + "'s Settlement");
        field("name", left, top + 40, 410, 48);
        fields.get("name").setFocused(true);
        button(left + 110, top + 73, 190, "Place Settlement", () -> {
            rememberFields();
            String name = values.get("name").trim();
            if (name.isEmpty()) { status = "Enter a settlement name."; return; }
            submitted = true;
            state.send("propose", position, 0, name, selected);
            mc.displayGuiScreen(null);
        });
    }

    private void confirmPage() {
        lines.add("Disband " + selected.getString("name") + "?");
        lines.add("Its claim and membership will be removed. Buildings stay in the world.");
        button(left + 110, top + 46, 190, "Confirm disband", () -> {
            NBTTagCompound payload = settlementPayload(selected);
            payload.setBoolean("confirm", true);
            state.send("disband", BlockPos.ORIGIN, 0, selected.getString("id"), payload);
            mc.displayGuiScreen(home(null));
        });
    }

    private void leavePage() {
        lines.add("Leave " + selected.getString("name") + "?");
        lines.add("You will need a new accepted request to join again.");
        button(left + 110, top + 46, 190, "Confirm leave", () -> {
            state.send("leave", "");
            mc.displayGuiScreen(home(null));
        });
    }

    private void configPage() {
        if (!state.operator()) { lines.add("Operator permission is required; wait for server sync or ask an operator."); return; }
        boolean showWaystones = toggles.get("worldSettlementRequireRespawnPoints");
        int visible = 0;
        for (int i = 0; i < CONFIG_KEYS.length; i++) {
            String key = CONFIG_KEYS[i];
            if (!values.containsKey(key) && !toggles.containsKey(key)) continue;
            if (!showWaystones && "countWaystones".equals(key)) continue;
            int row = visible++ - index;
            if (row < 0 || row >= rows) continue;
            String label = CONFIG_LABELS[i];
            int y = top + 12 + row * 25;
            if (isNumber(key) || isText(key)) {
                lines.add(label);
                field(key, left + 280, y, 125, isText(key) ? 2048 : 8);
            } else {
                lines.add(label);
                button(left + 280, y - 1, 125, toggles.get(key) ? "Enabled" : "Disabled", () -> {
                    toggles.put(key, !toggles.get(key));
                    initGui();
                });
            }
        }
        button(left + 315, height - 29, 95, "Save & close", () -> save(false));
        pagination(visible, rows);
    }

    private void zonesPage() {
        if (!state.operator()) { lines.add("Operator permission is required."); return; }
        NBTTagList zones = state.zones();
        if (zones.tagCount() == 0) {
            lines.add("No zones. Use the developer tool to select two corners.");
            lines.add("Sneak-use the tool to open settings.");
        }
        for (int i = index; i < zones.tagCount() && i < index + rows; i++) {
            NBTTagCompound zone = zones.getCompoundTagAt(i);
            String label = zone.getString("name") + " | " + zone.getString("type") + " | " + (zone.getBoolean("allowed") ? "allowed" : "restricted");
            button(left, top + 12 + (i - index) * 25, 410, label, () -> mc.displayGuiScreen(zone(this, zone)));
        }
        pagination(zones.tagCount(), rows);
    }

    private void zonePage() {
        if (!state.operator()) { lines.add("Operator permission is required."); return; }
        lines.add(selected.getString("name") + " | " + selected.getString("type"));
        lines.add("X " + selected.getInteger("minX") + " to " + selected.getInteger("maxX")
                + " / Z " + selected.getInteger("minZ") + " to " + selected.getInteger("maxZ"));
        String[] keys = { "allowed", "preventBuild", "decay" };
        String[] labels = { "Settlement placement allowed", "Prevent outsider building", "Enable block decay" };
        for (int i = 0; i < keys.length; i++) {
            final String key = keys[i];
            button(left, top + 34 + i * 25, 410, labels[i] + ": " + (toggles.get(key) ? "yes" : "no"), () -> {
                toggles.put(key, !toggles.get(key));
                initGui();
            });
        }
        field("blacklist", left, top + 115, 410, 512);
        button(left + 315, height - 29, 95, "Save & close", () -> save(true));
        button(left + 115, height - 29, 190, "Delete zone...", () -> {
            if ("Click delete again to confirm.".equals(status)) {
                state.send("zone_delete", selected.getString("id"));
                mc.displayGuiScreen(parent);
            } else status = "Click delete again to confirm.";
        });
    }

    private void blueprintPage() {
        lines.add("Save a blueprint around your current position (radius 1-15).");
        if (!values.containsKey("blueprintRadius")) values.put("blueprintRadius", "8");
        field("blueprintRadius", left + 310, top + 31, 95, 2);
        button(left, top + 30, 200, "Save blueprint", () -> {
            rememberFields();
            try {
                int radius = Integer.parseInt(values.get("blueprintRadius"));
                if (radius < 1 || radius > 15) throw new NumberFormatException();
                state.send("feature_blueprint_save", mc.player.getPosition(), radius, "", settlementPayload(selected));
                status = "Blueprint save requested.";
            } catch (NumberFormatException exception) { status = "Use a blueprint radius between 1 and 15."; }
        });
        button(left, top + 56, 200, "Preview missing blocks", () -> {
            state.boundaries = true;
            feature("feature_blueprint_preview");
        });
        button(left + 210, top + 56, 200, "Repair from inventory", () -> feature("feature_blueprint_repair"));
        NBTTagList materials = state.features().getTagList("blueprintMaterials", 10);
        for (int i = 0; i < materials.tagCount() && i < 5; i++) {
            NBTTagCompound material = materials.getCompoundTagAt(i);
            String line = material.getString("item") + ": " + material.getInteger("count");
            lines.add(line);
        }
    }

    private void roomPage() {
        lines.add("Stand inside an enclosed room with a door, bed, and chest.");
        lines.add("Register it for an NPC definition from the server NPC file.");
        if (!values.containsKey("npc")) values.put("npc", "settler");
        field("npc", left, top + 39, 410, 64);
        button(left, top + 68, 200, "Register room here", () -> {
            rememberFields();
            state.send("feature_room_add", mc.player.getPosition(), 0, values.get("npc"), settlementPayload(selected));
            status = "Room validation requested.";
        });
        button(left + 210, top + 68, 200, "Remove room here", () -> feature("feature_room_remove"));
    }

    private void warPage() {
        button(left, top + 26, 410, "Offer a war and set terms...", () -> mc.displayGuiScreen(new SettlementScreen(this, Page.WAR_OFFER, selected, null)));
        button(left, top + 52, 200, "Accept offer", () -> feature("feature_war_accept"));
        button(left + 210, top + 52, 200, "Decline offer", () -> feature("feature_war_decline"));
        button(left, top + 78, 200, "Opt in as participant", () -> feature("feature_war_join"));
        button(left + 210, top + 78, 200, "Withdraw before start", () -> feature("feature_war_leave"));
        button(left, top + 104, 200, "Leader: ready / start", () -> feature("feature_war_start"));
        button(left + 210, top + 104, 200, "Leader: surrender", () -> {
            if ("Click surrender again to confirm.".equals(status)) feature("feature_war_surrender");
            else status = "Click surrender again to confirm.";
        });
        button(left, top + 130, 410, "Show current war status in chat", () -> feature("feature_war_status"));
        NBTTagCompound war = state.features().getCompoundTag("war");
        if (!war.hasNoTags() && status.isEmpty()) status = war.getString("status") + " vs " + war.getString("other")
                + " | " + war.getInteger("participants") + " participants | " + war.getInteger("remainingSeconds") + "s";
    }

    private void warOfferPage() {
        if (!values.containsKey("target")) values.put("target", "");
        if (!values.containsKey("minutes")) values.put("minutes", "10");
        if (!values.containsKey("lives")) values.put("lives", "3");
        if (!values.containsKey("stakeItem")) values.put("stakeItem", "minecraft:emerald");
        if (!values.containsKey("stakeMeta")) values.put("stakeMeta", "0");
        if (!values.containsKey("stakeCount")) values.put("stakeCount", "0");
        if (!toggles.containsKey("beds")) toggles.put("beds", false);
        if (!toggles.containsKey("annex")) toggles.put("annex", false);
        field("target", left, top + 12, 410, 64);
        field("minutes", left, top + 43, 200, 3);
        field("lives", left + 210, top + 43, 200, 3);
        field("stakeItem", left, top + 74, 410, 128);
        field("stakeMeta", left, top + 105, 200, 5);
        field("stakeCount", left + 210, top + 105, 200, 2);
        button(left, top + 136, 200, "Win: " + (toggles.get("beds") ? "destroy beds" : "exhaust lives"), () -> {
            toggles.put("beds", !toggles.get("beds")); initGui();
        });
        button(left + 210, top + 136, 200, "Annex loser: " + (toggles.get("annex") ? "YES" : "no"), () -> {
            toggles.put("annex", !toggles.get("annex")); initGui();
        });
        button(left + 315, height - 29, 95, "Offer war", () -> {
            rememberFields();
            try {
                int minutes = Integer.parseInt(values.get("minutes"));
                int lives = Integer.parseInt(values.get("lives"));
                int meta = Integer.parseInt(values.get("stakeMeta"));
                int count = Integer.parseInt(values.get("stakeCount"));
                if (minutes < 1 || lives < 1 || meta < 0 || count < 0 || count > 64 || values.get("target").trim().isEmpty()) throw new NumberFormatException();
                NBTTagCompound payload = settlementPayload(selected);
                payload.setString("condition", toggles.get("beds") ? "beds" : "lives");
                payload.setInteger("lives", lives);
                payload.setString("stakeItem", values.get("stakeItem").trim());
                payload.setInteger("stakeMeta", meta);
                payload.setInteger("stakeCount", count);
                payload.setBoolean("annex", toggles.get("annex"));
                state.send("feature_war_offer", mc.player.getPosition(), minutes, values.get("target").trim(), payload);
                mc.displayGuiScreen(parent);
            } catch (NumberFormatException exception) { status = "Use positive minutes/lives and a stake count of 0-64."; }
        });
    }

    private void feature(String action) {
        state.send(action, mc.player.getPosition(), 0, "", settlementPayload(selected));
        status = "Request sent. The server will report the result.";
    }

    private void save(boolean zone) {
        rememberFields();
        NBTTagCompound payload = new NBTTagCompound();
        for (Map.Entry<String, Boolean> entry : toggles.entrySet()) payload.setBoolean(entry.getKey(), entry.getValue());
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (zone || isText(entry.getKey())) payload.setString(entry.getKey(), entry.getValue());
            else {
                try {
                    int value = Integer.parseInt(entry.getValue());
                    if (value < 0) throw new NumberFormatException();
                    payload.setInteger(entry.getKey(), value);
                } catch (NumberFormatException exception) {
                    status = "Use non-negative whole numbers. Invalid field: " + entry.getKey();
                    return;
                }
            }
        }
        state.send(zone ? "zone_settings" : "config", BlockPos.ORIGIN, 0, zone ? selected.getString("id") : "", payload);
        mc.displayGuiScreen(parent);
    }

    private static boolean isNumber(String key) {
        return "radius".equals(key) || "worldSettlementSize".equals(key) || "worldSettlementFlags".equals(key) || "worldSettlementMinimumPlayers".equals(key)
                || "requiredFlags".equals(key) || "requiredPlayers".equals(key) || "maxPlayers".equals(key)
                || "spawnMinDistance".equals(key) || "spawnMaxDistance".equals(key) || "maxNpcs".equals(key)
                || "maxBlueprintVolume".equals(key) || "raidWaves".equals(key) || "raidMobsPerWave".equals(key) || "raidRewardEmeralds".equals(key)
                || "firstSettlementDistance".equals(key) || "decaySeconds".equals(key);
    }

    private static boolean isText(String key) { return "blacklist".equals(key) || "worldSettlementSizeUnit".equals(key)
            || "settlementRequiredBlocks".equals(key) || "worldSettlementRequiredBlocks".equals(key); }

    private void pagination(int total, int size) {
        if (total <= size) return;
        button(left + 115, height - 29, 90, "Previous", () -> { index = Math.max(0, index - size); initGui(); });
        button(left + 215, height - 29, 90, "Next", () -> { index = index + size < total ? index + size : 0; initGui(); });
    }

    private GuiButton button(int x, int y, int buttonWidth, String label, Runnable action) {
        int scaledWidth = Math.round(buttonWidth * panelScale);
        GuiButton button = new GuiButton(nextId++, left + Math.round((x - left) * panelScale), y, scaledWidth, 20,
                fontRenderer.trimStringToWidth(label, scaledWidth - 8));
        buttonList.add(button);
        actions.put(button.id, action);
        return button;
    }

    private static NBTTagCompound settlementPayload(NBTTagCompound entry) {
        NBTTagCompound payload = new NBTTagCompound();
        if (!entry.hasNoTags()) payload.setString("settlement", entry.getString("id"));
        return payload;
    }

    private void field(String key, int x, int y, int fieldWidth, int maxLength) {
        GuiTextField field = new GuiTextField(nextId++, fontRenderer, left + Math.round((x - left) * panelScale), y,
                Math.round(fieldWidth * panelScale), 19);
        field.setMaxStringLength(maxLength);
        field.setText(values.getOrDefault(key, ""));
        fields.put(key, field);
    }

    private void rememberFields() {
        for (Map.Entry<String, GuiTextField> entry : fields.entrySet()) values.put(entry.getKey(), entry.getValue().getText());
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        Runnable action = actions.get(button.id);
        if (action != null) action.run();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, title(), width / 2, 17, 0xF0E5BE);
        int spacing = page == Page.CONFIG || page == Page.INBOX ? 25 : 14;
        for (int i = 0; i < lines.size(); i++) {
            int lineWidth = Math.round((page == Page.CONFIG || page == Page.INBOX ? 270 : 410) * panelScale);
            int lineY = page == Page.BLUEPRINT && i > 0 ? top + 86 + (i - 1) * 14 : top + 16 + i * spacing;
            fontRenderer.drawStringWithShadow(fontRenderer.trimStringToWidth(lines.get(i).trim(), lineWidth), left + 2, lineY, 0xDDDDDD);
        }
        if (isWorldProposal()) {
            NBTTagCompound preview = PlanningPreviews.own();
            if (PlanningPreviews.showsRespawnRequirement(preview) && preview.getInteger("x") == position.getX()
                    && preview.getInteger("y") == position.getY() && preview.getInteger("z") == position.getZ()) {
                PlanningPreviews.drawRespawnIcon(mc, preview, left + 2, top + 29);
                fontRenderer.drawStringWithShadow(PlanningPreviews.respawnRequirementLabel(preview),
                        left + 2 + PlanningPreviews.RESPAWN_ICON_SPACE, top + 29, 0xDDDDDD);
                GlStateManager.enableDepth();
            }
        }
        for (GuiTextField field : fields.values()) field.drawTextBox();
        if (page == Page.ZONE) fontRenderer.drawStringWithShadow("Block blacklist: registry IDs separated by commas", left + 2, top + 138, 0xAAAAAA);
        if (page == Page.WAR) {
            NBTTagCompound war = state.features().getCompoundTag("war");
            if (!war.hasNoTags()) {
                String terms = "Win: " + war.getString("condition") + "; lives " + war.getInteger("livesA") + "/" + war.getInteger("livesB")
                        + "; " + war.getInteger("minutes") + " minutes";
                String stakes = "Annex loser: " + (war.getBoolean("annex") ? "YES" : "no") + " | Stake each: "
                        + war.getInteger("stakeCount") + " x " + war.getString("stakeItem") + ":" + war.getInteger("stakeMeta");
                fontRenderer.drawStringWithShadow(fontRenderer.trimStringToWidth(terms, Math.round(410 * panelScale)), left + 2, top - 2, 0xFFDD99);
                fontRenderer.drawStringWithShadow(fontRenderer.trimStringToWidth(stakes, Math.round(410 * panelScale)), left + 2, top + 11, 0xFFDD99);
            }
        }
        if (page == Page.WAR_OFFER) {
            formLabel("Target settlement name", 0, 0);
            formLabel("Minutes", 0, 31);
            formLabel("Lives", 210, 31);
            formLabel("Stake item registry ID (escrowed from both leaders)", 0, 62);
            formLabel("Item metadata", 0, 93);
            formLabel("Stake count (0 disables)", 210, 93);
        }
        if (!status.isEmpty()) drawCenteredString(fontRenderer, fontRenderer.trimStringToWidth(status, width - 16), width / 2,
                page == Page.WAR_OFFER ? top - 12 : height - 45, page == Page.HOME ? 0xBBBBBB : 0xEACB85);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private String title() {
        switch (page) {
            case INBOX: return "PlayerSettlements - Inbox";
            case PROPOSE: return isWorldProposal() ? "Name World Settlement" : "Name Settlement";
            case WORLD: return "World Settlement";
            case WORLD_DISBAND_CONFIRM: return "Are you sure?";
            case SETTLEMENTS: return "PlayerSettlements";
            case CONFIRM: return "PlayerSettlements - Confirm disband";
            case LEAVE: return "PlayerSettlements - Confirm leaving";
            case CONFIG: return "PlayerSettlements - Server settings";
            case ZONES: return "PlayerSettlements - Zones";
            case ZONE: return "PlayerSettlements - Zone settings";
            case BLUEPRINT: return "PlayerSettlements - Blueprints";
            case WAR: return "PlayerSettlements - Wars without ruin";
            case WAR_OFFER: return "PlayerSettlements - War offer terms";
            case ROOM: return "PlayerSettlements - NPC rooms";
            default: return "PlayerSettlements";
        }
    }

    @Override
    public void updateScreen() {
        if (isWorldScreen() && !state.insideWorld()) {
            mc.displayGuiScreen(null);
            return;
        }
        for (GuiTextField field : fields.values()) field.updateCursorCounter();
        if (lastSnapshot != state.snapshot() && (page == Page.HOME || page == Page.WORLD || page == Page.SETTLEMENTS
                || page == Page.INBOX || page == Page.ZONES || page == Page.BLUEPRINT)) initGui();
    }

    private void formLabel(String text, int x, int y) {
        fontRenderer.drawStringWithShadow(text, left + Math.round(x * panelScale), top + y, 0xAAAAAA);
    }

    @Override
    protected void keyTyped(char character, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(parent); return; }
        for (GuiTextField field : fields.values()) if (field.textboxKeyTyped(character, keyCode)) return;
        super.keyTyped(character, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        for (GuiTextField field : fields.values()) field.mouseClicked(mouseX, mouseY, mouseButton);
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if (isProposalScreen() && !submitted) state.send("cancel_draft", "");
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
