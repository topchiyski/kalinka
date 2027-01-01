# Accessibility test specification

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · [Performance](performance.md) · [Security](security.md) · **Accessibility** · [Compatibility](compatibility.md)

*Version 1.0.0 · last reviewed 2026-12-29 · target: WCAG 2.2 level AA · risk: [RISK-11](../risk-register.md#register)*

A learning tool that a screen-reader user can't operate excludes testers who are already in the profession. The target is WCAG 2.2 AA for the version 1 screens. Automated scanning finds only part of the problems, so every release also gets manual checks.

## Test conditions

| ID | Check | WCAG 2.2 success criteria | Method | Gate |
|---|---|---|---|---|
| ACCESSIBILITY-01 | No serious or critical violations on every screen and state reached by journeys JOURNEY-01 to JOURNEY-05, in the light theme, the only one version 1 has | Many (axe rule set for WCAG 2.x A and AA) | `@axe-core/playwright` in `a11y.spec.ts` | Main |
| ACCESSIBILITY-02 | Complete JOURNEY-01 using only the keyboard; focus order follows reading order; focus always visible and never hidden behind sticky elements | 2.1.1 Keyboard, 2.4.3 Focus Order, 2.4.7 Focus Visible, 2.4.11 Focus Not Obscured (Minimum) | Manual, per release, [CHARTER-06](../exploratory/charters.md#charter-06-assistive-technology-walk) | Release |
| ACCESSIBILITY-03 | New verdicts are announced politely by screen readers (NVDA on Windows, VoiceOver on macOS) without stealing focus | 4.1.3 Status Messages | Manual, per release | Release |
| ACCESSIBILITY-04 | Caught, escaped and errored are distinguishable without color; text and icons meet contrast | 1.4.1 Use of Color, 1.4.3 Contrast (Minimum), 1.4.11 Non-text Contrast | Page test assertion in `ResultsPageTest` plus axe | PR, main |
| ACCESSIBILITY-05 | Interactive targets at least 24 by 24 CSS pixels | 2.5.8 Target Size (Minimum) | Playwright measurement in `a11y.spec.ts` | Main |
| ACCESSIBILITY-06 | Content reflows at 320 CSS pixels wide without horizontal scrolling; usable at 200 % zoom | 1.4.10 Reflow, 1.4.4 Resize Text | Playwright at 320 px plus manual zoom check | Main, release |
| ACCESSIBILITY-07 | Diagrams in the docs reader have a text alternative | 1.1.1 Non-text Content | Lesson linter rule plus axe | PR |
| ACCESSIBILITY-08 | Every interactive element shows a visible focus ring, in the light theme | 2.4.7 Focus Visible, 1.4.11 Non-text Contrast | Playwright Test check in `a11y.spec.ts` | Main |
| ACCESSIBILITY-09 | The Open in IDE outcome and the server-stopped banner are announced politely by screen readers without stealing focus | 4.1.3 Status Messages | Manual, per release | Release |
| ACCESSIBILITY-10 | Every lesson video has captions and audio description, or a check, recorded per video, that the picture adds nothing the narration lacks. The transcript alone meets only 1.2.3 at level A, so it is not enough | 1.2.2 Captions (Prerecorded), level A; 1.2.5 Audio Description (Prerecorded), level AA | Manual, per release | Release |

Respecting `prefers-reduced-motion` ([TEST-CONDITION-FRONTEND-10](../test-design/frontend.md#page-test-conditions)) goes beyond AA and is done because celebration animations are part of the design. A lesson video's player and transcript are page conditions too ([TEST-CONDITION-FRONTEND-20](../test-design/frontend.md#page-test-conditions)).

## Automated vs manual

| Automated (planned: every push to `main`) | Manual (every release that changes a screen) |
|---|---|
| ACCESSIBILITY-01, ACCESSIBILITY-04, ACCESSIBILITY-05, ACCESSIBILITY-06 (reflow), ACCESSIBILITY-07, ACCESSIBILITY-08 | ACCESSIBILITY-02, ACCESSIBILITY-03, ACCESSIBILITY-06 (zoom), ACCESSIBILITY-09, ACCESSIBILITY-10, plus a screen-reader walk of the Guides |
