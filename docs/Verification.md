# Verification

## World Settlement disband and bed counts

- The Java 8 build passed 21,384 automated checks and reobfuscated the production jar. The new checks cover one refund per disband, re-founding with the returned flag, unique ballots, the Yes threshold and expiration.
- The production jar and Player Reinforcements 1.0.0 completed dedicated-side initialization together on Forge 14.23.5.2860. The full copied RLCraft profile stopped during Lycanites Mobs spawner initialization. Live voting, the bed display and multiplayer respawns remain open in the checklist below.

## PlayerSettlements 1.0.0 rename — 2026-11-05

- Java 8 offline clean build, deterministic DataGen and production jar reobfuscation passed.
- All 21,377 automated checks passed: 20,970 ground/placement, 61 state/packet, 21 zone/capacity, 19 World-only, 32 World-size/resize, 16 bed respawn, 16 configuration migration, 152 configuration split/comments, 20 shared World flags, 17 planner appearance, 11 feature, 31 required-block and 11 registry rename checks.
- The new checks exercise legacy block/item/entity registry remapping, configuration and custom NPC migration, explicit-new-value precedence including category aliases, and preservation of spent starter flag credits. Persistent world-data and NPC/raid serialization keys remain unchanged for continuity.
- Eleven generated resources verified; ten generated JSON documents, supplied flag texture preparation and atlas checks passed. Jar inspection confirmed PlayerSettlements / playersettlements / 1.0.0 metadata, Java 8 runtime classes, the new namespace, and exclusion of verification/DataGen classes.
- The project is now PlayerSettlements-1.12.2-Forge. Its build/libs folder contains only PlayerSettlements-1.0.0.jar. The modpack push task detects both the former and current jar names when preventing duplicate versions.
- This revision did not launch Minecraft or perform a live-world upgrade/multiplayer test. The interactive checklist below remains open. Older verification entries describe the names and scope of their original builds.

## Automated checks

- `generateResources` generates mod-owned resource data from Java source and imports supplied artist model exports.
- `verifyGeneratedResources` verifies deterministic output against the generator.
- `verifySettlementState` exercises actual Minecraft compressed NBT and packet codecs: geometry edges, dimensions, claim identity, membership, inbox, proposal expiry/support, zones, whole-world reload, radius bounds, packet round trips and oversized request rejection.
- `build` compiles with Java 8 against Forge 1.12.2 and reobfuscates the installable jar.

Run `.\gradlew.bat build` with a Java 8 JDK to compile, generate resources, run the checks, and produce the reobfuscated jar. This command does not launch Minecraft or run the lifecycle tests described below.

## Recorded results — 2026-10-18

- Java 8 `build`: passed; installable jar reobfuscated.
- State/packet checks: 26 passed.
- Zone policy/invalid-state checks: 18 passed.
- War-consent/deferred-state checks: 11 passed.
- Seven generated JSON documents parsed successfully; mod identity/author, recipe IDs and Minecraft asset references verified.
- Standalone Forge 2860 production lifecycle: passed, process exit code 0. External developer tools exercised construction, pre-init, init, post-init, registry freezing and generated NPC definition installation using an unstarted server object.
- RLCraft 2.9.3 production lifecycle: passed, process exit code 0. External developer tools copied the profile's 180 mod jars/configs into an isolated test folder; Forge selected and initialized 164 server-side mod containers, including Settlements. No world, network listener or server-starting callbacks were run. These initialization tests are separate from the Gradle checks.
- Packaged jar inspection: correct Settlements/MechGaming metadata and runtime classes only. No original textures or 3D geometry were generated.
- K control revision: Java 8 build/reobfuscation, all 55 existing state/policy/packet/consent checks and deterministic DataGen passed again. The generated control name is now Settlements. The updated client key behavior still needs the interactive checks below; the earlier server lifecycle runs do not exercise client controls.

## Interactive checks before distributing a release

