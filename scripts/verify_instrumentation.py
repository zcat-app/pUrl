"""Require one exact AndroidJUnitRunner start, pass and final result."""
from pathlib import Path
import sys


def verify(raw, selected):
    cls, method = selected.split('#')
    lines = raw.splitlines()
    def values(prefix):
        return [line[len(prefix):] for line in lines if line.startswith(prefix)]
    for key, expected in (('class', cls), ('test', method), ('numtests', '1')):
        if values('INSTRUMENTATION_STATUS: ' + key + '=') != [expected, expected]:
            raise ValueError(f'Unexpected instrumentation {key} for {selected}')
    if (values('INSTRUMENTATION_STATUS_CODE: ') != ['1','0'] or
            values('INSTRUMENTATION_CODE: ') != ['-1'] or
            lines.count('OK (1 test)') != 1 or 'FAILURES!!!' in raw or 'shortMsg=' in raw):
        raise ValueError(f'Incomplete or failed instrumentation for {selected}')


if __name__ == '__main__':
    verify(Path(sys.argv[1]).read_text(), sys.argv[2])
