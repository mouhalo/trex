---
name: Premium Wallet System
colors:
  surface: '#111316'
  surface-dim: '#111316'
  surface-bright: '#37393d'
  surface-container-lowest: '#0c0e11'
  surface-container-low: '#1a1c1f'
  surface-container: '#1e2023'
  surface-container-high: '#282a2d'
  surface-container-highest: '#333538'
  on-surface: '#e2e2e6'
  on-surface-variant: '#c4c5d9'
  inverse-surface: '#e2e2e6'
  inverse-on-surface: '#2f3034'
  outline: '#8e90a2'
  outline-variant: '#434656'
  surface-tint: '#b8c3ff'
  primary: '#b8c3ff'
  on-primary: '#002388'
  primary-container: '#2e5bff'
  on-primary-container: '#efefff'
  inverse-primary: '#124af0'
  secondary: '#4edea3'
  on-secondary: '#003824'
  secondary-container: '#00a572'
  on-secondary-container: '#00311f'
  tertiary: '#ffb3b6'
  on-tertiary: '#68001a'
  tertiary-container: '#d71142'
  on-tertiary-container: '#ffeceb'
  error: '#ffb4ab'
  on-error: '#690005'
  error-container: '#93000a'
  on-error-container: '#ffdad6'
  primary-fixed: '#dde1ff'
  primary-fixed-dim: '#b8c3ff'
  on-primary-fixed: '#001356'
  on-primary-fixed-variant: '#0035be'
  secondary-fixed: '#6ffbbe'
  secondary-fixed-dim: '#4edea3'
  on-secondary-fixed: '#002113'
  on-secondary-fixed-variant: '#005236'
  tertiary-fixed: '#ffdada'
  tertiary-fixed-dim: '#ffb3b6'
  on-tertiary-fixed: '#40000c'
  on-tertiary-fixed-variant: '#920028'
  background: '#111316'
  on-background: '#e2e2e6'
  surface-variant: '#333538'
typography:
  display-lg:
    fontFamily: Manrope
    fontSize: 32px
    fontWeight: '700'
    lineHeight: '1.2'
    letterSpacing: -0.02em
  headline-md:
    fontFamily: Manrope
    fontSize: 20px
    fontWeight: '600'
    lineHeight: '1.4'
    letterSpacing: 0.01em
  body-base:
    fontFamily: Inter
    fontSize: 16px
    fontWeight: '400'
    lineHeight: '1.6'
    letterSpacing: 0.01em
  label-caps:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '600'
    lineHeight: '1'
    letterSpacing: 0.12em
  numeric-xl:
    fontFamily: Manrope
    fontSize: 24px
    fontWeight: '700'
    lineHeight: '1'
    letterSpacing: -0.01em
rounded:
  sm: 0.25rem
  DEFAULT: 0.5rem
  md: 0.75rem
  lg: 1rem
  xl: 1.5rem
  full: 9999px
spacing:
  unit: 8px
  container-padding: 24px
  card-gap: 16px
  section-margin: 32px
  gutter: 12px
---

## Brand & Style

This design system is anchored in a **Corporate Modern** style with strong **Glassmorphism** influences. It is designed to evoke a sense of "Financial Sovereignty"—providing the user with a feeling of absolute control, security, and prestige. The target audience consists of high-net-worth individuals or meticulous budget managers who value both functional clarity and aesthetic sophistication.

The interface utilizes deep, atmospheric backgrounds to reduce eye strain and focus attention on critical financial data. The visual narrative transitions from the "noise" of typical banking apps to a "curated" experience where every transaction is treated as a premium data point. Surfaces use subtle translucency and ultra-fine borders to create a layered, multi-dimensional workspace.

## Colors

The palette is built on a foundation of "Deep Charcoal" and "Obsidian Slate" to provide maximum contrast for functional accents.

- **Primary (Royal Blue):** Reserved for high-intent actions, primary buttons, and active navigation states. It represents the "engine" of the app.
- **Incomes (Emerald Green):** A vibrant, high-luminance green used exclusively for positive cash flow and growth indicators.
- **Outcomes (Crimson Red):** A refined, desaturated red that signifies "Sorties." It is designed to be visible without being alarming, maintaining the "premium" composure.
- **Neutral/Surface:** We use a tiered slate system. The base background is nearly black, while interactive cards use a slightly lighter slate with 60% opacity to enable glassmorphic depth.

## Typography

This design system utilizes **Manrope** for structural headings and financial totals to leverage its modern, geometric balance. **Inter** is used for all functional body text and metadata to ensure maximum legibility at small sizes.

A "High-End" feel is achieved through **generous letter spacing** on all label-level text (uppercase) and purposeful tracking in body copy. Numeric data—the core of the app—should always use tabular figures to ensure that decimals and digits align perfectly in vertical lists, maintaining the professional "ledger" aesthetic.

## Layout & Spacing

The layout follows a **Fluid Grid** model with a strict 8px rhythmic scale. For mobile contexts, a standard 4-column grid is used, while tablet/desktop views expand to a 12-column system.

- **Margins:** High-end aesthetics are maintained by using wide 24px outer margins to "breathe" the content.
- **Grouping:** Related financial metrics are grouped into card clusters with a 16px gap.
- **Density:** We prioritize "Information Comfort" over "Information Density." Avoid crowding transaction details; use whitespace to separate the "Who/Where" from the "Amount."

## Elevation & Depth

Hierarchy is established through **Glassmorphism** and **Tonal Layering** rather than traditional heavy shadows.

1.  **Base Level:** `#0B0C0E` (The deep canvas).
2.  **Card Level:** Semi-transparent `#1E2227` with a 20px Backdrop Blur.
3.  **Stroke Elevation:** Instead of shadows, use a 1px inner border (linear gradient: `top-left: white/10%` to `bottom-right: white/2%`). This creates a "glass edge" effect that catches the light.
4.  **Active State:** When an element is pressed, it should "recede" slightly (scale 0.98) rather than lifting, emphasizing the solid, tactile nature of the interface.

## Shapes

The shape language is defined by **large, friendly radii** that soften the "serious" nature of dark-mode finance.

- **Cards & Containers:** Use a minimum of **16px** (rounded-lg) to create a modern, app-centric container feel.
- **Buttons:** Primary actions use a **24px** or full-pill radius to distinguish them from informational cards.
- **Inputs:** Search bars and dropdowns follow the 16px card radius to maintain horizontal alignment consistency.

## Components

- **Cards:** The core unit. Must include a subtle 1px border. Transaction cards should feature a left-aligned icon or avatar and right-aligned financial totals.
- **Buttons:** 
    - *Primary:* Solid Royal Blue, white text, bold weight.
    - *Secondary/Ghost:* Transparent background with a 1px white/15% border.
- **Transaction Chips:** Small, high-contrast badges (Emerald for "Entrées", Crimson for "Sorties"). Text should be uppercase with 0.1em letter spacing.
- **Navigation:** A bottom bar with a blurred background effect. Active icons should use the Primary Royal Blue and a subtle glow (outer shadow) of the same color.
- **Inputs:** Field backgrounds should be darker than the cards (`#0B0C0E`) to create an "etched" look. Use 16px padding and Manrope for placeholder text.
- **Floating Action Button (FAB):** Reserved for "Add Transaction." Uses a vibrant gradient of the Primary color to float above the glassmorphic layers.