- [ ] Load the jar in a separate RLCraft 2.9.3 test profile and reach the main menu.
- [ ] Create a disposable world; check the two registry entries, generated recipe, names and Minecraft asset references.
- [ ] Rebind conflicting K/J controls. With regular settlements enabled, check that K toggles the flag outside claims and opens the current claim's menu for owners/members/visitors even after walking in with the planner equipped. Proposals should still use the planner. Verify F releases an equipped planner and swaps the real offhand normally.
- [ ] Test virtual slots and Q/E/Escape/chat exit without moving or dropping real items, including a remapped PlayerSettlements key.
- [ ] Found a settlement; save/quit/reopen; verify claim, owner, members, flag and settings persist.
- [ ] Use two clients to test willing-player thresholds, stale/offline supporters, inbox approval/rejection and nonmember denial.
- [ ] Check flag counts are hidden by default; enable showFlagCount and verify Flags 1/1 for a fresh player with regular settlements enabled. Spend the allowance, die/relog, and verify it stays spent. Check crafted flags cover additional costs.
- [ ] Check both planner slots at multiple GUI scales in Survival and Creative, including chat/status feedback and the proposal naming form.
- [ ] With the flag selected, check unzoned allowed ground is green and restricted/overlapping ground red. Switch to the hand and check gray established claims, red full claims, and gold proposals, including uneven terrain and cave floors.
- [ ] Use two clients to check virtual held flags, slot changes, entering tracking range, exit/death and dimension changes without changing real inventory.
- [ ] Run operator-only `create_settlement` and `propose_settlement`, verify neither enrolls the operator, then explicitly support/join with the hand. Check ordinary players and forged requests are rejected, and server ownership survives reload.
- [ ] In a fresh world, verify World Settlement is enabled and the held/placed flag is green. Check founding rejects 1–8 online nonspectators by default, accepts nine or more only when all are inside, and rechecks population before placement. Set the minimum to 1 for deliberate solo tests. Confirm late logins do not resize the saved boundary.
- [ ] Verify every player sees the same shared World flag count (one by default). Place it with one player, then verify that player's regular flag remains 1/1. Disable onlyWorldSettlement to test regular founding. Repeat with zero personal flags and confirm World founding still uses the shared pool.
- [ ] Set World size to 20 regular settlement areas and check a default 291 × 291 block proposal regardless of online count. Save/reload and check shared usage persists and existing placed boundaries retain their saved size.
- [ ] Use two clients to check moving gold held-flag previews, hand support and withdrawal, sky targeting fallback to feet, naming cancellation/expiry, player movement and population changes before final placement.
- [ ] Check invalid/overlapping land and missing flags reject before naming, with readable red action-bar feedback and villager rejection audio. Check final placement still rejects if eligibility changes during naming.
- [ ] With the World minimum set to 1 and regular settlements enabled, check solo founding can reuse the World anchor, regular disbanding preserves it, and ordinary claims cannot extend past the World boundary.
- [ ] With onlyWorldSettlement enabled (default), verify K inside opens World settings with no particles; right-clicking its flag also opens settings. Check the guide button and World-only status line are absent. Outside K shows only the guide. Disable the mode and check regular controls return without particles inside the World boundary; test crouch/Ctrl shortcuts, rebinding and disabled World fallback.
- [ ] Before World founding, verify K and the crouch/Ctrl/rebound World shortcut equip the flag directly, with no introductory menu. In World-only mode check the centered single slot, number keys/wheel cannot select a hand, nearby players see the gold zone with no tool selected, and placement succeeds when all players are inside without supporting. Disable the mode and verify normal two-slot controls return.
- [ ] Start the guide outside: verify one line appears once and disappears after three seconds, does not track movement or repeatedly emit rays, and another press replaces it. Check entering the boundary, death, world/dimension changes and another-dimension feedback.
- [ ] Toggle World-only boundaries with J and the settings button: inside ground green, outside red, hidden removes it. Test uneven terrain, caves, multiple GUI scales and resized 500-block even edges.
- [ ] As an operator, test both World size command forms and tab completion for all units; reject zero, fractions, too-large values and ordinary-player use. Resize to 500 blocks and 20 chunks, save/reload, verify 500 × 500 and 320 × 320 bounds, bed eligibility and ordinary-claim enclosure. Confirm border violations/new claim exclusions reject without partial config changes, legacy outside claims do not block changes, and changing size while naming rejects the stale form.
- [ ] From the dedicated console, change `world_settlement minimum_players` and verify the saved value and live planner threshold. Delete the World Settlement with nobody near its flag, verify one shared flag is available after restart, and found another. Repeat with a shared regular anchor and verify its ordinary claim and flag.
- [ ] Right-click the World flag and verify **Vote to disband** asks for confirmation. Check colored, clickable votes with players in several dimensions. Verify duplicate and stale links are rejected, count only Yes votes toward the threshold, and verify the final required Yes clears the boundary and refunds the flag. Let a separate vote expire and verify a new one can open.
- [ ] Check the default World block requirement rejects no bed, one half, a bed crossing the proposed edge and inventory-only beds. Place one complete bed inside and verify both halves count as one, no blocks are consumed, and removing it during naming prevents placement. Confirm an already placed World survives later bed removal.
- [ ] In the World planner and naming screen, verify the bed count tracks both complete beds within the draft and changes to `minecraft:bed=<count>`. With Player Reinforcements, delete or resize the World while a player with a newly ineligible bed is waiting to respawn. Verify individual and group-wipe respawns follow Player Reinforcements and the pack fallback rules.
- [ ] Toggle `world_settlement require_respawn_points` from the console and operator chat. Verify the planner and naming screen use the higher of `minimum_players` and the online nonspectator count as the bed target, including when players join or leave. Place one then two Waystones in the proposal and check the item icon and counts. Remove them during naming to test the final placement check. Repeat with `countWaystones` disabled and with Waystones absent.
- [ ] Configure different World/regular block arrays with counts and installed mod IDs; verify independent requirements, duplicate quantities, empty-list disablement, missing/unknown IDs, config save/reload and operator-created/persistent proposals. For larger checks verify automatic resumption, changed-target/config cancellation, and that unloaded chunks are not forced to load.
- [ ] With default bed restrictions, check beds inside the placed World boundary set spawn points; outside beds allow normal nighttime sleep but show the red spawnpoint failure. Check the daytime RLCraft bed behavior, old invalid bed points, death and RLCraft's configured random spawn fallback. Repeat with World disabled and regular claims, then with restrictions disabled. Check Comforts and Waystones keep their own behavior.
- [ ] Check main-menu optional buttons follow public feature settings and administrator controls are absent; verify Refresh only updates displayed server state.
- [ ] Test zones at negative coordinates, dimension changes, overlapping zones, bucket use, multiple-block placement and restricted-area decay.
- [ ] Verify operator-only actions are rejected for ordinary players, including crafted network requests.
- [ ] Register an enclosed NPC room; remove required furniture; check move-in, move-out, trades and replacement after death.
- [ ] Test blueprint material costs and missing-block preview; verify containers and multipart blocks are excluded.
- [ ] Enable raids in the disposable world; verify spawn ring/zones, reward, opt-in destruction and restoration without duplicate materials.
- [ ] Test leader agreement, roster changes, PvP opt-out, lives/beds conditions, timeouts and restart persistence with two settlements.

