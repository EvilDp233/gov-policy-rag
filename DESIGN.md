---
name: GovPolicyRAG
description: Soft storybook cartoon & tactile stationery workbench for policy compliance Q&A, contract risk review, and security auditing ("奶油手账绘本 · Soft Storybook & Tactile Pastel").
colors:
  canvas-peach-cream: "#fcf3e6"
  canvas-dot: "#e6d2bc"
  surface-milk: "#fffdf9"
  surface-warm-tint: "#fff8ee"
  surface-mint-well: "#e5f6ec"
  surface-butter-well: "#fff4d1"
  surface-peach-well: "#ffede0"
  surface-lavender-well: "#f2ebff"
  surface-sky-well: "#e8f1ff"
  surface-rose-well: "#ffeceb"
  ink-cocoa: "#3d2c22"
  ink-latte: "#7a6355"
  ink-oat: "#a58d7d"
  border-caramel: "#efe0cc"
  border-toasted: "#e0c8ab"
  coral-terracotta: "#df6a45"
  coral-pressed: "#c55431"
  coral-cushion: "#b84b2a"
  honey-butter: "#fce7ae"
  honey-ink: "#8a5a10"
  mint-matcha: "#1f825a"
  lavender-plum: "#6e4bb0"
  sky-blueberry: "#3466bd"
  berry-rose: "#c9443e"
typography:
  display:
    fontFamily: "'PingFang SC', 'HarmonyOS Sans SC', 'Microsoft YaHei UI', 'Hiragino Sans GB', sans-serif"
    fontSize: "1.625rem"
    fontWeight: 800
    lineHeight: 1.3
    letterSpacing: "0.01em"
  heading:
    fontFamily: "'PingFang SC', 'HarmonyOS Sans SC', 'Microsoft YaHei UI', 'Hiragino Sans GB', sans-serif"
    fontSize: "1rem"
    fontWeight: 700
    lineHeight: 1.4
  body:
    fontFamily: "'PingFang SC', 'HarmonyOS Sans SC', 'Microsoft YaHei UI', 'Hiragino Sans GB', sans-serif"
    fontSize: "0.875rem"
    fontWeight: 400
    lineHeight: 1.7
  mono:
    fontFamily: "'Cascadia Mono', 'JetBrains Mono', Consolas, monospace"
    fontSize: "0.75rem"
    fontWeight: 500
    lineHeight: 1.45
rounded:
  sm: "10px"
  md: "16px"
  lg: "22px"
  pill: "999px"
spacing:
  xs: "6px"
  sm: "10px"
  md: "16px"
  lg: "22px"
  xl: "28px"
components:
  button-primary:
    backgroundColor: "{colors.coral-terracotta}"
    textColor: "{colors.surface-milk}"
    rounded: "{rounded.pill}"
    padding: "9px 20px"
  button-primary-hover:
    backgroundColor: "{colors.coral-pressed}"
  button-butter:
    backgroundColor: "{colors.honey-butter}"
    textColor: "{colors.honey-ink}"
    rounded: "{rounded.pill}"
    padding: "9px 18px"
  card-stationery:
    backgroundColor: "{colors.surface-milk}"
    textColor: "{colors.ink-cocoa}"
    rounded: "{rounded.lg}"
    padding: "20px"
---

# Design System: GovPolicyRAG

## Overview

**Creative North Star: "奶油手账绘本 · Soft Storybook & Tactile Pastel"**

