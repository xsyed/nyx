# Nyx for Android

Use **Nyx** as the app name in documentation and user-facing text. Stream and Flyby are design references.

Read CONTEXT.md, android-plan/brief.md, the relevant numbered task and the referenced design before work. The original HTML and reference images are immutable. Treat fixture numbers as synthetic. Never include private records, local settings or keys in Git or evidence.

## Approval and ownership

- Planning and Pixel-9 workflow preparation are authorized. Wait for explicit implementation approval before creating an Android baseline or changing Django. Require separate review of the baseline and exact batch before running Android Loop. Leave the queue disabled until approved.
- Keep Django work in its own project and follow its local instructions. Do not run Django tasks through the Android queue.
- Commit completed, checked work locally in the owning repository. Never stage unrelated changes. Wait for the owner to provide the GitHub repository and branch. No automatic push, deployment, release signing or publication.

## Android queue

- Only the coordinator may launch the loop. Never launch it inside a worker or review. Use the dedicated Pixel-9 alone, synthetic debug data and one runner at a time.
- Workers may edit only app/src for the approved task. No Git operations by workers or reviewers. The coordinator owns commits after passing evidence and independent review.
- Preserve existing tests. Block on missing requirements, setup or dependencies. Keep all reports and actual screenshots in .android-loop. Inspect failures before resuming.
