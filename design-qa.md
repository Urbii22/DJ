# Design QA — Compact mixer and expanded controls

## Source visual truth

- Primary reference: `docs/mockups/1000120933.png`.
- User-directed deviations: landscape-only phone composition, no scrolling, smaller/stylized waveforms, denser information, compact navigation on the right, and an enlarged knob editor opened by tapping a compact knob.
- Source pixels: 1536 × 864, including the phone frame.
- Intended state: dark theme, MIXER selected, both demo decks loaded, compact transport/EQ/stem controls visible.

## Implementation evidence

- APK: `app/build/outputs/apk/debug/app-debug.apk`.
- Device: Samsung SM-G781B, Android 13 (API 33).
- Implementation viewport: 2400 × 1080 physical landscape pixels at 420 dpi override density.
- Final compact state: `build/ui-density-pass-2026-08-23/11-adaptive-unlocked.png`.
- Expanded control state: `build/ui-density-pass-2026-08-23/12-knob-expanded-current.png`.
- Adjusted and collapsed states: `build/ui-density-pass-2026-08-23/13-knob-adjusted-current.png` and `build/ui-density-pass-2026-08-23/14-knob-collapsed-current.png`.
- Full-view comparison input: `build/ui-density-pass-2026-08-23/15-adaptive-comparison.png`.
- Waveform motion states: `build/ui-density-pass-2026-08-23/16-waveform-paused.png`, `build/ui-density-pass-2026-08-23/17-waveform-playing-a.png` and `build/ui-density-pass-2026-08-23/18-waveform-playing-b.png`.
- Waveform comparison input: `build/ui-density-pass-2026-08-23/19-waveform-comparison.png`.
- Adaptive implementation: `feature/mixer/src/main/kotlin/com/diego/dj/feature/mixer/MixerWindowSpec.kt`.
- Adaptive unit coverage: `feature/mixer/src/test/kotlin/com/diego/dj/feature/mixer/MixerWindowSpecTest.kt`.

## Normalization

- The source includes a device frame while the implementation capture contains app pixels plus physical display insets.
- For the combined comparison, each artifact occupies a 2400 × 1080 half. The source is scaled proportionally and letterboxed; the implementation is kept at native physical resolution.
- The comparison is used for composition, density, hierarchy, color, image, typography and copy. Exact pixel alignment is intentionally not asserted because the source aspect/frame and the real Samsung safe area differ.

## Full-view comparison

- Typography: compact labels remain legible and preserve the source hierarchy; A/B identity is textual as well as colored.
- Spacing/layout: both decks fit without scroll or clipping. Waveforms are fixed at 42 dp and no longer consume the flexible remainder. Four EQ/gain controls, transport, loops and stems remain visible simultaneously.
- Playback visualization: the white cursor stays fixed at the waveform center while the bars move horizontally only when the confirmed deck snapshot is PLAYING; paused state freezes at the initial position.
- Colors/tokens: dark surfaces, blue Deck A and magenta Deck B are consistent with the reference and existing design system.
- Image quality: the supplied album-cover assets are sharp, correctly cropped and not replaced with placeholders.
- Copy/content: BPM, pitch, key, elapsed/remaining time, LOW/MID/HIGH/GAIN and stems are present. Unsupported transport controls remain disabled and the shell says `PROTOTIPO OFFLINE`.
- Intentional difference: navigation stays on the compact right rail per user direction instead of reproducing the mockup's bottom bar.

## Focused interaction comparison

- The compact knob targets measure at least 48 dp and expose progress semantics.
- Tapping LOW opens the enlarged 300 × 270 dp editor without reflowing the mixer.
- A vertical drag changed the displayed value from 0.0 dB to +12.0 dB; tapping outside closed the editor and retained the value.
- The editor also exposes −1 dB, 0 dB reset, +1 dB and a 48 dp close action.
- The enlarged editor is a user-requested state not present in the original mockup; it uses the same tokens and introduces no clipping at the tested viewport.
- Playback was verified on-device with two consecutive captures while Deck A was PLAYING; the cursor remained centered and the waveform bars changed position.

## Findings

- No actionable P0, P1 or P2 visual or interaction findings remain at the tested viewport.
- P3: a future implementation can add a physical rotary gesture model after usability testing; vertical drag is currently more predictable on a small touch screen.

## Comparison history

1. Earlier compact implementation was blocked because no fresh device capture existed.
2. Fresh capture showed the waveform consuming roughly one third of each deck. The flexible height was replaced with a fixed 42 dp waveform.
3. Recovered space was used for BPM, pitch, key, loops, LOW/MID/HIGH/GAIN and four stem controls while preserving 48 dp interaction targets.
4. User requested functional knobs. Typed, bounded UI-preview state, tap-to-expand, vertical drag, step/reset controls and accessibility semantics were added without changing the audio ABI or implementing M15 DSP early.
5. Final compact, expanded, adjusted and collapsed states were captured on the physical Samsung device. The combined comparison shows no remaining P0/P1/P2 mismatch.

## Limitations

- LOW/MID/HIGH/GAIN currently validate the P08 interaction model only. They do not alter audio; the realtime DSP implementation belongs to M15 and requires its own API/ABI design, DSP tests and realtime benchmarks.
- The fresh capture was repeated on the unlocked Samsung device. The phone viewport resolves to `COMPACT_DUAL`; the hierarchy dump reports no scrollable nodes in the mixer and exposes the expanded LOW control as a seekable accessibility node.
- Waveform motion is currently a UI preview driven by the confirmed `isPlaying` snapshot. Source-frame position and real seek-linked waveform progression remain part of the transport/waveform work in M03/M07.

## Current result: passed
