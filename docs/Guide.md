# PlayerSettlements setup and feature guide

A Minecraft **1.12.2** Forge mod by **MechGaming**, targeting **RLCraft 2.9.3** and Forge **14.23.5.2860 or later**. Development uses Forge 2864 and Java 8. Install the same PlayerSettlements jar on server and clients.

## Build and DataGen

Install a **Java 8 JDK**. In IntelliJ, set both the Project SDK and Gradle JVM to Java 8. From the project folder in PowerShell, set `JAVA_HOME` to that JDK for the terminal session and use the included wrapper:

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk8'
.\gradlew.bat build
.\gradlew.bat runData
.\gradlew.bat genIntellijRuns
```

The build creates `build/libs/PlayerSettlements-1.0.3.jar`, regenerates resources, and runs the automated verification tasks. `runData` is an alias for `generateResources` and runs DataGen by itself. After `genIntellijRuns` completes, use the generated `runClient` configuration in IntelliJ.

Minecraft 1.12.2 predates the modern Forge DataGenerator API and native item/block tags. `src/datagen/java/com/MechGaming/playersettlements/datagen/PlayerSettlementsDataGenerator.java` is the Java 8 DataGen entry point. It generates metadata, the flag recipe, item/model references, blockstates, `en_us.lang`, and a default NPC definition into `src/generated/resources`. Do not edit generated files. Edit the generator or provide an intentional override under `src/main/resources` instead. No unused tag files are generated.

The flag uses MechGaming's Blockbench export in `src/datagen/resources/models/flag.json`. DataGen preserves its elements, UVs and supported display transforms, resolves the pole to vanilla `minecraft:blocks/log_oak`, and resolves the fabric to the supplied PNG under `src/main/resources/assets/playersettlements/textures/blocks`. It removes the export's self-referencing parent and the unsupported `on_shelf` display context for Minecraft 1.12.2. A client sprite loader prepares the rectangular fabric at a power-of-two size in memory for Minecraft's mipmaps; the PNG file and normalized UVs stay unchanged. Replace the artist export and run `runData` when updating the model.

The developer tool still references Minecraft's blaze rod sprite. The `playersettlements:settler` entity extends the vanilla villager and uses its existing renderer and artwork, with definition-controlled trades. Finished runtime art belongs in `src/main/resources/assets/playersettlements`; editable artwork stays outside the project.

## Start a settlement

1. Every player starts with one saved regular flag allowance in the planner. The server has a separate saved World flag allowance, shared by everyone and defaulting to one. Craft extra regular Settlement Flags using four wool and two sticks, or obtain them from the PlayerSettlements creative tab.
2. Outside an established settlement, press **K** (**PlayerSettlements**) to equip the virtual flag planner. It never swaps or deletes real inventory items.
3. Hold the flag to propose an area. Its center follows the solid block you look at, or your feet when no valid block is targeted. World-only mode has a single flag slot; nearby players see the proposed zone automatically and only need to stand inside it. When regular settlements are enabled, players with the hand equipped see live proposals in gold.
4. The default normal-settlement requirement is one flag and one Settlemate. Pack administrators can raise both requirements. Other players look at or stand inside the proposal, select virtual slot **2**, and right-click to support it. They must keep the hand equipped and remain eligible until placement.
5. Right-click the flag when all requirements are met. The server validates the request before opening the naming window, then rechecks when you choose **Place Settlement**. Rejected placement stays out of the naming window, uses red action-bar text and Minecraft's villager rejection sound, and consumes no flags. World placement spends one server-wide World flag. Regular settlement placement uses that player's starter allowance before inventory flags.

Ordinary proposals move with the held flag and disappear when it is released. Naming freezes the center for up to two minutes; cancelling, changing dimensions, losing eligibility, or a changed World Settlement invalidates the prepared request. Operator-created persistent proposals retain their configured expiry. Claim areas are dimension-specific squares extending through the full world height. Existing claims keep their radius when the default radius is changed.

`worldSettlement` is enabled by default. Until the shared World Settlement is placed, everyone's flag is the green **World Settlement** flag and ordinary settlement creation is blocked. `worldSettlementSize=20` with `worldSettlementSizeUnit=settlements` means 20 regular settlement areas: a 291 × 291 block square with regular radius 32. Units `blocks` and `chunks` set the exact square side (one chunk is 16 blocks). Player count does not affect size. `worldSettlementMinimumPlayers=9` requires at least nine online nonspectators before founding; every online nonspectator must also be physically inside the proposed square in the same dimension. The saved boundary does not resize from later logins or file edits. World founding does not assign normal settlement membership. A world configured to one regular settlement area can share its protected green anchor with an ordinary claim.

Operators can change the current saved boundary and future founding settings with `/playersettlements world_settlement size <integer> <settlements|blocks|chunks>`. `/playersettlements world_settlement size 500 blocks` gives exactly **500 × 500 blocks**; `/playersettlements world_settlement 500 blocks` is also accepted. Values use vanilla bounded integer parsing: 1–1024 settlement areas, 1–8225 blocks, or 1–514 chunks. Resizing keeps the flag at its center, persists across restart and updates clients immediately. It rejects world/build-border violations and newly excluding any currently enclosed ordinary claim. Existing legacy claims already outside the World boundary do not block a resize. Changing size while naming requires a new proposal.

Use `playersettlements world_settlement minimum_players <count>` in the server console to set and save the minimum immediately. Use `playersettlements world_settlement delete` to disband immediately and return one flag to the shared allowance. Operators can run the same commands in chat with a leading `/`. If the World flag also anchors a regular settlement, it turns back into a regular flag. Disbanding clears the World boundary and any open vote.

`worldSettlementFlags` defaults to **1** for the entire server. Any player can spend that shared flag, even if they have no regular flags. World founding does not consume their regular starter allowance or crafted flags. When regular settlements are enabled, that player can additionally place their own regular flag. Shared usage is saved across restarts and is not duplicated per player. Increasing the configured allowance preserves already spent flags; zero blocks World founding. A legacy placed World Settlement counts as one shared flag already spent; personal flags spent by older mod versions are not automatically refunded because those saves do not record the World founder.

When regular settlements are enabled, ordinary flags return to red after World founding and every new settlement must fit completely inside the shared boundary. Build-zone, overlap, flag and normal supporter requirements still apply. Setting `worldSettlement=false` disables this prerequisite and enclosure rule while preserving saved data. Existing player settlements are retained when enabling the mode on an older save.

`onlyWorldSettlement=true` is also the default. In this mode only the shared World Settlement can be founded; regular creation commands, player proposals and saved proposal finalization are disabled. The raised-hand slot is absent: World founding checks everyone's physical presence in the zone, with no hand selection or support click. Existing claims and memberships are retained. Set this option to false to enable regular settlements inside the World boundary. If `worldSettlement=false`, the World-only option is ignored and normal founding rules return.

With regular settlements enabled, press **K** inside an established player settlement to open its menu, including when the planner was equipped. Owners can manage membership requests, open/close recruitment and confirm disbanding. Visitors can choose **Become Settlemate** to equip the raised hand, then right-click while looking at or standing inside an accepting settlement. Outside an established player settlement, **K** toggles the planner, including inside the World Settlement boundary. Before World founding, crouch + K equips the flag immediately, with no introductory menu. After founding it opens World settings only while inside the World boundary; outside it shows the guide. The dedicated binding defaults to Shift + K and is rebindable; Ctrl + K is also accepted. When World Settlement is disabled, the shortcut falls back to the normal PlayerSettlements action.

After World founding, **K** in World-only mode opens settings while inside the boundary. Right-clicking the World flag also opens settings. Outside, K emits a single stationary line of vanilla particles toward the flag, lasting three seconds. Pressing K again replaces the previous line. Entering the World Settlement, death or changing worlds clears it early. Another dimension gives a message.

Right-click the World flag and choose **Vote to disband**, then confirm to open the vote. Every online nonspectator receives a chat ballot with the settlement name and flag coordinates, plus a green **[Yes]** and red **[No]**. Each player can vote once. A vote lasts five minutes or until it reaches the founding minimum in effect when it opened. A successful vote disbands the World Settlement and returns the shared flag.

The main settlement menu directly shows enabled blueprints/repair, NPC rooms, raids and war buttons. Operator server settings and zone editing remain in administrator tools and commands. **Refresh** requests the latest server snapshot; it does not change settings.

`showFlagCount=false` hides flag counts by default. Enable it in the core config or operator settings to show available/required flags above the planner and the shared count in the World menu. Player-presence counts remain visible independently.

Settlement vision activates whenever the planner is equipped. With the flag selected, nearby loaded ground is green where a settlement can be proposed and red where placement is restricted or would overlap an existing claim or proposal. With the raised hand selected, established settlements are gray, full settlements red, and proposals gold. The overlay follows terrain surfaces. **J** toggles vision independently; blueprint previews retain their cyan missing-block wireframes. Other players see the selected virtual tool in your hand without changing your actual inventory.

After World founding in World-only mode, **Boundaries: shown** (or J) colors loaded ground inside the World boundary green and ground outside red. **Hidden** removes that overlay. This is a map of the placed bounds, independent of flag placement eligibility, and uses exact even-sized edges.

The **PlayerSettlements** and boundary keys are rebindable under Controls → PlayerSettlements. K/J may conflict with RLCraft bindings: assign a unique key in your profile as needed. F keeps its vanilla offhand action. K, Q, Escape, inventory/chat keys, death, world/dimension changes and inventory changes exit planner mode. The planner hides requested vanilla HUD elements; it leaves other mods' custom HUDs alone.

## Required blocks

Core config has two independent string arrays:

```text
S:settlementRequiredBlocks <
>
S:worldSettlementRequiredBlocks <
    minecraft:bed
