# Chromebook Verification Procedure

Use this procedure to produce build evidence for the Android/core engineering branch.

## Target branch

`agent/alpha-10.25-android-invariant-foundation`

## 1. Synchronize without rewriting history

```bash
git fetch origin
git switch agent/alpha-10.25-android-invariant-foundation
git pull --ff-only origin agent/alpha-10.25-android-invariant-foundation
```

If the branch is not present locally:

```bash
git fetch origin agent/alpha-10.25-android-invariant-foundation
git switch --track origin/agent/alpha-10.25-android-invariant-foundation
```

Do not force-push.

## 2. Optional local proof

If the Chromebook environment has the required Android/Java toolchain:

```bash
chmod +x ./gradlew
./gradlew test
./gradlew assembleDebug
```

A local pass is useful evidence, but the canonical repository proof remains the GitHub Actions run for the exact branch head.

## 3. Trigger repository verification

A personal-authenticated empty commit is sufficient to create a normal branch push event:

```bash
git commit --allow-empty -m "Trigger POLLEN Android verification"
git push origin agent/alpha-10.25-android-invariant-foundation
```

Do not change application files merely to trigger CI.

## 4. Acceptance result

The intended workflow is `POLLEN Android Verification` and should execute:

1. checkout
2. Java 17 setup
3. Android SDK setup
4. `./gradlew test`
5. `./gradlew assembleDebug`
6. upload `pollen-debug-apk`

A run that says `startup_failure` with zero jobs and references the deleted `BuildFailed` workflow is infrastructure metadata noise and is not a Kotlin/build result.

## 5. After a real PASS

Record:

- exact commit SHA
- workflow run
- test PASS
- assembleDebug PASS
- APK artifact

Then begin the two-phone regression defined in `docs/ALPHA_3_PROMOTION.md`.

## 6. Do not merge on these signals alone

The following are not build proof:

- GitHub says the PR is mergeable
- source files look correct
- tests merely exist
- a workflow has `startup_failure` before jobs are created

The Android/core PR moves toward merge only after the verifier actually executes successfully.
