---
version: alpha
name: Circulo Obsidian Sanctuary
description: Design system for Círculo Android — calm, offline-first call-blocking sanctuary combining obsidian-mineral surfaces, luminous jade energy for active protection, warm smoked-amber for temporary pauses, and warm alabaster light mode.
colors:
  primary: "#3FD09A"
  primary-dark-text: "#062A1E"
  primary-light: "#146C4B"
  primary-container: "#14352A"
  on-primary-container: "#C8F5E3"
  primary-container-light: "#DDF4EA"
  on-primary-container-light: "#0A3D2A"
  secondary: "#A9B5AE"
  secondary-container: "#1A221E"
  on-secondary-container: "#F1F5F2"
  secondary-container-light: "#19211D"
  tertiary: "#F2B866"
  tertiary-light: "#9A5D0A"
  tertiary-container: "#33281A"
  on-tertiary-container: "#FBE5C3"
  tertiary-container-light: "#F8ECDA"
  on-tertiary-container-light: "#5C3604"
  background: "#0E1210"
  on-background: "#F1F4F1"
  background-light: "#F6F6F1"
  on-background-light: "#1B211E"
  surface: "#151A17"
  on-surface: "#F1F4F1"
  surface-light: "#FFFFFF"
  on-surface-light: "#1B211E"
  surface-container: "#1C231F"
  surface-container-high: "#252E29"
  surface-container-light: "#ECEEE8"
  surface-container-high-light: "#E1E5DD"
  on-surface-variant: "#A8B2AB"
  on-surface-variant-light: "#535D56"
  outline: "#49544D"
  outline-variant: "#28322C"
  outline-light: "#55605A"
  outline-variant-light: "#D5DBD3"
  error: "#F08A7B"
  on-error: "#42110B"
  error-light: "#B53D34"
  on-error-light: "#FFFFFF"
  aura-jade: "#2FB989"
  aura-teal: "#38B6B8"
  aura-amber: "#E5A44E"
typography:
  display-lg:
    fontFamily: Manrope
    fontSize: 44px
    fontWeight: 600
    lineHeight: 1.12
    letterSpacing: -0.03em
  headline-lg:
    fontFamily: Manrope
    fontSize: 34px
    fontWeight: 600
    lineHeight: 1.18
    letterSpacing: -0.025em
  headline-md:
    fontFamily: Manrope
    fontSize: 26px
    fontWeight: 600
    lineHeight: 1.24
    letterSpacing: -0.02em
  title-lg:
    fontFamily: Manrope
    fontSize: 22px
    fontWeight: 600
    lineHeight: 1.28
    letterSpacing: -0.015em
  title-md:
    fontFamily: sans-serif
    fontSize: 16px
    fontWeight: 500
    lineHeight: 1.45
  body-lg:
    fontFamily: sans-serif
    fontSize: 16px
    fontWeight: 400
    lineHeight: 1.56
  body-md:
    fontFamily: sans-serif
    fontSize: 14px
    fontWeight: 400
    lineHeight: 1.5
  label-lg:
    fontFamily: sans-serif
    fontSize: 15px
    fontWeight: 600
    lineHeight: 1.33
  label-md:
    fontFamily: sans-serif
    fontSize: 12px
    fontWeight: 500
    lineHeight: 1.35
    letterSpacing: 0.01em
rounded:
  sm: 8px
  md: 12px
  lg: 16px
  xl: 24px
  full: 9999px
spacing:
  xs: 4px
  sm: 8px
  md: 16px
  lg: 24px
  xl: 32px
  touch-min: 48px
  content-max: 680px
