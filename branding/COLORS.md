# Небокрай Android — colours and fonts

Source of truth: `launcher/src/tokens.css` of the server monorepo (same palette as the PC launcher and the site).
The UI is dark glass over painted sky art: use a **dark** Material colour scheme.

## Compose colour scheme (hex)

| Role | Colour | Token | Use |
|---|---|---|---|
| primary | `#E5484D` | `--nk-red` | «Грати» button, active states (capsule red) |
| onPrimary | `#FFFFFF` | `--on-accent` | text on the red button |
| primaryContainer | `#A92F3A` | `--nk-red-deep` | pressed / tonal red |
| onPrimaryContainer | `#FFE3E3` | derived | |
| secondary | `#F2C43C` | `--nk-gold` | rewards, highlights, secondary actions (sky-gem gold) |
| onSecondary | `#2A1B03` | `--on-gold` | text on gold |
| tertiary | `#7CD4FF` | `--nk-sky` | links, info, focus ring |
| onTertiary | `#0F1222` | `--bg` | |
| background | `#0F1222` | `--bg` | screen base under the painted art |
| onBackground | `#F4F1EA` | `--text` | |
| surface | `#181C30` | `--panel` | cards, dialogs, bars |
| onSurface | `#F4F1EA` | `--text` | main text (cream) |
| surfaceVariant / surfaceContainerHigh | `#20253C` | `--panel-2` | raised cards, inputs |
| surfaceContainerHighest | `#2A3050` | `--panel-3` | chips, hover |
| onSurfaceVariant | `#CFD1E2` | `--text-2` | secondary text |
| outline | `#6D7494` | `--faint` | |
| outlineVariant | `#FFFFFF` at 10 % alpha (`#1AFFFFFF`) | `--line` | hairlines on glass |
| error | `#FF6B70` | `--error` | |
| onError | `#2A0A0C` | derived | |
| success (extra) | `#3ECF8E` | `--ok` | |
| warning (extra) | `#F5A524` | `--warn` | |
| scrim | `#8F080A16` (62 % of `#080A16`) | `--scrim` | |

Glass panels over the background art: fill `#22274A` (66 %) → `#111426` (74 %) vertical gradient, 1 dp border `#1CFFFFFF`
(`--glass-bg`, `--glass-border`). Red glow under the main button: `#E5484D` at 45 %, blur ~16 dp.

Brand extras: cream `#FBF7EE`, ink `#151826`, grass `#55B947`, earth `#87583A`, dusk violet `#3C3478`, dusk rose `#E2737A`,
dusk peach `#FFAB6E`, sky deep `#2A63C4`.
Radii: 8 / 12 / 18 / 26 dp, buttons fully rounded (pill).

Icon backdrop gradient (top → bottom): `#1C2452`, `#3D63B8`, `#8FC9F2`, `#FFD9A6`.

## Fonts (SIL OFL 1.1, Latin + Cyrillic incl. ґ є і ї)

Brand fonts of the PC launcher/site, converted from the bundled variable woff2 into static TTFs (Android cannot read woff2):
`fonts/` → copy into `res/font/` (names are already lowercase, `a-z_`).

| Role | File | Weight |
|---|---|---|
| Display: titles, buttons, numbers (**«Грати»**) | `unbounded_extrabold.ttf` | 800 |
| Display, smaller headings | `unbounded_semibold.ttf` | 600 |
| Body text | `nunito_medium.ttf` | 500 |
| Body emphasis, labels | `nunito_bold.ttf` | 700 |
| Strong labels | `nunito_extrabold.ttf` | 800 |

Licence: Unbounded — The Unbounded Project Authors (https://github.com/googlefonts/unbounded), `fonts/OFL-Unbounded.txt`;
Nunito — The Nunito Project Authors (https://github.com/googlefonts/nunito), `fonts/OFL-Nunito.txt`.
Ship both OFL texts in the app's licences screen. Unbounded is the display face, the wordmark letters in the logo are outlines of it.
Type scale (tokens, sp): 12 / 13 / 15 (body) / 18 / 22 / 28 / 36 / 48 (hero).

## Using the resources

- `res/mipmap-anydpi-v26/ic_launcher*.xml` reference `@drawable/ic_launcher_background|foreground|monochrome`
  (PNG per density in `res/drawable-*dpi/`). Upstream's `@color/ic_launcher_background` is then unused.
- Home screen: `@drawable/nebokrai_bg` (2400×1080, `ContentScale.Crop`, anchor `CenterEnd` so the castle stays visible;
  the left ~45 % and the bottom are darkened and blurred for the logo, text and the main button),
  `@drawable/nebokrai_logo` (1200×225, cream wordmark, for dark backgrounds).