Compilation, mod initialization and model references do not establish live-world compatibility with every interaction between the 180 installed RLCraft mods. Keep the exact tested scope with release notes.

## Project cleanup — 2026-10-19

- Java 8 clean build and reobfuscation passed after renaming the namespace to `com.MechGaming.settlements`.
- All 55 existing state, policy, packet and consent checks passed; DataGen verified eight resources, including seven JSON documents.
- The production jar contains 49 runtime classes under `com/MechGaming/settlements`, with no stale package paths, PowerShell, example-mod classes or test helpers.
- The renamed production jar passed external Forge 2860 construction, pre-init, init and post-init validation with exit code 0. The check started no world or listener and did not test gameplay.
- Personal tooling, lifecycle-test helpers and their output are stored outside the project. The project builds directly through the Gradle wrapper.

## Flag model integration — 2026-10-19

- Java 8 build and reobfuscation passed. All 55 existing state, policy, packet and consent checks passed.
- DataGen verified nine deterministic resources, including eight JSON documents. Minecraft's actual 1.12 model parser accepted the supplied flag model; geometry, UVs, face rotations and supported display transforms match the artist export.
- The supplied model export and red fabric PNG were copied unchanged. Only generated model references and unsupported legacy metadata were adapted; no new artwork was authored.
- The headless texture check exercised Minecraft's resource-path resolver, custom sprite registration/loading and atlas stitcher with a neighboring vanilla oak sprite. It verified the runtime nearest-neighbor pixel mapping, mip-aligned dimensions, normalized UV coverage and separate atlas placement.
- Actual GPU upload, mipmap rendering and the flag's appearance in the world, planner and inventory still require an in-game check. The interactive RLCraft and multiplayer checklist above remains open.

## Planner, vision and server settlements — 2026-10-25

