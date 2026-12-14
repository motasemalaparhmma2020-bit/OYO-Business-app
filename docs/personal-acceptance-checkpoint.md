# Local personal acceptance — next checkpoint

No production or commercial code changed. This checkpoint strengthens the actual test runner, not the application feature set.

- The UI runner now asserts the resulting cash balance (750 YER), the budget's 66% consumption, persistence after reload, and a further 50 YER offline expense that leaves 700 YER after cold reload. It saves a Playwright trace, screenshots, explicit results, and optional Pixelmatch normalized diagnostics. Normalized screenshots with different amounts are not strict visual acceptance.
- Run from a clean, synchronized main checkout, after installing the previously approved local test dependencies:
  `python scripts/run-personal-acceptance.py --headed`
- The command runs Gradle check, Android debug build, Wasm production build, Web Crypto, Pixelmatch self-tests, IndexedDB browser tests and real UI checks against the fresh local distribution with its generated Service Worker. Each stage gets a log; evidence is under build/personal-acceptance/<commit>. It will not run UI against old build output if the new build fails. It never deploys, modifies Git history, installs npm/Python packages, or attaches to real customer accounts. No hosted CI minutes are enabled.
- Live Cloudflare version.txt returned 96df91fd572bf16c9dc21b581f0b0fb9e24a123b (HTTP 200) during this checkpoint, older than the then-current main 54cb5b5.
- Four isolated personal engine scenario checks were re-run from the retained JVM harness; the PersonalRepository source Git blob 4f7b18ec75bc80d3517c17155ce5e15204d4f41e matches main exactly. All four passed. This is not a Compose, SQLite, IndexedDB or device build test.
- The new orchestration and updated UI test have not been executed in a full platform environment. Local Gradle/Android SDK and a browser allowed to navigate test pages are unavailable in the editing environment. No real UI or Pixelmatch application comparison result is claimed.
- After local execution, fix actual build and test failures, compare equivalent-data screenshots, and run Android device acceptance before certifying V1.0. Keep commercial development frozen.
