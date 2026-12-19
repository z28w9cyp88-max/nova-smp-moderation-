# Build the Nova SMP plugin using only your phone

You do not need a PC. GitHub Actions can compile the plugin in the cloud.

## Easiest route (GitHub website)
1. Open https://github.com in Safari/Chrome and sign in (create a free account if needed).
2. Create a new repository named `NovaSMPModeration`.
3. Upload the project files while preserving their folders. The required files are `pom.xml`, `src/main/java/...`, `src/main/resources/...`, and `.github/workflows/build.yml`.
4. Commit the upload to the `main` branch.
5. Open the repository's **Actions** tab. Select **Build Nova SMP Moderation** and tap **Run workflow** if it has not started automatically.
6. Wait for the run to finish with a green check.
7. Open that successful run, scroll to **Artifacts**, and download `NovaSMPModeration-JAR`.
8. Unzip the downloaded artifact on your phone. The plugin JAR is inside.

## Important
- This workflow builds the source with Java 21 and Maven in GitHub's cloud; no local computer is needed.
- Install the resulting JAR in the server host's `plugins` folder, alongside the Simple Voice Chat Bukkit/Paper plugin, then restart the server.
- The JAR must be tested on a backup/staging server before use on a live server.
