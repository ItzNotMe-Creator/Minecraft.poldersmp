# Sovereign Arrival 1.9.4 — Paper 26.3 / Java 25

Replace only the old PolderCinematics JAR while the lobby is stopped. Keep the
plugin data directory. After startup, reconnect, accept the server pack and run
`/joinintro preview`. Minecraft's server entry → Edit → Server Resource Packs:
Enabled remembers acceptance. Required packs cannot bypass Minecraft's consent.

## What changed

The old model textures lived in `textures/model`. The official Minecraft 26.3
`assets/minecraft/atlases/items.json` loads `textures/item` instead. Models could
therefore exist and the pack could load while their material appeared purple and
black. All 13 current custom models now reference atlas-visible item textures.

Original dark teal armor plates, cloth joints, beveled gold edges and animated
mint energy share one palette. The player head retains its profile; the articulated
armor is a visual double, not a full-body copy of the player's skin. Custom feather
vanes, gate segments, fans, crown and landing ring are rebuilt. Orbiting relics,
three-dimensional sigils and etched flying fragments replace the generic items,
text symbols and ground copies for the packed viewer. Those models are private;
nearby players without this pack are not sent missing-model objects. No real blocks,
player equipment, health or inventory are changed.

The old opaque frame is replaced with four original thin-rail frames, animated
at five changes per second. Glyph height is 48 instead of 64; ascent is 27 instead
of 25. With vanilla title rendering this is a 25% smaller frame, centered higher,
with a much thinner border and a transparent center. Four glyph cells per frame
keep each advance below Minecraft's 32-unit title limit; one wide glyph is filtered
into a missing-character square. PolderSMP and the player's name use an original
compact pixel alphabet in gold/mint, positioned below the character. GUI scale and aspect ratio still affect layout;
this is not a client mod that can anchor artwork to arbitrary viewport edges.
Four original namespaced audio cues and the custom elytra texture remain included.
Vanilla supporting particle effects remain available; the pack does not replace
other plugins' fonts, items, textures or shaders.

## Delivery and configuration

`resource-pack.yml`: `enabled`, `url`, `required`, `timeout-seconds` (15–180),
`custom-hero`. `custom-hero: false` uses the native mannequin with custom elytra.
`effects.yml`: `sculpture.banners` toggles the frame; existing sculpture/session,
particle, sound and camera controls continue to apply.

The plugin adds its pack alongside other packs and waits for the matching
SUCCESSFULLY_LOADED response. Exact old bundled 1.9.1/1.9.2 URLs are migrated in
memory. Your file and any custom hosted URL remain intact. A new hash makes the
client download the new pack instead of reusing old bytes.

`/joinintro pack status` reports state/hash. `/joinintro pack offer` retries.
`/joinintro reload` validates settings and restores active intros. These controls
require `polder.intro.admin`. Keep only one PolderCinematics JAR installed.

New pack: 117869 bytes; SHA1 `27f5447df6c586fbac342c2e6723e84fbd1f0486`.
[Immutable hosted ZIP](https://raw.githubusercontent.com/ItzNotMe-Creator/Minecraft.poldersmp/4f6b82163a5b6aa08d8d39ff38151b3083113703/resource-packs/PolderCinematics-1.9.4-Paper26.3.zip).
Custom hosts must serve the exact exported ZIP from
`plugins/PolderCinematics/resource-packs/`, since the JAR supplies its SHA1.

## Editing and validation

Editable assets are in `resource-pack/source`; legacy unreferenced artwork is
retained. `python3 resource-pack/tools/author_sovereign.py` authors the current
original meshes/materials/frame art (Pillow needed only for authoring).
`python3 resource-pack/tools/build_pack.py` creates a deterministic ZIP without
third-party packages. `check_pack.py` checks archive parity, atlas membership,
texture variables, geometry/UV bounds, animation frames, font layout, equipment
and audio references. `test_pack.py` injects eight valid/broken scenarios, including
the old atlas defect. CI runs both checks and the full Maven reactor.

See BUILD-REPORT.txt for executed checks and rendering limitations. No production
Windows server is mounted here; installing into the owner's G: drive is manual.
