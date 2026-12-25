"""Check the frozen pURL preview inventory and design decisions."""
import csv
from decimal import Decimal
from pathlib import Path
import re
import sys

FIELDS = 'id clarity theme appeal reference matched viewport family objections evidence'.split()


def check(inventory, report):
    expected = Path(inventory).read_text(encoding='utf-8').splitlines()
    if not expected or any(not item.strip() for item in expected) or len(set(expected)) != len(expected):
        yield 'Invalid or duplicate capture IDs in inventory'
        return
    seen = set()
    with open(report, encoding='utf-8', newline='') as stream:
        rows = csv.DictReader(stream, delimiter='\t')
        if rows.fieldnames != FIELDS:
            yield 'Expected TSV columns ' + ', '.join(FIELDS)
            return
        for row in rows:
            key = row['id']
            if key not in expected or key in seen:
                yield f'Unexpected or duplicate capture {key}'
            seen.add(key)
            if None in row or None in row.values() or not row['evidence'].strip():
                yield f'{key} missing evidence or malformed row'
                continue
            for field in FIELDS[1:4]:
                value = row[field]
                if not re.fullmatch(r'(?:[1-9]\.\d|10\.0)', value) or Decimal(value) < Decimal('9.3'):
                    yield f'{key} {field} {value}'
            for field in FIELDS[4:9]:
                if row[field] != 'PASS':
                    yield f'{key} {field} {row[field]}'
    for key in sorted(set(expected) - seen):
        yield f'Missing capture {key}'


if __name__ == '__main__':
    if len(sys.argv) != 3:
        sys.exit('Usage: check-design-review.py expected.txt review.tsv')
    problems = list(check(*sys.argv[1:]))
    if problems:
        sys.exit('\n'.join(problems))
    print('Records complete. Lead visual inspection and owner approval still required.')
