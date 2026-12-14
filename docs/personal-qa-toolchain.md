# OYO Personal QA toolchain

Owner-approved workflow: Firecrawl Interact / ChatGPT Cloud Browser for read-only public checks when supported; local Playwright MCP, Chrome DevTools MCP, Agent Browser and Pixelmatch for engineering acceptance. Never attach to a real customer's financial profile, never clear live data, never alter commercial screens.

## Local MCP setup
Use a supported MCP client on Windows. Merge the example config into the client's existing configuration, do not replace unrelated servers. Use isolated test profiles. No automatic account or extension attachment.
- Playwright MCP: https://github.com/microsoft/playwright-mcp
- Chrome DevTools MCP: https://github.com/ChromeDevTools/chrome-devtools-mcp
- Agent Browser (CLI, not required as a second MCP): https://github.com/vercel-labs/agent-browser
  Install with npm install -g agent-browser, then agent-browser install. Check its published Node version requirements before installing.
- Run Gradle check and Android/Wasm build first. Use local WebGL2-capable Chrome, and run scripts/test-personal-ui.py against the actual local build. Inspect console, network, storage, performance traces and failed controls with DevTools. Use synthetic data only.

## Pixelmatch
From repo root, run:
    npm --prefix tools/visual-qa install
    npm --prefix tools/visual-qa test
    node tools/visual-qa/compare.mjs reference.png actual.png diff.png 0 0

Pixelmatch 7.1.0 and pngjs 7.0.0 are pinned in a separate QA-only package; no dependency in the production app. Strict comparison expects equal-sized PNGs, rejects mismatched dimensions, and returns nonzero on excess mismatch. The last arguments are maximum mismatched percentage and color threshold. Zero/zero is strict. Report any tolerance explicitly. Convert the approved WebP to PNG losslessly before comparing; do not edit the source files. Compare matching viewport, device scale, fonts, state, data and system inset treatment. Do not confuse resized diagnostic images or differing example balances with a pixel-perfect certification.

## Actual evidence on 2026-12-14
The bundled Pixelmatch implementation in local Python Playwright was executed against the decoded RGBA pixels of the four verified 941x1672 approved WebP files. For each: identical input reported zero, and a controlled 10x10 region modification reported exactly 100 changed pixels. Eight assertions passed. This validates the comparison engine on reference inputs, not the app UI. The new standalone npm package could not be installed in this environment (npm DNS EAI_AGAIN); its own tests are authored but not run. MCP servers are not connected here. Previous Firecrawl Interact tests were blocked by WebGL2 and Cloud Browser by unavailable credits. No real app screenshots or successful button tests are claimed. Local acceptance remains mandatory.
