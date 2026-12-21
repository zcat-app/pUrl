#!/usr/bin/env python3
"""Propose verification coverage by behavior. Never executes tests or awards a pass."""
import argparse
import json
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
# Include indirect consumers whose assertions depend on a default without naming it.
GROUPS = {
    'settings': ('SettingsActivity SettingsPresentation SettingsSurfaces size_limits', ''),
    'archive': ('ArchiveLimits ArchiveLimitSettings ArchiveStorageFixture ArchiveTestLimits',
                'ArchiveLimitsTest ArchiveSnapshotDeviceTest ExtractSelectedContentDeviceTest '
                'PrivateLibraryDeviceTest RawLargeDeviceTest OwnedContentServiceRecoveryTest'),
    'transfer': ('OwnedLiveDeadline LiveFilePolicy PrivateLibrarySession PrivateLibraryActivity '
                 'ReceiveLimits LiveDeliveryDeviceTest S5LiveTransferDeviceTest live_strings transfer_flow_strings',
                 'LiveFilePolicyTest OwnedLiveDeadlineTest LiveDeliveryDeviceTest '
                 'OwnedLiveRecoveryDeviceTest S5LiveTransferDeviceTest'),
}
REQUIRES = {'archive': {'settings', 'transfer'}, 'transfer': {'settings'}}
GUIDES = {'docs/USER_GUIDE.md', 'docs/guide/library-and-wormhole.md'}


def changed(base):
    def git(*args):
        data = subprocess.check_output(['git', *args], cwd=ROOT)
        return set(data.decode().rstrip('\0').split('\0')) if data else set()
    tree = subprocess.check_output(['git','rev-parse','--verify','--end-of-options',base+'^{tree}'],
                                   cwd=ROOT, text=True).strip()
    return git('diff','--no-renames','--name-only','-z',tree,'--') | git('ls-files','--others','--exclude-standard','-z')


def control_callers(controls):
    hits = {name: [] for name in controls}
    if not hits:
        return hits
    pattern = re.compile(r'\b(?:' + '|'.join(map(re.escape, hits)) + r')\b')
    src = ROOT / 'app/src'
    for path in sorted(src.rglob('*')):
        if path.relative_to(src).parts[0] == 'main' or path.suffix not in {'.java', '.kt', '.xml'}:
            continue
        if not path.is_file():
            continue
        for line, text in enumerate(path.read_text().splitlines(), 1):
            for token in set(pattern.findall(text)):
                hits[token].append(f'{path.relative_to(ROOT).as_posix()}:{line}')
    return hits


def plan(paths, behaviors):
    groups = set(behaviors)
    unmatched = []
    for path in sorted(paths):
        hits = set()
        if path.startswith('app/src/') and path.endswith(('.xml', '.java')):
            hits = {key for key, (owners, _) in GROUPS.items() if Path(path).stem in owners.split()}
        if path in GUIDES:
            hits.add('guide')
        if not hits:
            unmatched.append(path)
        groups.update(hits)
    pending = list(groups)
    while pending:
        for dependency in REQUIRES.get(pending.pop(), ()):
            if dependency not in groups:
                groups.add(dependency)
                pending.append(dependency)
    if 'transfer' in groups:
        groups.add('guide')
    tests, references_only, fixtures = {}, {}, []
    wanted = {name for key, (_, names) in GROUPS.items() if key in groups for name in names.split()}
    symbols = [symbol for key, (owners, _) in GROUPS.items() if key in groups for symbol in owners.split()]
    references = re.compile(r'\b(?:' + '|'.join(symbols) + r')\b') if symbols else None
    for path in sorted((ROOT/'app/src').rglob('*.java')) if symbols else ():
        rel = path.relative_to(ROOT).as_posix()
        source = path.relative_to(ROOT/'app/src').parts[0]
        if source == 'main':
            continue
        reasons = []
        if path.stem in wanted:
            reasons.append('behavior')
            wanted.remove(path.stem)
        if source == 'settingsHostTest' and 'settings' in groups:
            reasons.append('settings layout and navigation')
        match = references.search(path.read_text())
        if match:
            reasons.append('references ' + match[0])
        if reasons:
            if path.stem.endswith('Test'):
                target = references_only if all(reason.startswith('references ') for reason in reasons) else tests
                target[rel] = reasons
            else:
                fixtures.append(rel)
    if 'settings' in groups and not any('/settingsHostTest/' in p for p in tests):
        wanted.add('settingsHostTest')
    return dict(behaviors=sorted(groups), tests=tests, inspect_references=references_only, inspect_fixtures=fixtures,
                check_transfer_guide='guide' in groups, missing=sorted(wanted),
                unmapped_paths=unmatched, status='manual coverage review required')


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--base', help='compare this Git tree with the worktree including untracked files')
    cli.add_argument('--behavior', choices=[*GROUPS,'guide'], action='append', default=[])
    cli.add_argument('--control', action='append', default=[], help='bare resource name to trace in tests and fixtures')
    args = cli.parse_args()
    if any(not re.fullmatch(r'[A-Za-z_][A-Za-z_0-9]*', name) for name in args.control):
        cli.error('Use a bare resource name such as action_reload')
    if not (args.base or args.behavior or args.control):
        cli.error('Choose --base, --behavior or --control')
    result = plan(changed(args.base) if args.base else [], args.behavior)
    if args.control:
        callers = control_callers(args.control)
        result['control_callers'] = callers
        result['missing'].extend('control ' + name for name, hits in callers.items() if not hits)
    print(json.dumps(result, indent=2))
    raise SystemExit(1 if result['missing'] or result['unmapped_paths'] else 0)
