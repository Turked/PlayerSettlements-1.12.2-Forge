# PlayerSettlements

A Minecraft 1.12.2 Forge mod by **MechGaming**, being made for **RLCraft 2.9.3**.

Every settlement needs a flag. Place yours down, claim an area, and start building your base. Other players can ask to join, NPCs can move in, and you can turn on raids or wars if that's what you want.

**Starting a settlement**

1. Everyone starts with one regular flag allowance in the planner. The server also shares one separate World Settlement flag. Craft extra regular Settlement Flags with 4 wool and 2 sticks.
2. Press **K** outside a settlement to equip the flag planner.
3. Holding the flag proposes the area you look at, or the area at your feet. In World-only mode, nearby players see the proposed zone automatically and participate by standing inside it.
4. Once the flag, area and player requirements are met, right-click to name and place it. Invalid placement gives red feedback and a vanilla rejection sound.

The server checks the area, flags, and Settlemates before making it official. Flags are only used when the settlement is created.

**World Settlement is enabled by default.** Any player can spend the server's shared World flag when at least **9 players** are online and every online nonspectator is inside its proposed area. Their regular flag stays available if regular settlements are enabled. `worldSettlementSize` defaults to **20 regular settlement areas** (291 × 291 blocks at the default radius); player count does not change its size. Size units can also be blocks or chunks. Ordinary settlements must fit inside the boundary. Set `worldSettlement=false` to disable this rule.

`onlyWorldSettlement=true` is the default: the World Settlement is the only settlement players can found. Set it to false to allow regular settlements too. After founding, **K** opens World settings while inside it. Outside, K emits one particle line toward its flag, disappearing after three seconds. Right-clicking the World flag also opens its settings.

Beds set respawn points only inside settlements by default. Outside beds can still pass the night, but failed spawn-setting shows red feedback and leaves the pack's normal respawn fallback in control.

World founding also requires **one complete placed bed** inside its proposed boundary by default. The core config has separate `worldSettlementRequiredBlocks` and `settlementRequiredBlocks` arrays; regular settlements default to an empty list. Add block IDs or quantities such as `minecraft:chest=2`. Blocks are checked before naming and placement and are not consumed.

**Controls**

- **K** equips the planner before World founding. Afterward, World-only mode opens settings inside the boundary or shows the three-second guide outside. With regular settlements enabled it keeps the planner/menu controls, with no guide while inside the World boundary.
- **Crouch + K** equips the World flag before founding, opens the World menu while inside afterward, and shows the guide outside. Its binding defaults to Shift + K and can be changed. When World mode is disabled it acts like K.
- World-only mode has one flag slot. With regular settlements enabled, **1 / 2** or the scroll wheel switches between the flag and raised hand.
- **Right-click** with the flag to place its proposal, or with the hand to support/join.
- Settlement vision turns on with the planner. The flag highlights allowed ground green and unavailable ground red; the hand shows settlements gray, full settlements red, and proposals gold.
- **J** toggles settlement vision independently.
- **F** is still your normal offhand swap.

You can change the keys in Controls. Check for conflicts with your other RLCraft keybinds.

Flag counts are hidden by default. Set `showFlagCount=true` in `config/playersettlements/playersettlements.cfg` to display them.

In World-only mode, shown boundaries color ground inside the placed World Settlement green and everything outside red. Operators can resize it with `/playersettlements world_settlement size 500 blocks`, producing exactly 500 × 500 blocks. Supported units are `settlements`, `blocks`, and `chunks`; `worldSettlementMinimumPlayers` controls the founding minimum (default 9).

**What you can do**

- Claim a base and decide who gets to join. Leaders have an inbox for requests.
- Set allowed and restricted building areas with an admin tool.
- Bring in NPCs by building rooms that meet their requirements. Think Terraria. The default room needs a bed, chest, and wooden door.
- Save a blueprint, see missing blocks, and repair them using inventory materials.
- Turn on settlement raids, with optional repairs afterwards.
- Agree to wars with another settlement. Both leaders agree to the terms and members choose whether to participate.

Raids and wars are off by default. Xaero's map support is on hold for now.

**Current state**

Still in development. Recorded build, automated check, and isolated RLCraft loading results are in the [verification record](docs/Verification.md). Full in-game and multiplayer testing is still needed.

The flag uses MechGaming's model with red banner fabric and an oak log pole; the World Settlement variant uses existing Minecraft green wool. Tools and NPCs still use existing Minecraft art for now.

**Updating from Settlements**

PlayerSettlements 1.0.0 uses mod ID `playersettlements` and command `/playersettlements`. Replace the previous jar on both server and clients. Existing configuration and NPC definitions migrate into `config/playersettlements/`; explicit new settings take precedence and conflicting old files are preserved as backups. Saved claim/feature records, player flag credits and NPC/raid tags retain their existing serialized keys. Legacy registry IDs are remapped to the new namespace.

**Working on the mod**

Use a **Java 8 JDK** and the included Gradle wrapper. In IntelliJ, select Java 8 for both the Project SDK and Gradle JVM. In a PowerShell terminal, set `JAVA_HOME` to your JDK 8 folder for that session, then run:

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk8'
.\gradlew.bat build
.\gradlew.bat genIntellijRuns
```

The installable jar is `build/libs/PlayerSettlements-1.0.0.jar`; install the same jar on the server and clients.

`push-to-modpack` builds and copies that jar into an existing custom profile's `mods/` folder. Run `.\gradlew.bat push-to-modpack '-PmodpackDir=C:/Games/Minecraft/MyCustomModpack'` with the target game closed. The task preserves other files and rejects a differently named older PlayerSettlements jar to avoid duplicate versions.

Resource files come from Java DataGen. Edit the generator and run `.\gradlew.bat runData` instead of editing generated JSON. The build also regenerates resources automatically. The flag's artist export is kept in `src/datagen/resources/models/flag.json`; DataGen imports it without changing the geometry, UVs or supported display positions.

- [Setup, configuration, and feature details](docs/Guide.md)
- [Testing checklist](docs/Verification.md)

**Ownership**

Copyright © 2026 MechGaming. All rights reserved.

This repository is source-available for viewing only. No permission is granted to copy, redistribute, modify, reupload, publish, or include this mod or its assets in modpacks or derivative projects without explicit written permission.

See [LICENSE](LICENSE).
