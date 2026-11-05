# PlayerSettlements 1.0.0

- Renamed the mod to PlayerSettlements and set the release version to 1.0.0, authored by MechGaming.
- Updated mod ID, Java package, resource namespace, controls, menus, configuration paths and commands to PlayerSettlements (`playersettlements`).
- Preserved existing claims, flag credits and NPC/raid records; migrate legacy configuration and remap old registry IDs when upgrading.
- Added persistent proposals, dimension-aware claims, membership, inboxes and operator zones.
- Added the virtual flag/raised-hand planner, controls, owner menus and in-world overlays.
- Added a saved starter flag allowance, terrain-following settlement vision, synchronized virtual held tools, simpler planner text and consistent slot padding.
- Moved configuration into `config/playersettlements/` with legacy-file migration; added settlement capacity and operator-created server-owned settlements/proposals.
- Added default-enabled World Settlement founding, configurable shared boundaries, green flag variants, and a separate rebindable crouch + K menu.
- World founding now spends a separate server-wide flag allowance (one by default), preserving personal flags. World size defaults to 20 regular settlement areas and is independent of player count.
- Added default World-only mode, settlement-only bed respawn points with normal sleeping preserved, and K-triggered particle guidance to the World flag.
- Split core and optional settings into commented config files with preserved-value migration. Added a configurable push-to-modpack Gradle task.
- World founding now equips its flag directly. World-only mode has one flag slot and shows the proposed zone to nearby players without a hand requirement; flag counts are optional and hidden by default.
- Added operator World resize commands with settlement-area, exact block-side and chunk-side units, plus a default founding minimum of nine online players.
- K now opens World settings inside the boundary and emits one three-second guide line outside. World flag clicks open settings; removed redundant World-menu guide/status controls and fixed shown/hidden green-inside/red-outside terrain colors.
- Added separate configurable placed-block founding requirements for World and regular settlements; World defaults to one complete bed. Loaded-chunk checks are bounded and revalidate blocks before final placement without consuming them.
- Holding the flag now proposes its area live to raised-hand players; naming and final placement require server validation, with red action-bar rejection and vanilla audio.
- Moved planner text directly above the slots and enabled feature buttons onto the main settlement menu; removed administrator controls from that menu.
- Unified the controls under K, named PlayerSettlements: toggle the flag planner outside claims or open the current settlement menu inside a claim. Removed the separate F menu binding.
- Added generated recipes, language, metadata and replaceable vanilla asset references.
- Added room-based NPC definitions and trades with a vanilla-rendered settler entity.
- Added optional tagged raids, explicit blueprints, inventory repair and bounded event restoration.
- Added consensual war rosters, lives/bed objectives, inventory wagers, annexation and scoped ghost protection.
- Added persistence/network/policy checks. Validated Forge 2860 and RLCraft initialization separately with external developer tools.

Full live-world RLCraft and multiplayer release checks remain listed in `docs/Verification.md`.
