# Personal UI acceptance — 2026-12-14

## Executed evidence
- All four exact approved WebP references are committed at 96df91f. Verified Git blob SHA for each against bytes from the approved ZIP, then fetched all four back from main. Original image bytes are unchanged.
- Live Cloudflare /version.txt returned 6a87e26f894993dd0604bedb5c41195d5d57d194 in an isolated browser. A separate mobile extraction returned the account-selection labels, but interactive sessions showed the actual error "This application requires WebGL2". Browser GL renderer was disabled. No successful button clicks or screenshot comparison were recorded. No real customer data changed.
- The connected desktop browser is read-only from this chat; no existing personal account is used for financial tests.

## Added acceptance tooling
- Personal Compose controls receive accessibility roles/labels for the four tabs, notifications, actions and account rows, without replacing UI with HTML or changing financial logic.
- scripts/test-personal-ui.py uses a new isolated Playwright browser context, verifies the approved reference hashes, requires WebGL2, records explicit pass/fail, captures the four screens at widths 320/360/375/390/412/430/768/1024/1440, computes diagnostic RGB diff images at phone widths, and exercises income, expense, named debt, repayment, budget, nine account menus and reload through visible UI controls.
- This test is authored, not executed here. Browser accessibility locator compatibility remains to be verified. Reference amounts and dates differ from live data; a raw pixel difference is not a pixel-perfect verdict. The remaining form variants, file selection, Android devices, and offline cold start need separate test evidence.

## Run on a clean local development environment
1. Follow AGENTS.md and fast-forward main. Record HEAD. Build :webApp:wasmJsBrowserDistribution and :androidApp:assembleDebug, run check.
2. Start the built web distribution on a local HTTP server, e.g. localhost:8080. Use an installed WebGL2-capable Playwright Chromium; Python dependencies: playwright, Pillow. Run:
   python scripts/test-personal-ui.py --url http://127.0.0.1:8080/ --headed
3. Inspect build/oyo-personal-ui-acceptance/results.json and screenshot/diff files. Verify each account menu and every remaining button manually in an isolated test profile; don't clear existing customer data. If accessibility selectors fail, fix the runner/semantics and rerun; do not mark a failed selector as a functional success.
4. Match layouts with data-equivalent test fixtures and measure component positions, spacing, typography, contrast, wrapping and touch targets. Fix mismatches, capture again, then obtain approval. The source references are not background images.
5. Native Android and iPhone browser testing must be done separately. Verify actual persistence and offline restart. This checkpoint is NOT V1.0 acceptance.
