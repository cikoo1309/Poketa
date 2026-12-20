# Design System — Poketa

Source of truth: `app/src/main/java/com/poketa/app/ui/theme/Theme.kt` and `app/src/main/java/com/poketa/app/ui/components/Common.kt`.

## 1. Visual Direction

- Light theme with lime and mint surfaces, deep ink text, and white cards.
- Generous rounded corners, soft outlines, restrained shadows, spacious layouts.
- Lime/ink contrast for primary actions and selected navigation; occasional dark surfaces (bottom navigation bar, snackbar, onboarding brand mark).
- Glassmorphism is limited to translucent surfaces (`PoketaPalette.glass`, sheet/bottom-bar treatment), not applied to every card.
- A dark theme is **not implemented**; `PoketaTheme` always uses `lightColorScheme`.

## 2. Color Tokens (`PoketaPalette`)

| Token | Hex | Usage |
|---|---|---|
| `lime` | `#B3D35B` | Primary accent, selected icons, highlights |
| `limeDeep` | `#7EA22A` | Link-like actions, emphasis text (implementation value; master prompt suggested `#97B83E`) |
| `limeSoft` | `#E5F3C2` | Soft accent backgrounds, icon circles |
| `mint` | `#F1F7E6` | App background, scaffold container |
| `ink` | `#111410` | Primary text, dark surfaces, bottom bar |
| `inkSoft` | `#3A4234` | Secondary text, descriptions |
| `card` | `#FDFEF9` | Card surface |
| `outlineSoft` | `#D9E2CB` | Card borders, dividers |
| `safe` / `safeSoft` | `#2F7D3B` / `#DDF1D9` | Positive/safe states |
| `warning` / `warningSoft` | `#B26A00` / `#FFEBC7` | Warnings, pending states |
| `danger` / `dangerSoft` | `#B3261E` / `#FFDAD5` | Destructive actions, errors |
| `info` / `infoSoft` | `#2F5E9E` / `#DCE8FA` | Informational states |
| `glass` | `#EFFFFFFF` | Translucent overlay surfaces |

Material 3 light scheme mappings (from `Theme.kt`): primary = lime with ink `onPrimary`, primaryContainer = limeSoft, secondary = `#44622F`, tertiary = `#7A5900`, background/surface = `#F5F9EC`, error = `#BA1A1A`, outlineVariant = outlineSoft, surface containers from white to `#DEE5D7`, inverseSurface = `#2A2F26`, inversePrimary = lime.

## 3. Shape Scale (`PoketaShapes`)

| Token | Radius |
|---|---|
| `extraSmall` | 8 dp |
| `small` | 12 dp |
| `medium` | 18 dp |
| `large` | 24 dp |
| `extraLarge` | 30 dp |

Cards and sheets use rounded corners from this scale; buttons and fields use `MaterialTheme.shapes.small`/`medium`.

## 4. Typography (`PoketaTypography`)

System sans-serif (`FontFamily.SansSerif`).

| Style | Weight | Size / Line height | Letter spacing |
|---|---|---|---|
| `headlineLarge` | Bold | 30 / 36 sp | -0.4 sp |
| `headlineMedium` | Bold | 25 / 31 sp | -0.3 sp |
| `headlineSmall` | SemiBold | 21 / 27 sp | — |
| `titleLarge` | SemiBold | 19 / 25 sp | — |
| `titleMedium` | SemiBold | 16 / 22 sp | — |
| `titleSmall` | SemiBold | 14 / 20 sp | — |
| `bodyLarge` | Normal | 16 / 24 sp | — |
| `bodyMedium` | Normal | 14 / 21 sp | — |
| `bodySmall` | Normal | 12 / 17 sp | — |
| `labelLarge` | SemiBold | 14 / 20 sp | — |
| `labelMedium` | Medium | 12 / 16 sp | — |
| `labelSmall` | Medium | 11 / 15 sp | — |

## 5. Components (`ui/components/Common.kt`)

| Component | Purpose / Behavior |
|---|---|
| `PoketaCard` | Bordered white card (`card` surface, `outlineSoft` border, rounded 24 dp) with configurable content padding |
| `SectionTitle` | Section heading with optional trailing composable |
| `Pill` | Compact status/category badge with container/content colors |
| `PrimaryButton` | Lime-filled primary action with press feedback and optional loading/disabled state |
| `SecondaryButton` | Outlined/secondary action, supports `danger` variant |
| `SmallAddButton` | Compact add action for list headers |
| `PoketaTopBar` | Back button, title, optional actions |
| `EmptyState` | Icon, title, subtitle, optional action button |
| `ConfirmDialog` | Modal confirmation with configurable danger styling |
| `PoketaProgressBar` | Animated rounded progress indicator |
| `SegmentedTabs` | Segmented tab selector used by Rencana and other tabs |
| `AmountField` | Rupiah input with `Rp ` prefix, digits-only filtering, max 12 digits, numeric keyboard |
| `PoketaTextField` | Single/multi-line text input with max length (default 200) |
| `PoketaDropdown` | Labeled dropdown selector |
| `SwitchRow` | Title + subtitle + switch row |
| `PoketaDatePickerDialog` | Date picker dialog with Indonesian formatting helper `formatDateButton` |
| `PoketaSheet` | Bottom sheet container with glass/rounded surface |

Feedback helpers: `rememberFeedback()` plays SoundPool effects and haptic feedback according to `LocalUiEffects`; `SoundPlayer` preloads `res/raw/poketa_tap.wav`, `poketa_success.wav`, `poketa_coin.wav`, `poketa_error.wav`.

## 6. Motion

- Compose animations (`Crossfade`, `animate*AsState`, progress animations, sheet transitions).
- `UiEffects.reducedMotion` (from settings "Kurangi animasi") disables or shortens non-essential transitions; essential content remains visible.
- Timing guidance from the master prompt: button press 100–160 ms, card 180–260 ms, screen 220–320 ms, sheet 220–300 ms, progress 350–550 ms. No custom motion benchmark has been run; no 60 FPS claim is made.

## 7. Sound and Haptics

- Controlled by `UserSettings.soundEnabled`, `soundVolume` (0–1, default 0.7), `hapticsEnabled`; changes apply immediately via `LocalUiEffects`.
- Sounds are triggered on deliberate actions (button press, tab/nav selection, success, error, coin for financial confirmations), never on scroll or keystroke.
- `SoundPlayer` uses `SoundPool` with sonification audio attributes and releases resources with the composition/application lifecycle. Runtime behavior under mute/interruption is untested.

## 8. Accessibility and Theming Notes

- Content descriptions are provided for icon-only actions (e.g., refresh insights, dismiss insight, feedback thumbs, back navigation).
- Body text uses high-contrast ink on light surfaces; status pills pair soft backgrounds with darker text.
- Text scaling, TalkBack traversal, and color contrast have not been formally audited.
- The master prompt's reference image is absent; tokens follow the written specification with small implementation refinements (e.g., `limeDeep`).