motion:
  press:
    duration: 140ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0.0, 0.0, 1.0)
  nav-transition:
    duration: 280ms
    delay: 40ms
    timingFunction: cubic-bezier(0.2, 0.0, 0.0, 1.0)
  dial-morph:
    duration: 620ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0.0, 0.0, 1.0)
  aura-pulse:
    duration: 3600ms
    delay: 0ms
    timingFunction: cubic-bezier(0.4, 0.0, 0.2, 1.0)
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.primary-dark-text}"
    typography: "{typography.label-lg}"
    rounded: "{rounded.lg}"
    padding: "{spacing.md}"
    height: 56px
  button-primary-light:
    backgroundColor: "{colors.primary-light}"
    textColor: "{colors.surface-light}"
    typography: "{typography.label-lg}"
    rounded: "{rounded.lg}"
    padding: "{spacing.md}"
    height: 56px
  hero-card:
    backgroundColor: "{colors.secondary-container}"
    textColor: "{colors.on-secondary-container}"
    rounded: "{rounded.xl}"
    padding: "{spacing.lg}"
  surface-card:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.on-surface}"
    rounded: "{rounded.lg}"
    padding: "{spacing.md}"
  status-pill-active:
    backgroundColor: "{colors.primary-container}"
    textColor: "{colors.on-primary-container}"
    typography: "{typography.label-md}"
    rounded: "{rounded.full}"
    padding: "{spacing.sm}"
  status-pill-paused:
    backgroundColor: "{colors.tertiary-container}"
    textColor: "{colors.on-tertiary-container}"
    typography: "{typography.label-md}"
    rounded: "{rounded.full}"
    padding: "{spacing.sm}"
  status-pill-paused-light:
    backgroundColor: "{colors.tertiary-container-light}"
    textColor: "{colors.on-tertiary-container-light}"
    typography: "{typography.label-md}"
    rounded: "{rounded.full}"
    padding: "{spacing.sm}"
  screen-light:
    backgroundColor: "{colors.background-light}"
    textColor: "{colors.on-background-light}"
    padding: "{spacing.lg}"
  surface-card-light:
    backgroundColor: "{colors.surface-light}"
    textColor: "{colors.on-surface-variant-light}"
    rounded: "{rounded.lg}"
    padding: "{spacing.md}"
  divider-light:
    backgroundColor: "{colors.background-light}"
    textColor: "{colors.outline-light}"
  input-border-light:
    backgroundColor: "{colors.outline-variant-light}"
    textColor: "{colors.on-background-light}"
  badge-warning-light:
    backgroundColor: "{colors.surface-container-light}"
    textColor: "{colors.tertiary-light}"
    rounded: "{rounded.md}"
    padding: "{spacing.sm}"
  button-danger-light:
    backgroundColor: "{colors.error-light}"
    textColor: "{colors.on-error-light}"
    typography: "{typography.label-lg}"
    rounded: "{rounded.lg}"
    padding: "{spacing.md}"
  dial-aura-active:
    backgroundColor: "{colors.aura-jade}"
    textColor: "{colors.primary-dark-text}"
    rounded: "{rounded.full}"
  dial-aura-teal:
    backgroundColor: "{colors.aura-teal}"
    textColor: "{colors.primary-dark-text}"
    rounded: "{rounded.full}"
  dial-aura-paused:
    backgroundColor: "{colors.aura-amber}"
    textColor: "{colors.primary-dark-text}"
    rounded: "{rounded.full}"
---

# Design System: Círculo — Obsidian Sanctuary

## Overview

Círculo is an offline-first Android call-blocking sanctuary built with Kotlin and Jetpack Compose. Its visual philosophy pairs calm, mineral minimalism (deep obsidian-sage surfaces in dark mode and warm alabaster limestone in light mode) with subtle luminous energy that appears only when protection is active.

Content and clarity always come first. Rather than noisy dashboards or alarmist red banners, Círculo communicates call protection through tactile atmospheric glass, a responsive concentric protection dial, and concise Brazilian Portuguese copy that makes the user feel in complete control of their time and privacy.

## Colors

The palette evolves Círculo's original quiet olive-charcoal and warm stone foundation by introducing semantic energy accents that distinguish protection states at a single glance while preserving WCAG AA/AAA readability across both dark and light themes.

- **Luminous Jade (`#3FD09A` dark / `#146C4B` light):** Active protection energy, primary CTA buttons, verified shield badges, and the luminous sweep of the closed protection dial. Hue-shifts gracefully toward **Sanctuary Teal (`#38B6B8`)** across radial gradients to avoid muddy midpoints.
- **Obsidian Sanctuary (`#0E1210` background, `#151A17` surface, `#1C231F` container):** Deep dark mineral-slate foundation with subtle warm-green undertones, giving generous calm contrast without harsh pure black.
- **Warm Alabaster (`#F6F6F1` background, `#FFFFFF` surface, `#ECEEE8` container):** Light-mode limestone foundation paired with **Deep Forest Slate (`#1B211E`)** text and an always-anchored dark obsidian Hero Protection Card (`#19211D`) so the luminous dial artwork glows cleanly in both themes.
- **Smoked Amber (`#F2B866` dark / `#9A5D0A` light):** Temporary pause states ("A pausa faz parte") and non-blocking hardening recommendations (battery optimization or optional strict shield).
- **Terracotta Alert (`#F08A7B` dark / `#B53D34` light):** Missing required system role, unsupported device alerts, and irreversible destructive actions such as erasing history.

## Typography

Círculo pairs **Manrope** (SemiBold, geometric humanist display) for headlines and section titles with the Android system sans-serif (**Roboto**) for crisp body copy, formatted phone numbers, and timestamps.

- **Display & Headlines (`Manrope` 600):** Tight negative tracking (`-0.02em` to `-0.03em`) gives poetic two-line headings ("Seu tempo, de volta.") an editorial, calm authority.
- **Titles & Body (`sans-serif` 400–500):** Generous line heights (`1.45`–`1.56`) accommodate Brazilian Portuguese accents, formatted E.164/DDD phone numbers, and Android font scaling up to `1.3x`+ without clipping.
- **Labels & Status Pills (`sans-serif` 500–600):** Crisp metadata for shield readiness scores, call block reasons, and dates.

## Layout & Spacing

Built on a strict **4dp / 8dp** spacing grid with generous **24dp** horizontal screen margins on compact phones (`360–412dp`) and centered **680dp** max content width on tablets and landscape windows (`>= 600dp`), switching automatically from bottom `NavigationBar` to side `NavigationRail`.

