# Paper 26.3 delivery — 29 November 2026

## Install the cinematic repair

1. Stop the lobby normally. Keep a copy of the existing JAR and `plugins/PolderCinematics` folder.
2. Replace the old PolderCinematics JAR with **PolderCinematics.jar 1.9.3-sovereign** in `Lobby/plugins`. Keep one version of that plugin installed.
3. Keep `config.yml`, `effects.yml`, the recovery database, and your recorded route. Do not delete them to repair this error.
4. Start the existing Paper **26.3 / Java 25** lobby. The plugin supplies missing old settings in memory. It does not rewrite the route.
5. Join with Minecraft 26.3 and accept the resource pack. Run `/joinintro pack status`, then `/joinintro preview`.
6. If startup still fails, the new build logs the full exception and the invalid field or file. Preserve that startup error for diagnosis.

The supplied log contained only `Intro startup: java.lang.NullPointerException`.
That does not prove the exact source on your PC. The identical symptom was reproduced
on build 237 by removing `mode` from the old config: Java's immutable list rejects
`contains(null)`. The new loader fixes that trigger and logs other causes fully.
Fresh 1.9.1 defaults loaded on the same server; version difference alone was not the cause.

A follow-up startup log exposed an overly strict numeric check in 1.9.2:
`duration-seconds` was required to be an integer, although the animation accepts
fractional seconds. Version 1.9.3 accepts numbers such as `16`, `16.0`, `16.5`,
and quoted numeric values, within the original 1..120 second limits. Tick/chunk
limits accept whole-valued encodings like `30.0`, but not fractional counts.
No existing file is rewritten during loading. `/joinintro duration 16.5` and
a subsequent restart retain the decimal value. Invalid, non-finite or out-of-range
values still produce a clear error rather than silently replacing operator choices.

The follow-up log does not include the actual value of your duration setting.
If its value is outside 1..120 or contains words, set **only** that setting to
`duration-seconds: 16` while the lobby is stopped. Keep the spawn and waypoints.
The separate PolderSMPControl node/token error is unrelated and requires its own
valid bridge configuration; this update does not alter private bridge credentials.

`G:\Documenten\Poldersmp\Lobby\plugins` is not mounted in this workspace. These
files were built and tested in a disposable server, not installed on that drive.

## SMP installation and configuration

Install **PolderCore.jar 1.1.0-paper26** in the SMP's `plugins` folder while stopped.
Keep all existing databases/configuration and make a backup before replacing it.
Do not put Core on the lobby. PolderLobby's new build targets Paper 26.3; Velocity
retains its existing API and Java 21 bytecode target.

New `plugins/PolderCore/config.yml` controls statistics, their GUI/sound and the
SMP resource pack. Those settings require restart. Existing independent gameplay
switches remain in weapons.yml, armor.yml, bounties.yml, king.yml, crates.yml,
vaults.yml, events.yml, teams.yml, economy.yml and nether.yml. No balance import,
automatic economy selection, arena/world selection or unattended shutdown is enabled.
Select an economy explicitly and configure safe worlds/arenas before enabling paid
rewards or wilderness spawns; default empty world lists intentionally prevent spawning.

## Resource packs

Both original packs are embedded and exported under each plugin's `resource-packs`
folder. Source artwork/model JSON and generation/validation scripts are in GitHub.
They use separate `poldersmp` and `poldersmp_core` namespaces and do not replace
Minecraft assets. Existing server.properties packs remain installed alongside them.

- Cinematics: custom wings, armor rig, flying sculptures, animated artwork, screen
  frame and original audio. Format 97.1; SHA1 `e8f512b6c4cdae235e7e2d3c7af151a723a136e5`.
- SMP Relics: five original 3D legendary weapons, animated textures and statistics
  crest. SHA1 `4dc550dd8d1359697b4de28eb3f9710c5191d0fa`.

Release URLs are pinned to immutable GitHub commit
`8b7fb52a45c9afe6d12b4b913fd10e3bd1c79993`, in `resource-packs/`.
The exact 1.9.1 bundled cinematic URL is upgraded in memory to the new pack URL;
operator-hosted custom URLs are retained and must host the exact new exported ZIP.
An edited or merged pack requires rebuilding the plugin's bundled ZIP/hash too.

