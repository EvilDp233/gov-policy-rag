---
name: GovPolicyRAG
description: Authoritative Chinese SOE policy compliance, contract risk review, and security audit console ("Archival Seal & Ledger").
colors:
  canvas-alabaster: "#f6f5f0"
  surface-paper: "#ffffff"
  surface-recessed: "#efece4"
  shell-ink: "#111a26"
  shell-ink-elevated: "#192638"
  ink-primary: "#141d29"
  ink-secondary: "#4b5563"
  ink-muted: "#6b7280"
  border-hairline: "#e5e1d8"
  border-strong: "#cfc9bc"
  imperial-indigo: "#1b365d"
  imperial-indigo-deep: "#122645"
  imperial-indigo-tint: "#ebf0f7"
  cinnabar-seal: "#b42318"
  cinnabar-tint: "#fdf1f0"
  celadon-jade: "#0e6b54"
  celadon-tint: "#ecf7f3"
  ochre-amber: "#9a5b13"
  ochre-tint: "#fdf6ea"
typography:
  display:
    fontFamily: "'Songti SC', 'STSong', 'Noto Serif SC', 'SimSun', Georgia, serif"
    fontSize: "2rem"
    fontWeight: 700
    lineHeight: 1.25
    letterSpacing: "0.02em"
  heading:
    fontFamily: "'PingFang SC', 'HarmonyOS Sans SC', 'Microsoft YaHei UI', 'Microsoft YaHei', sans-serif"
    fontSize: "1.125rem"
    fontWeight: 600
    lineHeight: 1.35
    letterSpacing: "-0.01em"
  body:
    fontFamily: "'PingFang SC', 'HarmonyOS Sans SC', 'Microsoft YaHei UI', 'Microsoft YaHei', sans-serif"
    fontSize: "0.875rem"
    fontWeight: 400
    lineHeight: 1.65
  mono:
    fontFamily: "'Cascadia Mono', 'JetBrains Mono', Consolas, monospace"
    fontSize: "0.75rem"
    fontWeight: 500
    lineHeight: 1.4
rounded:
  xs: "4px"
  sm: "6px"
  md: "8px"
  lg: "12px"
spacing:
  xs: "4px"
  sm: "8px"
  md: "16px"
  lg: "24px"
  xl: "32px"
components:
  button-primary:
    backgroundColor: "{colors.imperial-indigo}"
    textColor: "{colors.surface-paper}"
    rounded: "{rounded.sm}"
    padding: "8px 16px"
  button-primary-hover:
    backgroundColor: "{colors.imperial-indigo-deep}"
  card-surface:
    backgroundColor: "{colors.surface-paper}"
    textColor: "{colors.ink-primary}"
    rounded: "{rounded.md}"
    padding: "20px"
  seal-stamp-confidential:
    backgroundColor: "{colors.cinnabar-tint}"
    textColor: "{colors.cinnabar-seal}"
    rounded: "{rounded.xs}"
    padding: "2px 8px"
---

# Design System: GovPolicyRAG

## Overview

**Creative North Star: "朱印典册 · Archival Seal & Ledger"**

GovPolicyRAG adopts the tactile authority of a contemporary central-enterprise legal, policy, and audit dossier rather than a generic blue-gray SaaS dashboard. Every working screen is grounded on warm archival mineral paper (`#F6F5F0`) paired with a deep archival slate-ink navigation rail (`#111A26`) and crisp `1px` warm-stone hairlines (`#E5E1D8`).

Rather than relying on bright blue gradients, drop-shadow bloat, or decorative emoji, institutional authority is carried by disciplined restraint: Imperial Indigo (`#1B365D`) owns primary actions and active workspaces, while Cinnabar Seal Red (`#B42318`) is strictly reserved for the signature **red-header archival double-hairline**, confidential clearance stamps, RBAC intercepts, and high-risk contract redlines.

**Key Characteristics:**
- Warm archival alabaster canvas (`#F6F5F0`) with pure paper surfaces (`#FFFFFF`) and recessed stone wells (`#EFECE4`).
- Committed dark slate-ink shell (`#111A26`) anchored by an authored geometric Cinnabar Seal SVG emblem.
- Signature red-header double-hairline (`2px solid #B42318` + `1px` hairline) on institutional manifests, full-text policy reader drawers, and compliance report sheets.
- Strict icon discipline: consistent `1.5px` stroke SVG icons everywhere; zero Unicode emoji in UI chrome.
- Tabular numeric precision (`font-variant-numeric: tabular-nums`) across every KPI, latency, token count, score, and audit table.

## Colors

Restrained, institutional, and temperature-calibrated: warm neutral surfaces with cool-ink primary authority and high-signal semantic stamps.

### Primary
- **Imperial Indigo** (`#1B365D`): Primary action buttons, active tabs/radios, user chat bubbles, primary chart series, and keyboard focus rings.
- **Imperial Indigo Deep** (`#122645`): Hover/active states for primary controls.
- **Imperial Indigo Tint** (`#EBF0F7`): Selected list items, internal clearance surface (`INTERNAL`), and text selection highlight.

### Secondary (Institutional Seal & Semantics)
- **Cinnabar Seal** (`#B42318`, surface `#FDF1F0`): Signature red-header double rule, `CONFIDENTIAL` clearance stamps, high-risk contract findings, RBAC block alerts, and destructive actions.
- **Celadon Jade** (`#0E6B54`, surface `#ECF7F3`): `PUBLIC` clearance stamps, RBAC cache hits, healthy AI telemetry, and pass/verified states.
- **Ochre Amber** (`#9A5B13`, surface `#FDF6EA`): PII desensitization warnings, medium-risk contract items, and slow-query threshold notices.

