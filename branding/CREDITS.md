# Branding assets — origin and licences

All art is derived from the Nebokrai brand of the PC launcher / site (server monorepo `launcher/src/assets`, `CREDITS.md` there).

| Asset | Origin | Licence |
|---|---|---|
| `res/drawable-*/ic_launcher_{foreground,monochrome,background}.png`, `res/mipmap-*/ic_launcher*.png`, `ic_launcher-playstore.png` | TimCixo's icon of 2026-12-26, redrawn as vector in `tools/brand_icon.py` of the server monorepo; rasterised by `gen_branding.py` | project's own |
| `res/drawable-nodpi/nebokrai_bg.webp` | Own work: `bg-day.webp` + `clouds-day-*.webp` (procedurally painted by `tools/gen_launcher_art.py`), cropped, blurred and darkened by `gen_branding.py` | project's own |
| `res/drawable-nodpi/nebokrai_logo.png` | Own work: `brand/logo-cyr-light.svg` (wordmark = outlines of Unbounded ExtraBold, OFL) | project's own |
| `fonts/unbounded_*.ttf`, `fonts/OFL-Unbounded.txt` | Unbounded by The Unbounded Project Authors, https://github.com/googlefonts/unbounded — static instances cut from the bundled variable font with fontTools | SIL OFL 1.1 |
| `fonts/nunito_*.ttf`, `fonts/OFL-Nunito.txt` | Nunito by The Nunito Project Authors, https://github.com/googlefonts/nunito — static instances cut from the bundled variable font with fontTools | SIL OFL 1.1 |
| `preview.png` | Contact sheet made by `gen_branding.py` | project's own |

No Pokémon / Nintendo / Game Freak / Cobblemon / Mojang artwork, logos or fonts are used.
Regenerate: `python3 gen_branding.py` (needs PIL, fontTools + brotli, google-chrome; reads the server monorepo path via `--server`).
