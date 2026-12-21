#!/usr/bin/env python3
"""Check English transfer walkthrough labels, local references and action order."""
from pathlib import Path
import re
from urllib.parse import unquote, urlsplit
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
GUIDES = ('docs/USER_GUIDE.md', 'docs/guide/library-and-wormhole.md')


def labels(locale=''):
    values = ROOT / ('app/src/main/res/values' + locale)
    return {node.attrib['name']: node.text for path in values.glob('*.xml')
            for node in ET.parse(path).findall('string')}


def check_recovery(strings):
    for message in ('live_file_limit_error', 'size_send_repair'):
        if strings['live_limit_title'] not in strings[message]:
            raise ValueError(f'{message} must name the file transfer limit control')
    if strings['live_transfer_settings'] not in strings['size_send_repair']:
        raise ValueError('Missing transfer settings destination')


def check_flow(summary, detail, strings):
    for text in (summary, detail):
        for stale in ('07-library-clear.png', 'Receive live', 'Library → Send live', 'Transport acknowledged', '**File limit**', 'Transfer servers'):
            if stale in text:
                raise ValueError(f'Obsolete guide reference: {stale}')
        for key in ('live_entry_send', 'live_entry_receive', 'live_create_reviewed_code',
                    'live_mode_preview_short', 'live_mode_file_short'):
            if strings[key] not in text:
                raise ValueError(f'Missing transfer label: {strings[key]}')
    def ordered(section, keys):
        for key in keys.split():
            label = strings[key]
            _, found, section = section.partition(label)
            if not found:
                raise ValueError(f'Missing or out of order: {label}')
    send = detail.split('## Part 2 —', 1)[-1].split('## Part 3 —', 1)[0]
    receive = detail.split('## Part 3 —', 1)[-1].split('### How long', 1)[0]
    for section in (send, receive):
        if strings['live_tor_this_transfer'] not in section:
            raise ValueError('Missing transfer route label')
    ordered(send, 'live_entry_send live_choose_file live_send live_review_send live_create_reviewed_code live_ack_title')
    ordered(receive, 'live_entry_receive live_how_receive live_mode_preview_short live_mode_file_short '
                     'live_review_connection live_receive_review_connect live_save live_save')


def prose(text):
    """Exclude fenced examples from link, heading and action checks."""
    fence = None
    lines = []
    for line in text.splitlines():
        if fence:
            if re.fullmatch(r' {0,3}' + fence[0] + '{' + str(len(fence)) + r',}[ \t]*', line):
                fence = None
            continue
        opening = re.match(r'^ {0,3}(`{3,}|~{3,})(.*)$', line)
        if opening and not (opening[1][0] == '`' and '`' in opening[2]):
            fence = opening[1]
        else:
            lines.append(line)
    return '\n'.join(lines)


def check_links(path):
    for pair in re.findall(r'\]\(([^)]+)\)|src="([^"]+)"', prose(path.read_text())):
        link = urlsplit(pair[0] or pair[1])
        if link.scheme or link.netloc:
            continue
        target = path.parent / unquote(link.path) if link.path else path
        if not target.is_file():
            raise ValueError(f'{path}: missing {target}')
        if link.fragment:
            headings = re.findall(r'^#+ +(.+)$', prose(target.read_text()), re.M)
            ids = {re.sub(r'[^\w -]', '', h.lower()).replace(' ', '-') for h in headings}
            if unquote(link.fragment) not in ids:
                raise ValueError(f'{path}: missing #{link.fragment} in {target}')


if __name__ == '__main__':
    for locale in ('', '-cs', '-es', '-ru'):
        check_recovery(labels(locale))
    files = [ROOT / guide for guide in GUIDES]
    for path in files:
        check_links(path)
    check_flow(prose(files[0].read_text()), prose(files[1].read_text()), labels())
    print('Transfer guide labels, sequences and local links passed. Inspect screenshots and rendered controls separately.')