Inspired by warm illustrated stationery workbenches (combining the user's storybook peach-cream reference with curated warm tactile craft from `awesome-design-md`: Clay, Claude, and Replit), GovPolicyRAG replaces rigid corporate dashboards with a **soft, warm, springy, and genuinely tactile human-computer interface**.

Every workspace rests on a sunlit peach-cream dotted notebook canvas (`#FCF3E6`), populated by plush rounded milky-white cards (`20-22px` radius) bordered in warm caramel (`#EFE0CC`) with gentle 3D cushion shadows. Primary actions use inviting terracotta coral pills (`#DF6A45`) paired with buttercream honey secondary pills (`#FCE7AE`) and soft pastel wells (mint matcha, peach apricot, lavender milk, sky blueberry) that make dense compliance workflows feel effortless, calm, and joyful to operate.

**Key Characteristics:**
- Sunlit peach-cream dotted notebook ground (`#FCF3E6` + subtle `#E6D2BC` radial polka grid).
- Plush rounded stationery cards (`20px` radius) with warm caramel borders (`1.5px solid #EFE0CC`) and velvety layered shadows.
- Real tactile HCI interaction physics: spring hover lift (`cubic-bezier(0.34, 1.56, 0.64, 1)`), 3D soft-cushion button depression on click (`translateY(2px)`), and warm glowing focus halos.
- Soft pastel semantic wells (mint `#E5F6EC`, butter `#FFF4D1`, peach `#FFEDE0`, lavender `#F2EBFF`, rose `#FFECEB`) paired with warm cocoa-espresso text (`#3D2C22` / `#7A6355`)—never harsh cold black or sterile gray.
- Playful clay-3D tilted brand emblem with golden four-point sparkles and airy light cream navigation sidebar.

## Multi-Theme Modes (3-Way Live Switcher)

To suit long-session enterprise web usage as well as showcase demos, GovPolicyRAG ships with a zero-FOUC **3-Mode Theme Switcher** (`ThemeSwitcher.vue` in Topbar & Login page, persisted via Pinia `useThemeStore` under `localStorage['govrag_ui_theme']`, applied to `html[data-theme="<mode>"]` before mount):

| Mode | Label | Aesthetic Direction | Canvas & Surface | Primary Accent | Best For |
| --- | --- | --- | --- | --- | --- |
| `clean` *(default)* | **浅色** (Clean Light) | Minimal monochrome-slate web workbench (Notion/Claude clarity) | `#F5F7FA` flat canvas, `#FFFFFF` `14px` cards, subtle `1px` borders, zero polka dots | `#254673` restrained slate-indigo, `8px` standard web buttons | Daily reading, enterprise demos, low visual distraction |
| `dark` | **深色** (Eye-Care Dark) | Low-glare slate-charcoal dark mode with native Element Plus dark CSS vars (`html.dark`) | `#12151B` deep ground, `#191E27` cards, `#2A3241` borders, `#E4E9F2` warm off-white ink | `#6098D8` calm blue-teal + desaturated semantic tints | Nighttime / extended reading without harsh white glare |
| `storybook` | **绘本** (Storybook Pastel) | Warm "奶油手账绘本" tactile stationery workbench detailed below | `#FCF3E6` dotted notebook canvas, `#FFFDF9` `20-22px` plush cards, caramel borders | `#DF6A45` coral terracotta + `#FCE7AE` honey-butter 3D pills | Warm, friendly, high-delight interactive showcase |

All ECharts visualizations (`DashboardView.vue`, `EvaluationView.vue`) observe `theme.mode` and re-render cleanly with `setOption(option, true)` so legends, rings, tooltips, and gridlines always match the active theme with WCAG AA contrast.

## Colors

Warm, storybook-soft, pastel-coded, and high-contrast against roasted cocoa ink (`#3D2C22`).

### Primary & Action
- **Coral Terracotta** (`#DF6A45`, hover `#C55431`, cushion shadow `#B84B2A`): Primary pill buttons, active badges, user chat bubbles, and primary progress gradients.
- **Honey Buttercream** (`#FCE7AE`, text `#8A5A10`, border `#F0CF7E`): Friendly secondary CTA pills ("应用模板", quick actions, warm highlight tags).

### Pastel Semantic Surfaces
- **Mint Matcha** (`#E5F6EC` fill / `#1F825A` ink / `#BBE7CE` border): Completed status, `PUBLIC` clearance, RBAC cache hits, healthy AI telemetry, and soft content preview wells.
- **Peach Apricot** (`#FFEDE0` fill / `#B55025` ink / `#F6CBAE` border): `INTERNAL` clearance, active focus accent, and medium notices.
- **Butter Yellow** (`#FFF4D1` fill / `#93600D` ink / `#F2DA91` border): PII desensitization notices, thinking level badges, and guidance callouts.
- **Lavender Milk** (`#F2EBFF` fill / `#6E4BB0` ink / `#D9C6FA` border): AI semantic reasoning traces and deep-review badges.
- **Strawberry Rose** (`#FFECEB` fill / `#C9443E` ink / `#F5C1BD` border): `CONFIDENTIAL` clearance, high-risk contract redlines, RBAC blocks, and clear/destructive pills.

### Neutrals
- **Peach Cream Canvas** (`#FCF3E6`): Global dotted notebook backdrop.
- **Milky Paper** (`#FFFDF9`): Elevated stationery cards, sidebar, modals, and drawers.
- **Warm Tint Surface** (`#FFF8EE`): Toolbars, table headers, subtle input wells, and hover rows.
- **Cocoa Ink Scale**: `#3D2C22` (primary), `#7A6355` (secondary), `#A58D7D` (muted metadata).

## Typography

Friendly rounded-feeling Chinese UI sans (`'PingFang SC', 'HarmonyOS Sans SC', 'Microsoft YaHei UI', 'Hiragino Sans GB', sans-serif`) paired with crisp monospace (`'Cascadia Mono', 'JetBrains Mono', Consolas, monospace`) strictly for TraceIds, DocCodes, and tabular metrics (`font-variant-numeric: tabular-nums`).

## Layout

Cozy desktop workbench (`100vh`) with a light creamy-white `244px` floating-feel navigation sidebar, `62px` translucent warm topbar, and generously spaced dotted canvas (`20px 24px`). Distinct task cards breathe with `16-18px` gaps, generous inner padding (`18-22px`), and smooth structural responsive collapse below `1180px`.

## Elevation & Depth

Soft tactile plushness rather than sharp technical borders:
- **Resting Card**: `0 8px 22px -8px rgba(173, 120, 72, 0.14), 0 2px 0 #EFE0CC`.
- **Hover Card**: `0 14px 28px -8px rgba(173, 120, 72, 0.2), 0 3px 0 #E5CFAF` with `-3px` spring lift.
- **Pill Button Cushion**: `0 3px 0 rgba(184, 75, 42, 0.35)` compressing cleanly on `:active` to `0 1px 0` + `translateY(2px)`.

## Shapes

Generous, friendly, non-rigid radii: `999px` full pills for buttons, tags, and segmented bars; `20px` for main workspace cards; `14px` for nested pastel wells, chat bubbles, and inputs; `12px` for table frames.

## Components

- **Clay Brand Badge**: Slightly tilted (`-4deg`, smoothly leveling on hover) warm coral squircle pillow with specular highlight, cute compliance shield-ledger artwork, and golden sparkle stars.
- **Storybook Flow Card**: Rounded `20px` milk-white card with top circular mint checkmark + status pill, bold title, colorful pastel tag pill, soft mint preview well, and footer action link (`进入 →`).
- **Tactile Pill Button**: Full-pill coral or buttercream button with subtle 3D bottom lip and elastic press feedback.
- **Segmented Honey-Coral Progress Strip**: Warm amber-to-coral rounded segment pills and smooth progress track showing completion, compliance score, or cache hit ratio.

## Do's and Don'ts

### Do:
- **Do** preserve warm espresso-cocoa inks (`#3D2C22` / `#7A6355`) and soft caramel borders (`#EFE0CC`) across all Element Plus controls.
- **Do** give every interactive card, pill button, chip, and tab genuine spring hover + physical press feedback.
- **Do** keep WCAG AA readability (≥4.5:1) on every pastel chip and mint/butter preview box.

### Don't:
- **Don't** use harsh pure black (`#000`), cold sterile blue-gray (`#f4f6fa`), heavy dark navy sidebars, or sharp boxy corners (`4px`) on main cards.
- **Don't** use thick one-sided left bars (`border-left: 4px`)—use soft full-perimeter borders and plush pastel fills instead.
