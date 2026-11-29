# PolderCore - Complete Custom SMP Plugin

Create a complete, professional custom Minecraft Paper plugin called **PolderCore** for my server PolderSMP.

This plugin should combine multiple custom gameplay systems into one modular plugin.

## SERVER INFORMATION
- Server: PolderSMP
- Software: Paper
- Minecraft version: 26.3
- Java: Use the version required by the target Paper release.
- Build system: Maven
- Plugin name: PolderCore
- No paid dependencies.
- Keep everything configurable.

IMPORTANT: I am a beginner at programming. Generate every required file with complete working code. Do not give me snippets or pseudocode.

# 1. BOUNTY SYSTEM

Players can place bounties on other players.

Features:
- `/bounty <player> <amount>` places a bounty.
- `/bounties` displays all active bounties.
- `/bounty top` displays the highest bounty targets.
- Reward the player who kills the target.
- Remove completed bounties automatically.
- Prevent players from claiming their own bounties.
- Prevent easy farming through repeated kills between the same players.
- Create a clean GUI showing targets and rewards.

# 2. KING OF THE SMP

Create a weekly King of the SMP competition.

Features:
- Weekly PvP competition.
- Players fight to become King.
- Custom King title and TAB prefix.
- King receives configurable rewards.
- Display current King in a GUI.
- Broadcast when a new King is crowned.
- Automatically track wins.
- Include a configurable competition arena.
- Allow administrators to start and end competitions.

Commands:
- `/king`
- `/king top`
- `/king start`
- `/king end`

# 3. SECRET VAULTS

Random secret vaults spawn around the survival world.

Features:
- Random locations.
- Rare loot.
- Custom loot tables.
- Configurable spawn intervals.
- Announce discoveries to players.
- Add special particles and sounds.
- Make vaults difficult to find.
- Prevent multiple players from exploiting the same vault.
- Add different vault rarities.

Commands:
- `/vault`
- `/vaultadmin spawn`
- `/vaultadmin remove`

# 4. LEGENDARY WEAPONS

Create five custom legendary weapons.

### Lightning Blade
- Chance to strike lightning when attacking.
- Cooldown.

### Shadow Dagger
- Short dash ability.
- Special particles.

### Titan Hammer
- Powerful knockback.
- Ground slam ability.

### Frostbite Sword
- Chance to slow enemies.
- Ice particles.

### Soul Reaper
- Gain a small amount of health after killing an enemy.
- Cooldown.

Features:
- Custom names and lore.
- Custom crafting or discovery methods.
- Rarity system.
- Ability cooldowns.
- Special activation sounds and particles.
- Admin give commands.
- Prevent ability stacking exploits.

Commands:
- `/weapons`
- `/weaponinfo`
- `/weaponadmin give`

# 5. RANDOM WORLD EVENTS

Create random events that happen throughout the survival world.

Events:

### Meteor Crash
A meteor crashes at random coordinates.
Players can collect rare meteor materials.

### Supply Drop
A supply chest spawns in the wilderness.
Players compete to claim its loot.

### World Boss
A powerful custom boss spawns.
Players cooperate or compete to defeat it.

### Treasure Ship
A treasure ship location appears with rare rewards.

### Ancient Dungeon
A temporary dungeon appears with enemies and loot.

Features:
- Configurable event intervals.
- Random event selection.
- Broadcast announcements.
- Coordinates shown in chat.
- Custom event rewards.
- Particle effects.
- Sound effects.
- Event cooldowns.
- Prevent events from spawning in protected or dangerous locations.

Commands:
- `/events`
- `/eventadmin start <event>`
- `/eventadmin stop`
- `/eventadmin reload`

# 6. LEGENDARY ARMOR TRIMS

Include the complete PolderArmor system.

Features:
- Every vanilla armor trim pattern has an individual ability.
- Matching 2-piece sets activate bonuses.
- Matching 4-piece sets activate powerful bonuses.
- Nether King Set.
- Ocean Guardian Set.
- Shadow Assassin Set.
- Nature's Wrath Set.
- Cooldowns.
- Particles and sounds.
- Custom armor GUI.
- Armor collection system.
- Configurable ability balancing.

# 7. GLOBAL LEADERBOARDS

Create leaderboards for:
- Most kills.
- Highest kill streak.
- Highest bounty.
- Most event wins.
- Most vaults discovered.
- King of the SMP wins.
- Legendary weapons discovered.
- Armor trims collected.

Commands:
- `/leaderboard`
- `/stats`
- `/stats <player>`

# 8. GUI DESIGN

Every system should have a polished inventory GUI.

Use:
- Consistent PolderSMP branding.
- Colored item names.
- Custom item lore.
- Rarity colors.
- Back buttons.
- Pagination where needed.
- Clear descriptions.
- No ugly default-looking menus.

# 9. ADMIN SYSTEM

Create an admin command system.

Commands:
- `/poldercore reload`
- `/poldercore info`
- `/poldercore version`
- `/poldercore debug`

Administrators must be able to:
- Start and stop events.
- Spawn vaults.
- Give legendary weapons.
- Manage bounties.
- Manage the King competition.
- Configure rewards.

Use proper permissions.

# 10. CONFIGURATION

Create separate configuration files:

- config.yml
- bounties.yml
- king.yml
- vaults.yml
- weapons.yml
- events.yml
- armor.yml
- messages.yml

Everything should be configurable without editing Java code.

# 11. DATA STORAGE

Use SQLite for persistent player data.

Save:
- Player statistics.
- Bounties.
- King history.
- Event wins.
- Discovered vaults.
- Weapon discoveries.
- Armor collections.

Data must survive server restarts.

# 12. TECHNICAL REQUIREMENTS

- Modular Java architecture.
- Maven build.
- Correct Paper API compatibility.
- Proper event listeners.
- Efficient scheduled tasks.
- Avoid unnecessary repeating tasks.
- Safe database operations.
- Proper cooldown management.
- No memory leaks.
- No console spam.
- No duplicate rewards.
- No exploits.
- Proper permission checks.
- Support server restarts.

# 13. PROJECT STRUCTURE

Create separate packages:

- core
- bounty
- king
- vault
- weapons
- events
- armor
- leaderboard
- gui
- commands
- database
- listeners
- config
- utilities

Each module must be independent but able to communicate with PolderCore.

# 14. DEVELOPMENT RULES

I am a beginner, so:

1. Generate the entire project.
2. Create all required files.
3. Include complete working code.
4. Never provide incomplete snippets.
5. Do not leave TODOs.
6. Make sure everything compiles.
7. Test and fix compilation errors.
8. Include a README with installation instructions.
9. Explain how to build the JAR.
10. Explain exactly where to install it.
11. Explain all commands and permissions.
12. Make sure disabling one module does not break another.

If a feature is unsupported by the actual Paper API, find a working alternative.

FINAL GOAL:

Create a fully working custom SMP experience for PolderSMP, with unique gameplay, PvP competition, exploration, progression, legendary items and world events.

Make it feel like a professionally developed Minecraft server, not a collection of random plugins.