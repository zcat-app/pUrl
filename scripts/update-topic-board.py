#!/usr/bin/env python3
"""Refresh the planning index from canonical ticket front matter."""

from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
INDEX = ROOT / "docs/plan/README.md"
START = "<!-- topic-board:start -->"
END = "<!-- topic-board:end -->"
GROUPS = {
    "Completed": {"done"},
    "New": {"pending"},
    "In progress": {"in-progress", "in-review"},
    "Paused": {"deferred", "abandoned"},
}


def main():
    groups = {name: [] for name in GROUPS}
    for path in sorted((ROOT / "docs/plan/tickets").glob("P-*.md")):
        source = path.read_text()
        if not source.startswith("---\n"):
            raise ValueError(f"Missing ticket front matter: {path}")
        fields = {}
        for line in source.split("---", 2)[1].splitlines():
            if line and not line[0].isspace() and ":" in line:
                key, value = line.split(":", 1)
                fields[key] = value.strip()
        status = fields["status"]
        group = next((name for name, values in GROUPS.items() if status in values), None)
        if group is None:
            raise ValueError(f"Unknown status {status!r}: {path}")
        title = fields["title"].replace("|", "\\|")
        if status in {"in-review", "abandoned"}:
            title += f" ({status})"
        groups[group].append(
            f"| [{fields['id']}](tickets/{path.name}) | {title} |"
        )

    lines = [START, "## Topic status board", "",
             "Generated from ticket statuses with `python3 scripts/update-topic-board.py`.",
             "Edit the ticket status, then regenerate; do not edit these rows manually.",
             "Completed means the ticket's recorded scope, including any stated limitations.",
             "In progress includes review; Paused includes deferred work. These are topic",
             "states, not an indication that an agent is currently running.", ""]
    for name in ("New", "In progress", "Paused", "Completed"):
        rows = groups[name]
        lines.extend([f"### {name} ({len(rows)})", ""])
        if rows:
            lines.extend(["| Topic | Scope |", "| --- | --- |", *rows, ""])
        else:
            lines.extend(["None.", ""])
    lines.append(END)

    current = INDEX.read_text()
    if current.count(START) != 1 or current.count(END) != 1:
        raise ValueError("Expected exactly one topic-board marker pair")
    before, rest = current.split(START, 1)
    _, after = rest.split(END, 1)
    INDEX.write_text(before + "\n".join(lines) + after)


if __name__ == "__main__":
    main()