- Java 8 offline `build` and reobfuscation passed against cached Forge 1.12.2 dependencies.
- 34 state/packet checks, 21 zone/capacity/invalid-state checks, 7 config migration checks, 13 planner appearance packet checks, 4,520 placement-color geometry checks, and 11 feature consent/deferred-state checks passed (4,606 total).
- Generated resources remained unchanged: nine deterministic outputs verified, including eight parsed JSON documents. Existing flag texture/atlas preparation checks passed.
- New checks cover starter allowance consumption and persistence, server ownership without an implicit founder, capacity versus closed recruitment, legacy config preservation, appearance packet validation, and deterministic/randomized comparisons between client placement geometry and server zone rules.
- HUD/proposal spacing was reviewed against the cached Forge rendering code, including Creative item-name placement and vanilla action-bar/chat positions. No interactive client, GPU terrain rendering, two-client tracking, or RLCraft gameplay test was run for this revision. Those checks remain open above; client geometry cannot predict arbitrary placement vetoes from other mods.

## World Settlement and live proposals — 2026-10-25

- Final Java 8 offline `build`, deterministic DataGen and reobfuscation passed.
- 20,916 ground/placement checks, 52 state/prepared-request/packet checks, 21 zone/capacity checks, 17 appearance/live-preview packet checks, 7 config migration checks and 11 feature checks passed (21,024 total).
- Eleven generated resources verified, including ten parsed JSON documents. Both flag variants use the supplied geometry; World Settlement references existing Minecraft green wool. The original red fabric/source model remain unchanged.
- Coverage includes population-scaled minimal whole-block square area, world-boundary enclosure and dimensions, persistence independent of membership, solo shared-anchor geometry, and immutable naming requests invalidated by position/dimension/world-phase changes or exact expiry.
- This run did not start an interactive Minecraft client or multiplayer server. Visual terrain/flag colors, sound playback, live two-client previews, menus, rebinding and external-mod placement vetoes remain interactive checks above.

## Shared World flags and configured area — 2026-10-25

- Java 8 offline `build`, reobfuscation and all 21,052 checks passed: 20,917 ground/placement, 59 state/config/packet, 21 zone/capacity, 20 shared World allowance, 17 appearance/live-preview packet, 7 migration and 11 feature checks.
- World founding spends one persisted server-wide flag from `worldSettlementFlags` (default 1), independently of regular starter credits and crafted flags. Preview eligibility, HUD counts and final placement use the appropriate allowance. Failed or cancelled placement does not debit the shared pool.
- `worldSettlementSize` defaults to 20 regular settlement areas and no longer uses online population. Tests cover default 291 × 291 geometry, bounded custom settings, population-independent previews, separate regular costs, shared consumption/reload and legacy World flag accounting.
- Eleven deterministic generated resources remain unchanged and verified. No interactive client or multiplayer gameplay test was run for this revision. Previously spent personal flags cannot be inferred from older World records, so this migration does not refund them or resize existing boundaries.

## Config split, World-only mode, beds and guide — 2026-10-26

- Java 8 offline `build` and reobfuscation passed. All 21,199 checks passed: 20,932 ground/placement, 59 state/config/packet, 21 zone/capacity, 20 shared World allowance, 17 appearance/live-preview packet, 7 migration, 108 split-config/comments, 8 World-only, 16 bed respawn and 11 feature checks.
- The real Forge config parser verified the two active files, short comments on all 40 settings, optional-property migration and precedence, legacy category aliases, defaults and save/reload. Core settings remain in `config/settlements/settlements.cfg`; optional systems use `config/settlements/Settlements-optional-features.cfg`.
- World-only checks cover default enablement, ordinary player/operator founding guards, saved proposal finalization and the disabled-World fallback. Ground checks cover suppression of ordinary placement/previews after World founding.
- Bed checks cover placed World versus ordinary claim eligibility, dimensions, edges, proposed areas and failure messages. Local RLCraft configuration and mod integration points were inspected: GlobalGameRules provides the random spawn radius, BedBreakBegone adjusts bed safe-position lookup, and Waystones uses forced non-bed spawn points. This revision does not replace those behaviors.
- `push-to-modpack` was run against a temporary profile inside `build/`, after the full build. The copied jar's SHA-256 matched the reobfuscated output and an unrelated marker file stayed unchanged. The installed RLCraft profile was not changed. `runData` resolved and `genIntellijRuns` was confirmed as an available Forge Gradle task.
- Eleven deterministic resources, including ten parsed JSON documents, and existing flag texture checks passed. Production jar inspection confirmed the new runtime classes are included and verification helpers are excluded.
- No interactive Minecraft client, particle rendering, bed/death gameplay or multiplayer RLCraft test was run. The relevant interactive checks above remain open.

