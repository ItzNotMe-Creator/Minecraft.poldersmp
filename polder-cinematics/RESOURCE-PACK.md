> Current release: **1.9.3**, Paper **26.3**, Java **25**, pack format **97.1**.
> See [the current installation and verification guide](../docs/PAPER-26.3.md).
> Earlier version details below are historical.

# Sovereign Arrival 1.9.1 — Paper 1.21.11 / Java 21

## Install

1. Stop the lobby normally. Replace only its old PolderCinematics JAR with the
   new PolderCinematics.jar. Preserve the plugin data folder and all worlds.
2. Start the lobby. A new `plugins/PolderCinematics/resource-pack.yml` enables
   automatic pack offers using the verified hosted ZIP. Existing files stay intact.
3. Join with Minecraft Java 1.21.11, accept the pack, then run `/joinintro preview`.
   If no route exists, run `/joinintro setup island` in the actual lobby world for
   the requested 0,65,0 / yaw90 / pitch-1 anchor.
4. Use `/joinintro mode EVERY_JOIN` for every login or `FIRST_JOIN` for new players.

Minecraft requires consent. Multiplayer → select server → Edit → Server Resource
Packs: Enabled allows automatic loading on subsequent visits. A plugin cannot
secretly bypass this. `required: true` disconnects clients if the pack fails,
is declined or times out. Set false for the native intro fallback.

The plugin offers its pack alongside other server packs, supplies its actual
SHA-1, and waits for matching SUCCESSFULLY_LOADED before starting custom visuals.
It does not change server.properties. Do not also offer this same ZIP there.

## Custom content

Ten-part animated ceremonial armor with the player's skin head, independent knees
and elbows, prone flight, impact crouch and smooth rise. Custom wing vanes, opening
segmented gate, crystal crown, stone fans and ground ring. Original animated jade,
gold and crystal textures; namespaced custom elytra texture for the native-body
option. Screen-fixed top/bottom PolderSMP artwork, letter reveal and crest, plus
four original sound cues. Existing particles, totem pop and terrain-like debris
remain. No real terrain or inventory changes.

The articulated character is a visual armor double, not full player-skin animation.
`custom-hero: false` keeps the native mannequin body. GUI scale/aspect ratio affect
banner framing. No promise of pixel-perfect edges on every client is made.
The custom models are private to their viewer. Simultaneous solid scenes remain
bounded by `effects.yml`'s existing sculpture cap; extra players get the base show.

## Settings and commands

`resource-pack.yml`: enabled, url, required, timeout-seconds (15..180), custom-hero.
`/joinintro pack status` reports the pack state/hash. `/joinintro pack offer`
retries your pack; changing your pack during an intro safely stops it.
`/joinintro reload` validates configuration and restores active intros.
All administration requires `polder.intro.admin`; tab completion is included.

Rehost the exact exported ZIP from `plugins/PolderCinematics/resource-packs/` at a
public direct HTTPS URL, edit url, then reload. The plugin always supplies its
bundled ZIP's checksum. A different ZIP needs matching rebuilt resources/JAR.
Never replace an existing server pack's assets blindly; ours uses only poldersmp.

Hosted ZIP (100693 bytes), SHA1 7af5c6700a6d42f24de1643e548f9252ea36dafb:
https://raw.githubusercontent.com/ItzNotMe-Creator/Minecraft.poldersmp/e366e1b464ef4c2f6fc372a36054222006210027/resource-packs/PolderCinematics-1.9.1.zip

## Recovery provenance and verification limits

The prior workspace was absent on 2026-11-29. GitHub contained only cinematic1.1.
The exact previously delivered1.8 JAR was recovered from the user's Drive, SHA256
2b9772a6ae86e505ef863d7cca6336a5908377bc6a16cba8a0c53aa7f11f93de.
Its own cinematic classes were recovered with Vineflower1.11.2 and Java switch
scopes repaired. This preserves1.8 behavior instead of rebuilding from1.1.
Common/Core/Lobby/Velocity code is unchanged. The original1.8 unit tests added
only in the old workspace were unavailable; current executed tests and native
checks are listed in BUILD-REPORT.txt without claiming those missing tests ran.
The original pack assets were recovered from the already published ZIP. Artwork
is retained; the overlay ascent was corrected for vanilla title baseline.

Native tests use simulated pack responses and inspect server/model/title/sound
packets. They do not render textures or listen to audio. Final graphical acceptance
on the owner's spawn remains `/joinintro preview`. The G: drive is not mounted
in this environment; installation on the real lobby has not been performed.
