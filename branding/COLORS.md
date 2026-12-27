# Небокрай Android — colours and fonts

Source of truth: `launcher/src/tokens.css` of the server monorepo (same palette as the PC launcher and the site).
The UI is dark glass over painted sky art: use a **dark** Material colour scheme.

## Compose colour scheme (hex)

| Role | Colour | Token | Use |
|---|---|---|---|
| primary | `#68C3FC` | `--nk-sky` | «Грати» button, active states (the sky slab of the icon) |
| onPrimary | `#1F1528` | `--on-accent` | text on the sky-blue button |
| primaryContainer | `#24496B` | derived | busy and disabled buttons |
| onPrimaryContainer | `#C2E7FB` | derived | |
| secondary | `#93C72D` | leaf of the icon | highlights |
| onSecondary | `#1F1528` | `--on-accent` | text on the leaf green |
| tertiary | `#8FD4FF` | sky, lighter | links, info, focus ring |
| onTertiary | `#15101D` | `--bg` | |
| background | `#15101D` | `--bg` | screen base under the painted art |
| onBackground | `#F1EFFC` | `--text` | |
| surface | `#211830` | `--panel` | cards, dialogs, bars |
| onSurface | `#F1EFFC` | `--text` | main text (snow) |
| surfaceVariant / surfaceContainerHigh | `#2B203D` | `--panel-2` | raised cards, inputs |
| surfaceContainerHighest | `#392C50` | `--panel-3` | chips, hover |
| onSurfaceVariant | `#D3CDE4` | `--text-2` | secondary text |
| outline | `#8A80A3` | `--faint` | |
| outlineVariant | `#FFFFFF` at 10 % alpha (`#1AFFFFFF`) | `--line` | hairlines on glass |
| error | `#FF6B70` | `--error` | |
| onError | `#2A0A0C` | derived | |
| success (extra) | `#8CCF45` | `--ok` | |
| warning (extra) | `#F5B84A` | `--warn` | |
| scrim | `#8F080A16` (62 % of `#080A16`) | `--scrim` | |

Glass panels over the background art: fill `#382A54` (66 %) → `#1A1226` (74 %) vertical gradient, 1 dp border `#1CFFFFFF`
(`--glass-bg`, `--glass-border`). Glow under the main button: `#68C3FC` at 45 %, blur ~16 dp.

Icon: tile `#1F1528`, sky `#68C3FC` / `#338DCD`, island `#EDEBFB` / `#BFBDDC`, moss `#93C72D` / `#70A41E`.
Radii: 8 / 12 / 18 / 26 dp, buttons 14 to 16 dp; the main one is a slab with a light upper edge and a 5 dp `#338DCD` side.

Icon backdrop: flat `#1F1528`, the same as the tile.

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
  `@drawable/nebokrai_logo` (1200 px wide, light wordmark, for dark backgrounds).