## Direct World flag and optional counts — 2026-10-26

- Java 8 offline `build`, deterministic DataGen and jar reobfuscation passed. All 21,212 checks passed, including 16 World-only checks and 113 split-config/comment checks. Other check counts are unchanged from the preceding record.
- World-only planner packets normalize a requested hand to the flag before founding and clear selected tools afterward. Verification covers preservation of ordinary-mode selections and absence of implicit participation when no tool is selected. World founding continues to use all online nonspectators' physical presence, independently of hand support.
- `showFlagCount` defaults false; the real Forge config test verifies its persisted comment, disabled default, enabled save/reload and synchronized value. It is published to ordinary clients as well as operator settings.
- The pending World menu is bypassed for both keyboard and server-requested entry. Client input/layout changes and automatic nearby proposal rendering compiled successfully; interactive GUI-scale, rebinding and two-client visibility checks remain open above.
- Eleven deterministic resources remained unchanged, ten generated JSON documents parsed, and existing flag texture checks passed. No interactive Minecraft or multiplayer session was started for this revision.

## World resizing, settings and boundary colors — 2026-10-26

- Final Java 8 offline `build` and reobfuscation passed. All 21,304 checks passed: 20,970 ground/placement, 60 state/packet, 21 zone/capacity, 19 World-only/population, 32 World-size/resize, 16 bed policy, 7 migration, 131 config/comments, 20 shared World allowance, 17 planner appearance and 11 feature checks.
- Coverage includes exact 500-block sides, chunk conversion and unit limits, legacy radius saves, compressed NBT reload, inclusive even-sized corners, ordinary-claim enclosure, build-coordinate limits and preservation of already-outside legacy claims. Config tests cover the default nine-player minimum and unit-dependent ranges; population tests cover below/at/above minimum and the existing maximum.
- World-only ground tests distinguish shown/hidden and pending/placed boundaries, green inside/red outside, dimensions, exact resized edges and the legacy radius fallback. Named proposals reject a changed side length before placement.
- Eleven deterministic resources remained unchanged; ten JSON documents and the existing flag texture checks passed. Production jar inspection confirmed runtime helpers are included and verification classes are excluded.
- No interactive client or multiplayer session was started. The three-second particle line, World flag/menu activation, visible terrain colors and live server command effects still require the interactive checks above.

## Required founding blocks — 2026-10-27

- Final Java 8 offline `build` and jar reobfuscation passed. All 21,354 checks passed: 20,970 ground/placement, 60 state/packet, 21 zone/capacity, 19 World-only/population, 32 World-size/resize, 16 bed respawn, 7 migration, 150 config/comments, 20 shared World allowance, 17 planner appearance, 11 feature and 31 required-block checks.
- Config verification covers independent regular/World arrays, the default empty regular list and single World bed, quantities and duplicate normalization, persisted Forge string-list properties, comments, clearing and invalid-input rejection before mutation.
- The scanner verification uses actual vanilla chunks, section palettes and bed states with stubbed loaded-world lookup. It covers complete beds counting once, missing/mismatched/edge-crossing halves, generic blocks and quantities, stale positive witnesses, unknown IDs, dimensions and absence of unloaded block reads.
- Founding integration checks requirements before naming and final placement, for operator creation and persistent proposals too. Larger scans use a fixed shared section budget; queued requests recheck player, target, size, world phase and config before resuming. No chunks are forced to load and required blocks are not consumed.
- Eleven deterministic resources remained unchanged, ten generated JSON documents parsed, and existing flag texture checks passed. Production jar inspection confirmed the runtime scanner is present and the isolated world/chunk verification harness is excluded.
- No interactive Minecraft or multiplayer session was started. The large-scan message/resumption and custom mod-block gameplay checks above remain open.

## World founding respawn points — 2026-11-17

- Java 8 offline build, reobfuscation and all verification tasks passed. Config checks cover defaults and persistence under `respawn`. The loaded-world fixture covers a complete Waystone, a missing top, a Waystone outside the proposal, and the disabled alternative.
- Interactive RLCraft checks for the command, planner and naming screen remain open.