>
```

Regular settlements require no blocks by default; World founding requires one complete placed bed inside its proposed boundary. Entries accept a block registry ID or a quantity such as `minecraft:chest=2`. Repeating an ID adds its quantities. Installed mod block IDs work too; an unknown ID prevents founding with a clear error.

The World planner and naming screen show **Beds in zone current/required**. The current count covers complete vanilla beds in loaded chunks within the proposed bounds.

In the `respawn` config section, `worldSettlementRequireRespawnPoints` defaults to `false`, so the bed target comes from `worldSettlementRequiredBlocks`. Enable it to use the World player target for beds too. A minimum of nine players requires nine beds, and twelve online nonspectators raise the target to twelve. Other required blocks still apply.

With the respawn point requirement enabled, `countWaystones=true` allows one complete placed Waystone inside the proposed boundary to satisfy the entire bed requirement. The planner and naming screen then show the Waystone icon and **Waystones in zone current/1**. If Waystones is absent or `countWaystones=false`, complete beds satisfy the requirement.

Blocks must already be placed within the proposed area, in its dimension; inventory items do not count and nothing is consumed. Both matching halves of a bed must be inside and loaded, and together count as one bed. Requirements apply before naming and again at final placement, including operator-created regular settlements and saved proposal finalization. Removing a required block during naming prevents placement. Existing established settlements are not removed when their required blocks are later broken.

Checks use loaded chunks only. Keep required blocks near the proposed flag or load the part of the area containing them. Larger custom checks display a checking message and continue over bounded server ticks. Founding rechecks player, flag, area and configuration eligibility before resuming. A changed proposal cancels the pending request. Empty arrays disable the configured block requirements. Each list supports up to 64 entries and 4096 of each block.


## Administration and zones

Operators with permission level 2 can use `/give @p playersettlements:dev_tool`. Right-click two loaded corners to create a rectangular zone. Left-click cycles build/spawn zones; sneaking cycles allow/restrict. Right-click air opens the current zone settings, and sneak-right-click opens live mod settings. The command alternatives are available through `/playersettlements help`.

Later zones override earlier zones in overlapping columns. Build-zone rules can allow/restrict settlement founding, prevent building, blacklist registry-named blocks, or decay **newly placed** blocks after a delay. Existing terrain is not scanned for decay. Advanced settings allow per-zone rules. Spawn zones apply through standard Forge spawn hooks; other mods retain their own spawning and AI rules.

All PlayerSettlements configuration lives under `config/playersettlements/`, with a short explanation above each setting. `playersettlements.cfg` contains World/regular settlement rules, zones, limits and bed respawn rules. `PlayerSettlements-optional-features.cfg` contains blueprint, NPC, raid and war enables and their related settings, including raid entity IDs and automatic raid timing. Changes made through the operator GUI are applied on the server and saved immediately; file edits need a restart. Changes to claim radius affect new settlements. `maxPlayers` limits regular Settlemates (64 by default).

Old mixed-config values migrate per property. Values already set in the new optional file take precedence. The old main file is backed up before optional categories are removed, and the retired `playersettlements-features.cfg` is archived inside the same folder. NPC definitions stay under `npcs/`.

`respawnOnlyInSettlements=true` is the default. While World Settlement is enabled, bed respawn points must lie inside its placed boundary; before it is placed no bed point qualifies. With World Settlement disabled, beds must be inside an established regular settlement. Sleeping outside still follows normal night-skipping rules, but cannot store a bed respawn point. Invalid old bed points are cleared before death respawn. Comforts sleeping bags/hammocks retain their existing no-respawn behavior.

**Make world settlement world spawn** (`makeWorldSettlementWorldSpawn` under `respawn`) defaults to `true`. An Overworld World Settlement moves world spawn to its flag and limits the starting area for new players and the fallback area for players without a valid personal spawn. Resizing updates that area. Valid personal spawn points, including beds and Waystones, still take precedence. Disbanding the settlement or turning the option off restores the world's previous spawn and radius.

Use `playersettlements world_settlement require_respawn_points <true|false>` in the server console, or add a leading slash in operator chat, to change the World founding requirement immediately. Changes through `world_settlement minimum_players` also update the bed target while the respawn point requirement is enabled. The operator settings screen shows **Count Waystones** when **Require World respawn points** is enabled.

Deleting or resizing the World Settlement clears newly ineligible bed spawns for online players immediately. This lets Player Reinforcements choose its normal group and teammate respawn destinations when players are waiting to revive.

Permission-level-2 operators can use `/playersettlements create_settlement [name]` to establish a server-owned settlement just ahead of them, or `/playersettlements propose_settlement [name]` to create a server-owned proposal there. Neither command adds the operator as a Settlemate. Players explicitly support proposals or join server-owned settlements with the raised hand. Server-owned proposals need the configured number of supporters and do not consume a player's flags. Player-owned settlements continue to use owner-approved membership requests.

These regular-settlement commands also respect `onlyWorldSettlement`; disable that option first to use them.

## NPC housing

Build an enclosed room inside a claim, including a closed wooden door, a bed and a chest. Minecraft 1.12.2 has no vanilla barrel, so the default definition uses a chest. Stand in its empty interior and use `/playersettlements room add settler`, or register it in the settlement menu. Bounded room scans check requirements; valid rooms attract named settler villagers with configured trades. The system rechecks rooms periodically, removes residents from invalid rooms and delays replacements after a resident dies.

The default definition is generated and copied to `config/playersettlements/npcs/settler.json` on first startup. Add new definition outputs in the Java DataGen source to author additional NPCs without handwriting JSON. Definitions support installed registry IDs, room size, required blocks, trades and optional small block arrangements. NPC definitions are loaded after registration so installed mod items and blocks can be used. Generated defaults never overwrite an existing server definition.

## Blueprints and optional defense

`/playersettlements blueprint save [radius]` records a loaded cube around the leader, entirely inside the claim. The default radius is 8 and the volume is bounded by configuration. Preview shows missing ordinary blocks and a materials list. Inventory repair replaces missing blocks using matching items and respects placement events and spawn protection.

Blueprints intentionally exclude containers, beds, doors, fluids, falling blocks, piston machinery and other unsafe/multipart blocks. They do not copy inventories, entity state, or tile-entity NBT. Occupied positions are not overwritten. This is restoration of the captured ordinary block area, rather than a complete world rollback.

Raids are disabled by default. Enable `mobsAttackSettlement`, then use the menu or `/playersettlements raid start`. Installed hostile entity registry IDs, wave size and reward can be configured. Ordinary RLCraft mobs retain their normal AI. Only tagged raid mobs receive settlement targets and optional destruction/climbing behavior. Destruction and block placement each require their own opt-in and the world's `mobGriefing` rule. Automatic raids require a positive interval in the feature configuration.

With `raidsWithoutRuin`, save a blueprint before starting. Restoration freezes matching blocks actually present at event start and repairs missing ordinary blocks afterwards, as their chunks load. Event-restorable blocks do not drop materials when harvested, preventing free-restoration duplication. No container contents are restored.

## Agreed wars

Wars are disabled by default. Enable `warsWithoutRuin`, and have both leaders save explicit blueprints. A leader offers frozen terms to another settlement; the other leader accepts. Members then opt in or out. Any roster change resets both leaders' ready confirmation. Both leaders must start the agreed roster before combat begins.

Supported objectives are shared lives or destruction of recorded vanilla bed objectives. Bed objectives record only orientation and dye color; paired beds are restored after the event when their positions and supporting floor are available. Ordinary blueprint restoration keeps its container and multipart exclusions. The war period is bounded.

Nonparticipants retain PvP protection from war participants. The configurable `warGhostProtection` also prevents damage to opted-out members while inside their own active-war claim; it grants no immunity while exploring elsewhere. Use the war menu to review terms, participants, time and results.

Both leaders can agree to a matching inventory wager (one untagged item registry ID/metadata, up to 64 per side). Both inventories are checked before either stake is taken at the start. Draws refund the stakes; victory pays the winning leader. Offline or full-inventory payouts remain saved until delivery. Arbitrary whole-chest escrow is not included.

Optional annexation must be included in the original offer and accepted by both leaders. A victory combines both owners' claim groups and membership under the winner, retaining distinct claim areas, IDs, NPC rooms and blueprints. Select the relevant owned area in the menu. A settlement involved in a war agreement cannot disband or leave to escape agreed terms; cancel a pending offer or surrender an active war first.

## Persistence and compatibility

Settlement and feature records are saved in the overworld's `WorldSavedData`, with explicit dimension IDs. Membership and permission decisions are server-side. Commands and client requests use the same validated service. Clients cannot directly declare ownership, consume resources, or edit operator settings.

There are no required RLCraft-mod dependencies, coremods, mixins, global replacement AI, or Xaero integration. Existing RLCraft crafting and HUD mods remain independent; resolve key conflicts in the profile's Controls screen.

Earlier Forge and RLCraft initialization tests used external developer tools; they are not part of the Gradle build. See [Verification.md](Verification.md) for the tested scope and remaining in-game checks.
