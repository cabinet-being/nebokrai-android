# Небокрай — Android launcher (unofficial modified version of Zalith Launcher 2)

Fork of [Zalith Launcher 2](https://github.com/ZalithLauncher/ZalithLauncher2) 2.9.3 (GPL-3.0 with §7 terms, see
README_EN_US.md "License"). Purpose: one-tap play on the Nebokrai Cobblemon server (nebokrai.org) from Android.
The player logs in (Google or nebokrai.org password), presses «Грати»; the launcher syncs the server's modpack
from a manifest and starts the game straight into the server. No modpack import, no version management.

## License obligations (do not break)
- Name never contains "ZalithLauncher"/"ZL". App name «Небокрай», `launcher_name=Nebokrai`.
- The main screen shows a visible line «Неофіційна модифікована версія Zalith Launcher» (uk/en/ru strings),
  the About/License screen stays reachable from settings with all upstream copyright notices.
- Never bundle upstream's User Agreement / Privacy Policy (`fetchLegalDocs` stays unconfigured).
- Source of every APK we distribute is public in this repository.

## Upstream policy
- Branch `nebokrai` on top of an upstream release tag; remote `upstream`. Keep upstream package
  `com.movtery.zalithlauncher` as is; our code lives in `ZalithLauncher/src/main/java/org/nebokrai/launcher/`.
- Touch upstream files minimally and mark each change with a `// NEBOKRAI:` comment so rebases are easy.

## Server contracts (backend lives in the server monorepo)
`SITE` = `https://nebokrai.org` (BuildConfig field; debug builds may override, e.g. `http://10.0.2.2:8090`).
- Yggdrasil root: `{SITE}/yggdrasil` (authlib-injector, `/authserver/authenticate|validate|refresh`).
- OAuth (RFC 8252 + PKCE S256), redirect URI exactly `org.nebokrai.launcher:/oauth`:
  1. `GET {SITE}/api/v1/oauth/config` → `{"google": bool, ...}` (hide the Google button if false).
  2. Open in a Custom Tab: `{SITE}/api/v1/oauth/google/start?mode=launcher&redirect_uri=org.nebokrai.launcher:/oauth
     &state=<random>&code_challenge=<b64url(sha256(verifier))>&code_challenge_method=S256&lang=<uk|en|ru>`.
  3. Browser returns `org.nebokrai.launcher:/oauth?code=…&state=…` (or `?error=…&state=…`); check state.
  4. `POST {SITE}/api/v1/oauth/launcher/token` JSON `{code, code_verifier, redirect_uri, client_token}` →
     Yggdrasil session (`accessToken`, `clientToken`, `selectedProfile{id,name}`) or `{"needsName": true,
     "ticket": …, "suggested": …}` → name screen → `POST {SITE}/api/v1/oauth/google/complete`
     `{ticket, username, client_token[, password]}` → session.
  Exact field names: see the server monorepo `crates/launcher-core/src/oauth.rs` (reference client).
- Pack: `{SITE}/pack/mobile/manifest.json` = `{format:1, minecraft, loader:"neoforge", loader_version,
  files:[{path, size, blake3, policy:"managed"|"once"}]}`; file bytes at `{SITE}/pack/files/<blake3>`.
- Game server: `nebokrai.org:25565` (BuildConfig `SERVER`), joined via `--quickPlayMultiplayer`.
- The server kicks clients whose mod jars are not on its allow-list → the instance's `mods/` must hold exactly the
  manifest's jars.

## Sync rules (port of `crates/launcher-core/src/sync.rs`, Server mode)
Instance = upstream version `Nebokrai` (isolated: game dir `versions/Nebokrai/`).
- `managed`: download when missing or blake3 differs; `once`: only when missing.
- Paths that we installed earlier (state file) and that left the manifest are deleted.
- Unknown `*.jar` in `mods/` → moved to `mods-disabled/` (never deleted).
- State `versions/Nebokrai/.launcher/state.json`: installed paths + `path → [size, mtimeNs, blake3]` cache.
- Reject manifest paths that are absolute or contain `..`. Verify blake3 of every download
  (Apache Commons Codec `Blake3`, already a dependency); write to `.part`, then rename.
- Parallel downloads (4), progress = bytes. Warn before >50 MB on mobile data.

## Game install
If version `Nebokrai` is missing, or its NeoForge version ≠ manifest `loader_version`: install vanilla
`minecraft` + NeoForge `loader_version` through upstream `GameInstaller` (customVersionName `Nebokrai`).
Then `VersionConfig`: isolation on, `renderer` = user choice (default MobileGlues
`acaf8100-bbaf-4d68-b30d-38bf42fcd640`), `ramAllocation` = user choice, `serverIp` = `SERVER`.

## UI (Compose, upstream theme components where convenient)
- Login: «Увійти через Google», nick + password form (nebokrai.org account), link «Зареєструватися» → `{SITE}`.
- Home: our background/logo, account chip (nick, «Вийти»), big «Грати» with stage + progress
  (перевірка пака → завантаження N/M МБ → встановлення NeoForge → запуск), server online status optional.
- Settings: RAM slider (upstream limits), renderer picker (upstream renderer list, only compatible ones),
  «Ліцензії та автори» (upstream License/About screen), version.
- Hidden: downloads/catalogs, versions manager, Terracotta, file manager, control editor entry (in-game control
  layout editing stays available inside the game screen), Microsoft/offline accounts, upgrade check, sponsors, pets.
- Languages: uk (default `values/` stays upstream English; add `values-uk`), en, ru for all our strings; uk for
  upstream strings the player sees in-game and on launch errors.

## Stage 2 map (our code: `ZalithLauncher/src/main/java/org/nebokrai/launcher/`)
- `Nebokrai.kt` constants (SITE/SERVER from BuildConfig, redirect URI, renderer default).
- `auth/`: `NebokraiAuthApi` (Yggdrasil + Google endpoints), `GoogleLogin` (PKCE, Custom Tab, state check),
  `OAuthRedirectActivity` + `OAuthBridge` (browser redirect -> waiting coroutine), `NebokraiSession` (our `Account`,
  sign-in/out, "session expired" notice).
- `pack/`: `PackPlan.kt` (pure planner, unit-tested), `PackSync.kt` (OkHttp, 4 parallel, blake3, `.part`, state file).
- `game/GameSetup.kt`: install/reinstall `versions/Nebokrai` through upstream `GameInstaller`, apply `VersionConfig`.
- `ui/`: `NebokraiViewModel` (login + play pipeline, activity-scoped), `LoginScreen`, `HomeScreen`,
  `NebokraiSettingsScreen`, `NebokraiTheme` (palette/fonts from `branding/`).
- Our strings: `res/values{,-uk,-ru}/nebokrai_strings.xml`; uk for upstream strings: `values-uk/nebokrai_upstream_uk.xml`.
- Upstream edits are marked `// NEBOKRAI:` (MainScreen start route + TopBar, GameLaunchFlow expiry, LauncherElements relogin,
  MainActivity, AboutInfoScreen, SettingsScreen, NestedNavKey/NormalNavKey, manifest, themes).
