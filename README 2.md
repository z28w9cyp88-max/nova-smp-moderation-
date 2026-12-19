# Nova SMP Moderation

A Paper 1.21.11 moderation plugin with MiniMessage purple-gradient branding and Simple Voice Chat speaking-permission mutes.

## Requirements
- Paper 1.21.11 (Java 21)
- Simple Voice Chat **Bukkit/Paper plugin** installed on the server
- Players who use voice chat need the Simple Voice Chat client mod
- Maven to build the plugin

> Simple Voice Chat does not support hybrid servers. Use Paper with plugins, not a hybrid plugin+mod server. Voice mute works by setting the player's Bukkit permission `voicechat.speak` to false through a permission attachment.

## Build
Run from this folder:

```bash
mvn clean package
```

The plugin JAR will be at `target/nova-moderation-1.0.0.jar`.

## Install
1. Build the JAR, or obtain the compiled JAR from your build environment.
2. Put `nova-moderation-1.0.0.jar` in the server's `plugins` folder.
3. Make sure Simple Voice Chat's Bukkit/Paper plugin is also in `plugins`.
4. Restart the server.
5. Configure staff rank permissions in `plugins/NovaModeration/config.yml` and assign the permission nodes with your permissions manager.

## Commands
- `/kick <player> <reason>`
- `/ban <player> <reason>`
- `/tempban <player> <duration> <reason>`
- `/unban <player>`
- `/mute <player> <reason>`
- `/tempmute <player> <duration> <reason>`
- `/unmute <player>`
- `/vcmute <player> <reason>`
- `/vcunmute <player>`
- `/staffchat <message>` (alias `/sc`)
- `/history <player>`

Duration examples: `30m`, `2h`, `7d`, `1w`.

## Permissions
- `nova.staff.*` — all staff commands
- `nova.staff.kick`
- `nova.staff.ban`
- `nova.staff.mute`
- `nova.staff.voice`
- `nova.staff.chat`
- `nova.staff.history`

Rank protection: operators have weight 100. Configure `nova.rank.helper`, `nova.rank.mod`, `nova.rank.admin`, and `nova.rank.owner` weights in config. A player cannot punish another player with an equal or higher configured rank. Console can always moderate.

## Notes
- Data is stored in `plugins/NovaModeration/data.yml`.
- This source project is provided; it is not a precompiled JAR. Build it with Maven as above.
- Review/test on a staging server before using on a live server. For full offline-player punishment support, use UUID-based name resolution and a dedicated punishment database; this starter version requires the target to be online for kick/ban/mute commands.
