# Updating the Glacier Android TV fork

| Ref | Purpose |
| --- | --- |
| `main` → `origin/main` | Development and tested TV builds for this fork, across device brands. |
| `upstream/main` | Latest original project commit seen by `git fetch upstream`. |
| `upstream-base` → `origin/upstream-base` | Exact original project commit through which changes have been reviewed, merged and tested in fork `main`. |
| `codex/upstream-sync-<sha>` | Temporary integration branch in a separate worktree. |

Two ancestry checks describe a healthy published state. The upstream base is an ancestor of fork `main`, and the next upstream candidate descends from that base. A merge commit records both parents. Its message records any upstream behavior deliberately adapted or deferred by the fork.

## One-time migration from sony-deploy

At the time of the proposal, `origin/main` was at `c946f9c3`, the tested fork was at `48182c03` on `sony-deploy`, and merge `6097f4c5` had integrated upstream `602afc5f`.

1. Fetch both remotes. Verify that local and remote `main` are ancestors of the tested `sony-deploy` tip and that local and remote `sony-deploy` agree. Reassess the migration if new work has appeared.
2. Set local `main` to track the fork with `git branch --set-upstream-to=origin/main main`. Switch to `main` and run `git merge --ff-only sony-deploy`. This preserves the history already published on both branches.
3. Create the initial local marker with `git branch --no-track upstream-base 602afc5f`. Keep `sony-deploy` at the deployed commit during the transition. Include this handbook in fork history before starting the integration.
4. Follow the update procedure below. Publish the tested pair together, then set the marker's tracking branch with `git branch --set-upstream-to=origin/upstream-base upstream-base`.

## Review and integrate an update

Run the following examples in PowerShell. Continue past each Git or Gradle command only after it succeeds.

1. Fetch `origin` and `upstream` with `git fetch --no-tags origin` and `git fetch --no-tags upstream`. For an established fork, fast-forward local `main` and `upstream-base` to include their published tips. Start from the intended fork commit with a clean worktree. Check `git merge-base --is-ancestor upstream-base main`.
2. Pin one upstream commit for review. The log lists incoming commits and the diff shows their combined changes.

   ```powershell
   $target = git rev-parse upstream/main
   git merge-base --is-ancestor upstream-base $target
   git log --oneline "upstream-base..$target"
   git diff --stat upstream-base $target
   ```

3. If only individual fixes are wanted for now, cherry-pick them with `-x` on a separate branch from `main`, test them and keep the marker at the last fully reviewed merge. For a full sync, create an integration worktree from fork `main` and run the merge there.

   ```powershell
   $short = git rev-parse --short=8 $target
   $branch = "codex/upstream-sync-$short"
   $worktree = Join-Path $env:USERPROFILE ".codex/worktrees/upstream-sync-$short/glacier-androidtv"
   git worktree add -b $branch $worktree main
   git -C $worktree merge --no-ff --no-commit $target
   ```

4. Review the merged result against both parents. If Git reports conflicts, resolve them in the integration worktree and stage the resolutions. Run `git -C $worktree commit` to finish the merge. Record the pinned SHA, fork-specific decisions and any follow-up work in its message.
5. From the integration worktree run `.\gradlew.bat detekt testDebugUnitTest lintDebug assembleDebug`. Install an emulator-compatible APK from that same commit and test with the D-pad. For home changes, navigate from Spotlight through multiple rows and back, checking the pinned header, row headings and restored focus. Exercise other affected fork features, such as playback or offline geodata, according to the incoming changes. Record the tested commit and results.

## Publish the tested pair

From the main checkout, verify that the tested integration tip contains both the current fork `main` and the pinned upstream commit. If development has moved ahead, integrate the new fork commits and retest the resulting tip first. Then run each step in order.

```powershell
git switch main
git merge --ff-only $branch
git merge-base --is-ancestor $target main
git switch upstream-base
git merge --ff-only $target
git switch main
git push --atomic origin main:main upstream-base:upstream-base
git ls-remote origin refs/heads/main refs/heads/upstream-base
```

The two remote SHAs should match local `main` and the pinned `$target` respectively. A rejected atomic push leaves both remote refs at their previous values. Fetch and check the reason before retrying. Once the remote tips match and the integration worktree is clean, remove it with `git worktree remove $worktree` and delete the merged branch with `git branch -d $branch`.

The base branch and merge history are sufficient for normal updates. An optional annotated tag such as `deploy/sony-living-room/YYYY-MM-DD` can identify the exact fork commit installed on a particular device. Push that tag explicitly. Tags beginning with `v` trigger the project's release workflow.