- **Touch Targets:** Every interactive row, chip, toggle, icon button, and action button enforces a minimum **`48dp × 48dp`** touch area (`56dp` height for primary CTAs).
- **Vertical Rhythm:** `16dp` internal card padding, `20dp`–`24dp` spacing between major sections, and scrollable `LazyColumn` / `verticalScroll` containers throughout so enlarged accessibility fonts never clip content.

## Elevation & Depth

Depth is communicated through **tonal surface layering**, subtle **1dp hairline glass borders** (`outline-variant`), and curated **atmospheric Nano Banana 3 light-sculpture backdrops** blended under smooth radial scrims inside hero and modal headers — never heavy drop shadows.

- **Hero Protection Card:** Anchored in deep obsidian (`#1A221E`) with an atmospheric glass backdrop softly crossfading between Active Jade and Paused/Idle Amber, covered by a radial dark scrim guaranteeing >10:1 foreground contrast.
- **Grouped Settings & Diagnostics Cards:** Seated on elevated tonal surfaces (`surface` / `surface-container`) with hairline dividers separating rows cleanly.

## Shapes

Círculo uses generous, organic rounded geometry anchored around concentric circles and soft architectural corners:

- **`24dp` (`xl`):** Hero Protection Card and top corners of modal bottom sheets.
- **`16dp` (`lg`):** Primary CTA buttons, grouped setting/diagnostic cards, and editorial sheet banners.
- **`12dp` (`md`):** Call icon badges, filter chips, notice banners, and secondary outlined actions.
- **`9999dp` (`full`):** Status pills, the concentric Protection Dial, and top-bar circular info button.

## Motion & Micro-interaction

Motion embodies calm, responsive protective energy — active only when meaningful and strictly honoring Android's `ValueAnimator.areAnimatorsEnabled()` (reduced motion):

- **Press Feedback (`140ms`):** Subtle tactile scale (`0.98f`) paired with optional haptic confirmation (`HapticFeedbackType.LongPress`).
- **Destination Crossfade (`280ms`, `40ms` enter delay):** Smooth horizontal micro-slide + fade between Proteção, Histórico, and Ajustes.
- **Protection Dial Morph (`620ms`):** Smooth arc closure from open (idle/paused) to sealed glowing ring (active), shifting hue from jade to teal.
- **Active Breathing Aura (`3600ms`):** Ultra-subtle low-amplitude luminous breath on the outer ring only when protection is active (disabled automatically when system animators are off).

## Voice & Content Strategy

Copy is written in natural, reassuring Brazilian Portuguese — concise, transparent, and honest about what Android blocks and why:

- **Direct & Calm:** Short two-line headings paired with actionable subtitles ("4 de 4 proteções ativas" instead of technical jargon).
- **Honest Diagnostics:** Explicitly explains Android quirks (7-digit/DDD matching, battery optimization, hidden numbers) in plain language with one-tap fixes.
- **Privacy Reassurance:** Clearly reiterates that contacts, history, and diagnostics never leave the device (zero `INTERNET` permission).

## Components

- **Hero Protection Card & Dial:** Displays atmospheric Nano Banana 3 glass backdrop, live status pill (`Ativa`, `Pausada`, `Configurar`, `Desativada`), animated concentric `ProtectionDial`, concise state description, quick stats strip, and `56dp` primary action button.
- **Blindagem Checklist Card (Protection Health):** Compact expandable/interactive readiness panel tracking Android Call Screening Role, Strict Local Contacts (`READ_CONTACTS`), Unrestricted Battery, and Enhanced Fallback Shield (Hidden Numbers & Dual-SIM safety net), each with a 1-tap fix button.
- **Number Simulator Sheet ("Testar um número"):** Interactive local test input that runs `ScreeningPolicy` + `ContactMatcher` live and shows whether a given number would be blocked or allowed and why.
- **History Call Row & Detail Sheet:** Displays formatted Brazilian/E.164 phone number, block-reason badge (`Fora da agenda`, `Número oculto`, `Escudo reforçado`), date/time, copy action, and Save to Contacts action.
- **Modal Bottom Sheets:** Include editorial Nano Banana 3 artwork headers (`illustration_shield_setup` / `illustration_calm_silence`) with high-contrast scrims and scrollable content.

## Do's and Don'ts

- **Do** use Luminous Jade (`#3FD09A` / `#146C4B`) strictly for active protection states, verified checks, and primary actions.
- **Do** preserve at least `4.5:1` WCAG AA contrast on every text/background pair, using dark scrims over all generated artwork.
- **Do** keep every interactive control at or above `48dp × 48dp` touch target size and respect `ValueAnimator.areAnimatorsEnabled()`.
- **Don't** declare `INTERNET` permission or hotlink any remote images; bundle all generated imagery locally in `res/drawable-nodpi/`.
- **Don't** mix harsh saturated red across idle/paused states — reserve Terracotta Alert strictly for errors, missing core roles, and destructive actions.
- **Don't** replicate or mimic Google logos, wordmarks, or proprietary product iconography.
