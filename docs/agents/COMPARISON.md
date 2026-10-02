# Initialization and Claude guide comparison

Compared on 2026-10-01. The two inputs are:

1. [INIT.md](INIT.md): a repository-derived initialization scaffold, generated
   directly because interactive `/init` was unavailable in this session.
2. [CLAUDE.original.md](CLAUDE.original.md): the exact previous root `CLAUDE.md`,
   retained for review. This snapshot is historical, not active policy.

The original snapshot is byte-for-byte unchanged; its relative paths refer to its
former location at the repository root.

## Findings and merge decisions

| Area | Initialization baseline | Previous Claude guide | Unified result |
| --- | --- | --- | --- |
| Project/layout | Single Android module, source/test/resource map | Product context and detailed screen map | Short map in `AGENTS.md`; screen reference in `docs/ARCHITECTURE.md` |
| Build | Wrapper commands, SDK/AGP/Java versions from checked-in configuration | JDK 21 test workaround and signing practice | Keep both; distinguish Gradle runtime JDK from Java 11 source level |
| Tests | Template-only coverage | Helper test candidates | Keep coverage caveat; correct `TextUtils` advice because `getTopic` uses Android context/resources |
| URL cleaning | Parsing and known-site rule locations | Drop-by-default, fragment support, three rebuild paths | Preserve behavior constraints and identify all callers |
| Tor | General routing caution | Readiness gate and deliberate application-context service lifetime | Preserve both; separate receiver cleanup from service shutdown |
| WebView | Viewer location | OkHttp interception, request-body dependency, archive modes | Preserve design; qualify the claim that WebView never does its own networking |
| Persistence | Realm and preferences | Detached DAO results, destructive schema fallback | Require migration for schema edits; preserve preferences convention |
| Localization | Resource directories | Forced locale and Settings/App integration | Keep resource conventions plus Activity locale requirements |
| Style | Match Java/Activity/static-helper patterns | Detailed UI conventions and serverless intent | Keep concise shared rules; describe local cleaning separately from network browsing |
| Session history | Consult dated handoff | Read handoff first, including unborn Git state | Keep historical record; recheck Git and evidence instead of treating history as permanent policy |
| Process | Focused edits and relevant validation | Handoff proposes a spec/ticket structure | Adopt a lightweight edit/validate/report loop; leave the proposed ticket system undecided |
| Distribution | Unsigned Gradle release | Android Studio signing, screenshots, version bumps | Keep release facts and secret exclusions; leave license/distribution decisions open |
| Agent loading | Codex `AGENTS.md` | Claude-specific root document | One canonical `AGENTS.md` with a `CLAUDE.md` import |

The existing handoff's repository state was still accurate during inspection:
`main` had no commits and the initial project was staged. These files do not
create an initial commit or alter the existing index. The handoff's deep-link
manifest explanation remains a hypothesis; no device validation was performed.

## Active setup

- [AGENTS.md](../../AGENTS.md): shared instructions and essential constraints.
- [CLAUDE.md](../../CLAUDE.md): Claude entry point importing the shared guide.
- [docs/ARCHITECTURE.md](../ARCHITECTURE.md): detailed implementation reference,
  moved from the previous guide and corrected where code inspection warranted it.
- [docs/HANDOFF.md](../HANDOFF.md): unchanged historical findings and proposals.

Edit shared rules in `AGENTS.md`, and subsystem detail in `docs/ARCHITECTURE.md`.
Leave the input snapshots unchanged. A future initialization run should propose
changes against the shared guide, preserving its behavior constraints.

No model preferences, permission overrides, hooks, new skills, or agent orchestration
are needed for this setup. Start a new session at the repository root to load the
shared instructions. In Claude Code, `/context` can show loaded memory files.

## Loading references

- [Codex command reference](https://learn.chatgpt.com/docs/developer-commands?surface=cli)
  documents `/init` as generating an `AGENTS.md` scaffold.
- [Codex instruction discovery](https://learn.chatgpt.com/docs/agent-configuration/agents-md)
  describes root and nested repository instruction loading.
- [Claude Code memory documentation](https://code.claude.com/docs/en/memory)
  documents relative `@path` imports in `CLAUDE.md`. The adapter keeps compatibility
  with clients that do not read `AGENTS.md` directly.
