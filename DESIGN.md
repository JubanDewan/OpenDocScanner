# OpenDoc Scanner — Design System Direction (`DESIGN.md`)

Reading this as: Offline-first Android document scanner and PDF workstation for daily and professional use, in an Editorial Minimalist (Slate-Indigo and Warm Paper) Material 3 style, dial ENERGY 1 / RHYTHM 2 / MOTION 1.

## Identity & Mode
- **Surface Mode:** Operate (utility-first precision). The scanned paper page is the hero; chrome stays calm, legible, and fast.
- **Visual Motif:** 4-corner document scan reticle paired with warm paper surfaces (`#F7F5F0`) in Light mode and deep ink slate (`#11141B`) in Dark mode.
- **Active Palette Cap:** 2 core hues (Warm Paper / Ink Slate neutral base + Slate-Indigo brand `#3B4F8C` / `#8FA4E6`) plus 1 focal accent (Terracotta `#C45D35` / `#E07A52`) reserved for primary capture trigger, active crop corners, and explicit attention moments.

## Three-Layer Tokens
1. **Primitive (`OpenDocPrimitiveColors`):** Raw hex values for Paper, Ink, SlateIndigo, Terracotta, Emerald, and Crimson ramps.
2. **Semantic (`OpenDocColors`):** Light and Dark surface/content/outline/status roles verified at >= 4.5:1 WCAG AA contrast for normal text and >= 3:1 for large text and UI controls.
3. **Component (`OpenDocDimens`, `OpenDocRadii`, `OpenDocMotion`):**
   - Radii hierarchy: Document cards `12dp`, buttons and filter chips `10dp`, search inputs `12dp`, modal sheets `20dp` (no uniform pill default).
   - Touch target floor: `48dp` minimum on all interactive controls.
   - Elevation: hairline structural borders (`1dp`) by default; soft shadow only on floating capture shutter and overlay menus.
   - Motion: `180ms` fast-out-slow-in transitions for state feedback only; zero endless pulse animations.

## Typography
- **Primary UI (`Plus Jakarta Sans`, OFL):** Geometric-humanist proportions chosen for clean optical legibility across dense filenames, folder trees, and compact filter labels.
- **Technical Data (`JetBrains Mono`, OFL):** Used exclusively for file sizes, DPI, page dimensions (mm/in/pt), LAN IP addresses, and raw QR payloads with tabular numerals (`tnum`). Never used as decorative headings.

## Iconography & Copywriting
- **Icons:** Custom Android Vector Drawables (`24dp`, `2dp` uniform stroke) crafted for document capture, perspective crop, PDF manipulation, OCR, signatures, and local transfer. Zero borrowed brand assets, zero generic sparkle/magic/robot glyphs.
- **Copy:** Action-specific labels (for example, "Scan document", "Export clean PDF", "Import from gallery"), zero buzzwords, zero em dashes, zero decorative emoji, and explicit empty/loading/error states stating cause and next step.
