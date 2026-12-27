# Design skills

Third-party skills for Claude Code, used when designing and building the interface. They are not part of the application and nothing in `backend/` or `frontend/` depends on them. Each folder contains its licence.

| Skill | Source | Version | Licence |
|---|---|---|---|
| `frontend-design` | Anthropic's `frontend-design` plugin | 1.1.1 | Apache-2.0 |
| `impeccable` | [pbakaus/impeccable](https://github.com/pbakaus/impeccable) | 4.13.21, commit `6e77654` | Apache-2.0 |
| `ui-ux-pro-max` | [nextlevelbuilder/ui-ux-pro-max-skill](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill) | 2.15.0, commit `6232af2` | MIT |
| the remaining 15 folders | [emilkowalski/skills](https://github.com/emilkowalski/skills) | commit `3ee2f06` | MIT |

## What was left out

- `impeccable`: the hooks that run on every file edit, the subagents and the browser extension.
- `ui-ux-pro-max`: its tests, and the other skills in that repository (banners, slides, branding).
- `emilkowalski/skills`: `write-swift` and `animate-expo`, which are for mobile applications. `ask-emil` still mentions them.

## Good to know

- `impeccable` downloads its engine, a ready-built program, from its author's GitHub releases to `~/.impeccable` the first time one of its commands runs. The launcher checks the file against `impeccable/scripts/engine-checksums.txt`. Without it, the written guidance still works.
- `ui-ux-pro-max` needs Python 3 for its search. It only reads its own data files and does not use the network.
- The skills are guidance. `CLAUDE.md` and the owner's decisions come first.