Clients must accept the initial pack prompt. Minecraft cannot legitimately bypass
that consent. Set **Server Resource Packs: Enabled** for automatic use on later joins.
Both modules default to requiring their pack. Optional mode is configurable.
Core applies owned custom models only after a matching SUCCESSFULLY_LOADED reply;
declined/failed packs retain native held-item appearance. Models update after inventory
changes and within two seconds of external-plugin grants. This does not change item
serials, damage, enchantments, rewards or inventory counts. In optional mode, a viewer
without the pack may see a missing model on another player's custom item: vanilla
cannot attach a per-viewer fallback to a shared custom item model.

Graphical appearance, camera framing, client audio and resource-pack loading still
need acceptance in the real Minecraft client. Protocol/server tests do not render art.
The available automated client supports through 26.1, not the actual 26.3 protocol.

## New commands and permissions

| Command | Permission | Purpose |
| --- | --- | --- |
| `/leaderboard [kills\|streak\|bounty\|events\|vaults\|king\|weapons\|armor]` | `polder.statistics.view` | 54-slot rankings, category tabs, pagination, player profiles |
| `/stats` | `polder.statistics.view` | Own statistics |
| `/stats <known-name\|UUID>` | `polder.statistics.inspect` | Online or recorded offline profile |
| `/poldercore version` | `poldercore.version` | Installed version/target; operator by default |
| `/vault` | existing `polder.vaults.use` | Alias for `/vaults` |

Statistics permissions default true. Disabling GUI uses chat output. Kills, deaths,
current/best streak and unique weapon types use migration V1 in the existing polder.db.
Armor reads existing armor.db without copying or replacing its records. Other rankings
query existing completed events, claims and King records. Bounty means **current active
bounty**, not historical maximum. Event wins mean the event's confirmed winner, not
all participation rewards. Missing/disabled module tables yield empty rankings.
Kill counts begin with this update; historical kills cannot be invented. Repeated
victims within the configured interval, self-kills, friendly teams and creative/
spectator kills do not award kill/streak credit. Deaths still reset the current streak.

## Region protection and titles

WorldGuard 7.0.20 is optional and provided by the server, not shaded into Core.
Movement checks ENTRY; PvP checks PVP; animal damage checks DAMAGE_ANIMALS. Actual
damage/teleport remains cancellable by Paper plugins. Vault/event searches reject a
whole footprint intersecting any WorldGuard region. A global region makes the world
ineligible for these wilderness structures. An unavailable region manager fails closed.

Teams no longer count as a land-protection adapter. Every detected configured protection
plugin needs explicit coverage. Third-party AbilityGuard/VaultProtection implementors
should return the plugin names they actually handle from `protectionPlugins()`; its
backwards-compatible default is empty. GriefPrevention and Towny still need their own
adapters; installing WorldGuard support cannot silently approve those unrelated claims.

With PlaceholderAPI on the SMP, add **`%poldercore_king_prefix%`** to the existing
TAB/LuckTAB player-name format. Keep existing rank placeholders. This returns the
configured King title only for the actual current King's UUID. It does not replace
LuckPerms groups, staff prefixes or another plugin's name-format configuration.
The existing `polder.king.current` permission and chat prefix remain available.

## Scope and exact continuation

| Requested system | Repository state after this delivery |
| --- | --- |
| Bounties and King competition | Existing persistence, GUI, payouts, scheduling preserved; new global views and King TAB placeholder |
| Secret vaults and five events | Existing implementations/reward journals preserved; real WorldGuard footprint adapter added |
| Five legendary weapons | Existing canonical factory/abilities preserved; original visual pack and unique-type discovery tracking added |
| All armor patterns and four sets | Existing implementation preserved; native registry verified on Paper 26.3; global collection ranking reads existing DB |
| Global leaderboards / stats | Implemented, migrated and tested in this delivery |
| Config, permissions, build artifacts | Added Core config, updated all Java build workflows, preserved independent module files |
| Professional presentation across every old GUI | New statistics GUI/crest implemented; older GUIs still have their prior layouts |
| Complete production acceptance | Pending real-client and multiplayer checks below; this is not a claim that every old phase limitation disappeared |

Continue from this branch: run the two packs and intro with real Minecraft 26.3 clients
on a disposable copy of the actual spawn; verify multiplayer PvP/team/WorldGuard
boundaries, potion ownership, disconnect/restart reward delivery and inventory GUIs.
Finish durable legendary-serial authority across offline/container transfers; expand
per-ability effect/GUI customization and unify the remaining old menu layouts. Test the
TAB placeholder in the actual LuckTAB configuration. Implement claim adapters for any
additional protection plugin actually installed. Preserve balances, player data and
worlds, rerun Maven/native checks, and record evidence before declaring the entire
7236-byte SMP specification complete. No new economy, Nether reset or later phase was
silently enabled by this update.
