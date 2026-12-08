# Agent prompt: build the merged Android APK with GitHub Actions

Copy the prompt below to the coding agent that has access to the repository. It is written to avoid making unrelated source changes and to deliver a verifiable APK.

---

## Prompt

You are asked to build and deliver a **debug APK** for this repository using GitHub Actions.

### Repository and source

- Repository: `https://github.com/kkc08/kklogger-app`
- Build the latest `main` branch. The reference music UI integration was merged in commit `30ff6b708898bc69860b2aac0d42fad3eb0a462c`; verify that the `main` commit you build contains it.
- Do not build an old feature-branch SHA or reuse an APK from an earlier run.

### Build procedure

1. Confirm you can access the repository and its **Actions** tab. Do not request or paste passwords, access tokens, or other credentials into chat or files.
2. Inspect `.github/workflows/android-apk.yml` before starting. Use the existing **Build Android APK** workflow; do not replace the build setup.
3. Run the workflow manually on `main` (`workflow_dispatch`) with the optional JVM tests left disabled for an APK-only build. The workflow prepares the embedded Flutter module and runs `:app:assembleDebug` on its hosted runner.
4. Wait for that exact run to finish. Confirm its source branch is `main`, record its head commit SHA, and inspect the **Assemble debug APK** and **Upload debug APK** steps.
5. If the run succeeds, download the `Notepad-debug-apk` artifact from that exact run, extract `app-debug.apk`, and verify that the file exists and is non-empty. Compute and report its SHA-256 and size.
6. Provide the user the exact run URL and a direct artifact download route (the artifact ZIP is available from the run's **Artifacts** section for 14 days). If artifact upload fails but the workflow's fallback creates a draft release, provide the draft-release URL and explain that access is limited to repository collaborators.

### Failure handling and safety

- If GitHub refuses to start a runner because of billing, spending limits, repository Actions policy, or permissions, report the exact blocker and run URL. Do not claim an APK was built and do not try to bypass account restrictions.
- If compilation fails, read the workflow summary/build log and make only the minimal necessary fix on a dedicated branch. Open a pull request; do not push directly to `main`, force-push, or change unrelated app code. After that fix is merged, build the new `main` commit and report that SHA.
- If artifact storage is full, let the workflow's existing draft-release fallback run; do not upload a stale APK or claim the build succeeded when assembly failed.
- The workflow produces a **debug-signed testing APK**, not a production/release-signed APK. State this in the delivery note.
- Never expose credentials, modify billing settings, or disable required security protections.

### Final response

Report all of the following:

- Build result and exact `main` commit SHA.
- GitHub Actions run URL.
- APK download link and whether it is a temporary artifact or draft-release asset.
- APK filename, byte size, and SHA-256.
- Any limitation such as expiry or collaborator-only access.

---