### Neutral
- **Archival Alabaster** (`#F6F5F0`): Application canvas ground.
- **Paper White** (`#FFFFFF`): Elevated primary work panels, tables, and form containers.
- **Recessed Stone** (`#EFECE4`): Secondary toolbars, table headers, session sidebar, and quote wells.
- **Archival Slate-Ink** (`#111A26` / `#192638`): Committed left navigation rail and login brand panel.
- **Ink Hierarchy**: `#141D29` (primary text), `#4B5563` (secondary text), `#6B7280` (metadata/muted labels).
- **Hairlines**: `#E5E1D8` (default structural border), `#CFC9BC` (hover/emphasized border).

### Named Rules
**The Seal Scarcity Rule.** Cinnabar Seal (`#B42318`) may never be used for decorative icons or neutral navigation. Its appearance always signals institutional formality (red-header hairline) or critical compliance intervention (high risk / confidential / RBAC block).

**The Full-Perimeter Rule.** Status cards, alerts, and callouts use full `1px` tinted perimeter borders and leading badges—never a thick one-sided left accent stripe (`border-left: 4px`) on a rounded rectangle.

## Typography

**Display / Heading / Body / Mono Fonts:** Formal archival headings use Chinese serif (`'Songti SC', 'STSong', 'Noto Serif SC', 'SimSun', Georgia, serif`) strictly on institutional titles, the login hero, red-header policy reader headers, and formal report sheets; all product UI controls, navigation, forms, and body copy use a single clean workhorse Chinese sans stack (`'PingFang SC', 'HarmonyOS Sans SC', 'Microsoft YaHei UI', 'Microsoft YaHei', sans-serif`); TraceIds, document codes, corpus versions, and numeric telemetry use crisp monospace (`'Cascadia Mono', 'JetBrains Mono', Consolas, monospace`).

### Hierarchy
- **Display** (`700`, `2rem` / `32px`, line-height `1.25`, tracking `0.02em`, serif): Login brand title and formal dossier header.
- **Page Heading** (`600`, `1.0625rem` / `17px`, line-height `1.35`, sans): Topbar route title and section headers (`text-wrap: balance`).
- **Body** (`400`, `0.875rem` / `14px`, line-height `1.65`, sans): Policy prose, chat answers, and summaries (`text-wrap: pretty`, prose capped at `65-75ch`).
- **Label / Metadata** (`500`, `0.75rem` / `12px`, line-height `1.4`, sans/mono): Table headers, timestamps, TraceIds, and pipeline step details.
- **Tabular Metric** (`700`, `1.625rem` / `26px`, `font-variant-numeric: tabular-nums`): KPI figures and compliance scores.

## Layout

Fixed-height desktop application shell (`100vh`) with a `240px` committed Slate-Ink sidebar, `56px` hairline topbar, and scrollable `20px 24px` alabaster content canvas. Spacing follows a `4px` base scale (`4 / 8 / 12 / 16 / 20 / 24 / 32px`), separating distinct functional sections generously (`16-20px`) while grouping closely related controls tightly (`6-10px`). Workspaces adapt structurally at narrow viewports (`<= 1200px` collapses multi-column grids cleanly).

## Elevation & Depth

Tonal layering and crisp `1px` hairlines carry primary hierarchy; shadows are understated and directional (`0 1px 2px rgba(17, 26, 38, 0.04)` for resting cards, `0 8px 24px -6px rgba(17, 26, 38, 0.08)` for popovers/dialogs). Zero colored glow halos, zero glassmorphism decoration, and zero nested cards inside cards.

## Shapes

Architectural, disciplined radii: `4px` for security stamps and inline code, `6px` for buttons/inputs/pills, `8px` for cards and tables, and `12px` for the login shell and dialogs. Full `1px` perimeter hairlines keep edges crisp.

## Components

- **Primary Button**: Solid Imperial Indigo (`#1B365D`), `6px` radius, `13.5px` medium sans, subtle transition (`160ms ease-out`), deepens to `#122645` on hover with crisp `2px` focus-visible ring.
- **Security Clearance Stamp**: Compact rectangular bordered seal (`4px` radius, `2px 8px` padding) combining a geometric dot, level label, and uppercase code (`PUBLIC` Jade / `INTERNAL` Indigo / `CONFIDENTIAL` Cinnabar).
- **Executive Telemetry Band**: Unified white card divided by vertical `1px` hairlines into structured KPI columns (replaces disconnected identical card grids).
- **Red-Header Document Reader**: Archival document sheet with twin crimson header lines (`2px` + `1px`), centered document code, metadata bar, and warm-ochre highlighted target clause.
- **Compliance Risk Card**: Full-perimeter tinted card (`1px solid`, `8px` radius) with severity stamp, engine source badge (`确定性硬规则` vs `AI 语义审查`), structured evidence/policy/suggestion rows, and monospace rule code.

## Do's and Don'ts

### Do:
- **Do** override Element Plus semantic CSS variables globally so every control inherits Imperial Indigo (`#1B365D`) and warm stone borders (`#E5E1D8`).
- **Do** apply `font-variant-numeric: tabular-nums` to all KPIs, latencies, token totals, scores, and table numbers.
- **Do** use consistent `1.5px`-stroke inline SVGs or Element Plus icons for every visual cue.
- **Do** pair every status color with explicit text and geometric iconography for WCAG AA clarity.

### Don't:
- **Don't** use generic Element Plus bright blue (`#409EFF` / `#2563EB`) or blue-gradient hero banners.
- **Don't** place thick one-sided left accent stripes (`border-left: 4px`) on rounded boxes or cards.
- **Don't** use Unicode emojis (`🧠`, `⚡`, `👍`, `👎`) as UI icons.
- **Don't** nest bordered cards inside bordered cards or add gratuitous page-load choreography.
