PolderSMP for Windows — Paper 26.3 build 237 / Java 25
======================================================
Extract the entire USB ZIP. Keep the payload and manifest beside INSTALL.bat.
Use a distinct destination, for example INSTALL.bat "G:\Documenten\Poldersmp".
The three service directory names are Velocity, Lobby and SMP under the same root.
Stop services before installation or a full backup. On an existing server this
installer fills missing plugin IDs and preserves installed builds, even if they
have another filename. It reports differences. This matters for PolderVelocity
which has production-only features. Existing configs and worlds take precedence.
VERIFY.bat "G:\Documenten\Poldersmp" checks bundle integrity and plugin placement.

Clean machine: Install a Java 25 JDK and obtain Paper 26.3 and your compatible
Velocity server distribution from PaperMC. Keep the server distributions on
your own USB alongside this pack if licensed. This pack includes custom Java
plugins, both resource packs and default configurations. It does not contain
Minecraft server distributions, an accepted EULA, worlds or credentials.
Run INSTALL against an empty directory to create modern forwarding, a fresh
shared secret and local-only backends. Put the server distributions into the
appropriate service folders as server.jar. From each service's own folder run
java -Xmx1G -jar server.jar (adjust memory for the machine). Review the Minecraft
EULA on Paper's first run. Start Lobby and SMP, then Velocity. Join port 25565.
Fresh installs start with the SMP locked. The proxy console can use /smplock unlock.
With PolderJoinGate installed, use its existing gate commands and PolderGlobe
config; the new adapter reads the same lock. Keep PolderLink inside the network
root, writable by the proxy and readable by the lobby account. Both servers must
use their service directories as working directories. Live proxy admission still
checks the configured gate during server switches.

PolderLinkProxy displays per-server arrivals for staff with polderlink.staff.
For example: lpv group admin permission set polderlink.staff true
Client brand is client-reported. The launcher field is Unknown when unidentified.
PolderLinkLobby supplies lobby status, transfers, session IDs and read-only SMP
statistics. The SMP database stays owned by PolderCore. Independent settings and
commands are documented in docs/README.md and docs/PAPER-26.3.md. Pack images,
sounds and spawn routing must be reviewed in a Minecraft client on the actual map.
On new installs set lobby spawn/waypoints before enabling cinematic automation.

Full backup: BACKUP.bat "G:\Documenten\Poldersmp" "F:\Backup\Polder-before.zip"
Restore: RESTORE.bat "G:\Restored-PolderSMP" "F:\Backup\Polder-before.zip"
Use a new restore directory and keep backups private; they include local secrets.
The backup destination parent must exist. Never run two copies on the same ports.
For managed Nether setup and reset rehearsal see maintenance/README.md. The live
world is never selected or deleted by INSTALL. Rehearse on a copy before activation.

Runtime checks: join via Velocity, inspect /lobby, transfer while open, lock and
retry from an ordinary account. Confirm /stats on SMP and the lobby player profile.
Exercise a weapon, trim, bounty payout, crate, vault, King contest, alliance and
world event with test accounts. Reconnect using Prism/Fabric and inspect the staff
notice. Restart all services and verify the same inventories, balances and lock.
