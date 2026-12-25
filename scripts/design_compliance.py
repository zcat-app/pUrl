"""Reporting compliance engine for pURL/Android design contracts. No automatic UI approval."""
import argparse
from collections import Counter
import csv
from decimal import Decimal, InvalidOperation
import hashlib
import json
from pathlib import Path
import re
import runpy
import sys

ROOT = Path(__file__).resolve().parents[1]
REVIEW = runpy.run_path(str(ROOT / 'scripts/check-design-review.py'))
FIELDS = REVIEW['FIELDS']
IDENTITY = ('capture', 'session', 'transition', 'instance', 'role')
SCOPE = ('skin', 'mode', 'screen', 'state')
LEVEL = {'PASS': 0, 'GAP': 1, 'FAIL': 2}
TOKEN_PREFIX = '$token:'
LAYERS = {
    'global.default': 0,
    'theme': 1,
    'theme.mode': 2,
    'global.invariant': 3,
    'exception': 4,
}
EVALUATORS = {
    'geometry',
    'spacing',
    'first_line_alignment',
    'paint',
    'speech_padding',
    'interactive',
    'semantics',
    'action_states',
    'return_restore',
}
RESTORATION = {'return_capture', 'action_restore', 'action_paint_restore'}
PHASES = ('initial', 'changed', 'returned')
SELECTOR_KEYS = {'backgroundTint', 'textColors', 'strokeColor', 'iconTint'}
SELECTOR_STATES_LEN = 4


def require(condition, message):
    if not condition:
        raise ValueError(message)


def is_int(value):
    return type(value) is int


def is_num(value):
    return type(value) in (int, float)


def unique(items):
    result = {}
    for key, value in items:
        require(key not in result, f'duplicate key {key}')
        result[key] = value
    return result


def checked_number(token):
    number = float(token)
    try:
        exact = Decimal(token)
    except InvalidOperation as error:
        raise ValueError('invalid decimal') from error
    require(exact.is_finite() and exact == Decimal(str(number)), 'lossy JSON number')
    return int(exact) if number.is_integer() else number


def read(path):
    return json.loads(path.read_text(encoding='utf-8'), object_pairs_hook=unique, parse_float=checked_number,
                      parse_constant=lambda x: require(False, f'invalid number {x}'))


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def strings(obj, keys):
    return all(isinstance(obj.get(k), str) and obj[k].strip() for k in keys)


def slugify(heading):
    text = heading.strip().lower()
    text = re.sub(r'[^\w\s-]', '', text)
    return re.sub(r'\s+', '-', text)


def heading_anchors(path):
    anchors = set()
    for line in path.read_text(encoding='utf-8').splitlines():
        match = re.match(r'^#{1,6}\s+(.*?)\s*#*\s*$', line)
        if match:
            anchors.add(slugify(match.group(1)))
    return anchors


def validate_token_table(table, context):
    require(isinstance(table, dict), f'invalid tokens for {context}')
    for key, val in table.items():
        require(isinstance(key, str) and key.strip(), f'invalid token name in {context}')
        require(type(val) in (str, bool, int, float), f'invalid token value {context}.{key}')
        if isinstance(val, str):
            require(not val.startswith(TOKEN_PREFIX),
                    f'indirect token reference disallowed in {context}.{key}: {val}')


def validate_scope(scope, themes, context):
    require(isinstance(scope, dict) and set(scope) <= set(SCOPE), f'invalid scope {context}')
    for key, val in scope.items():
        if isinstance(val, list):
            require(val and all(isinstance(item, str) and item.strip() for item in val),
                    f'invalid scope list {context}.{key}')
            require(len(set(val)) == len(val), f'duplicate scope value {context}.{key}')
        else:
            require(isinstance(val, str) and val.strip(), f'invalid scope value {context}.{key}')
        values = val if isinstance(val, list) else [val]
        if key == 'skin':
            require(all(v in themes for v in values), f'unknown skin in scope {context}')
        if key == 'mode':
            all_modes = {m for t in themes.values() for m in t['modes']}
            require(all(v in all_modes for v in values), f'unknown mode in scope {context}')


def scope_overlaps(a, b):
    for key in SCOPE:
        if key in a and key in b:
            va = set(a[key]) if isinstance(a[key], list) else {a[key]}
            vb = set(b[key]) if isinstance(b[key], list) else {b[key]}
            if not (va & vb):
                return False
    return True


def scope_skin_modes(scope, themes):
    skins = (
        (set(scope['skin']) if isinstance(scope['skin'], list) else {scope['skin']})
        if 'skin' in scope else set(themes)
    )
    modes_filter = None
    if 'mode' in scope:
        modes_filter = set(scope['mode']) if isinstance(scope['mode'], list) else {scope['mode']}
    return {
        (s, m)
        for s in skins
        for m in themes[s]['modes']
        if modes_filter is None or m in modes_filter
    }


def scope_subset(sub, sup):
    """Return True iff every context matched by `sub` is also matched by `sup`."""
    for key, sup_val in sup.items():
        if key not in sub:
            return False
        sub_set = set(sub[key]) if isinstance(sub[key], list) else {sub[key]}
        sup_set = set(sup_val) if isinstance(sup_val, list) else {sup_val}
        if not (sub_set <= sup_set):
            return False
    return True


def strict_scope_subset(sub, sup, themes):
    """Return True iff `sub` matches a non-empty strict proper subset of contexts matched by `sup`."""
    sub_sm = scope_skin_modes(sub, themes)
    sup_sm = scope_skin_modes(sup, themes)
    if not sub_sm or not (sub_sm <= sup_sm):
        return False
    strictly_narrower = sub_sm < sup_sm
    for key in ('screen', 'state', 'profile'):
        if key in sup:
            if key not in sub:
                return False
            sub_set = set(sub[key]) if isinstance(sub[key], list) else {sub[key]}
            sup_set = set(sup[key]) if isinstance(sup[key], list) else {sup[key]}
            if not (sub_set <= sup_set):
                return False
            if sub_set < sup_set:
                strictly_narrower = True
        elif key in sub:
            strictly_narrower = True
    return strictly_narrower


def matches_scope(wanted, scope):
    for key, expected in scope.items():
        if key not in wanted:
            return False
        if isinstance(expected, list):
            if wanted[key] not in expected:
                return False
        elif wanted[key] != expected:
            return False
    return True


def scope_specificity(scope):
    score = 0
    for key in SCOPE:
        if key in scope:
            score += 1 if isinstance(scope[key], list) else 2
    return score


def resolve_expect(expect, token_map, status, rule_id):
    resolved = {}
    for prop, val in expect.items():
        require(isinstance(prop, str) and prop.strip(), f'invalid property name in {rule_id}')
        if isinstance(val, str) and val.startswith(TOKEN_PREFIX):
            name = val[len(TOKEN_PREFIX):]
            require(name in token_map, f'missing token {name} for {rule_id}.{prop}')
            val = token_map[name]
        if isinstance(val, str):
            require(not val.startswith(TOKEN_PREFIX), f'unresolved token {val} in {rule_id}.{prop}')
        require(type(val) in (str, bool, int, float) or (val is None and status == 'proposed'),
                f'invalid expectation {rule_id}.{prop}')
        resolved[prop] = val
    return resolved


def token_refs(expect):
    return {
        val[len(TOKEN_PREFIX):]
        for val in expect.values()
        if isinstance(val, str) and val.startswith(TOKEN_PREFIX)
    }


def validate_rule_common(raw, anchors, themes, layer, is_exception=False):
    require(strings(raw, ['id', 'role', 'authority'])
            and raw.get('status') in ('approved', 'proposed')
            and raw.get('field') in FIELDS[4:9]
            and raw.get('dimension') in FIELDS[1:4]
            and raw.get('verification') in ('measured', 'manual')
            and isinstance(raw.get('expect'), dict) and raw['expect'],
            f"invalid rule {raw.get('id')}")
    if raw['verification'] == 'measured':
        require(raw.get('evaluator') in EVALUATORS,
                f"measured rule {raw['id']} requires valid evaluator")
    else:
        require('evaluator' not in raw or raw['evaluator'] is None,
                f"manual rule {raw['id']} must not declare evaluator")
    doc, sep, slug = raw['authority'].partition('#')
    require(sep == '#' and doc in anchors and slug in anchors[doc],
            f"invalid authority {raw['id']}: {raw['authority']}")
    validate_scope(raw.get('scope', {}), themes, raw['id'])
    if is_exception:
        require(strings(raw, ['overrides', 'rationale']) and bool(raw.get('scope')),
                f"exception {raw['id']} requires non-empty scope, overrides and rationale")
    require(layer in LAYERS, f'unknown layer {layer}')


def check_token_floors(token_map, floors, context):
    for name, floor in floors.items():
        if name in token_map:
            val = token_map[name]
            require(is_num(val) and val >= floor,
                    f'token {name}={val} in {context} violates global floor {floor}')


def check_rule_floors(rule, floors):
    if rule['layer'] == 'exception':
        return
    min_target = floors.get('touchTargetDp')
    if min_target is not None and 'targetDp' in rule['expect']:
        val = rule['expect']['targetDp']
        require(is_num(val) and val >= min_target,
                f"rule {rule['id']}.targetDp={val} violates global floor {min_target}")


def load_catalogue(path):
    """Load schema v2 catalogue and compile layered tokens/invariants/themes/exceptions."""
    data = read(path)
    require(is_int(data.get('version')) and data.get('version') == 2,
            'unsupported catalogue version (expected integer 2)')
    root = path.resolve().parents[2]
    principles = data.get('principles')
    require(isinstance(principles, list) and principles and all(isinstance(p, str) and p.strip() for p in principles),
            'missing principles list')
    anchors = {}
    for doc in principles:
        source = (root / doc).resolve()
        require(source.is_relative_to(root) and source.is_file(), f'missing principle doc {doc}')
        anchors[doc] = heading_anchors(source)

    themes_raw = data.get('themes')
    require(isinstance(themes_raw, dict) and themes_raw, 'catalogue must define themes')
    themes = {}
    for skin, spec in themes_raw.items():
        require(isinstance(skin, str) and skin.strip() and isinstance(spec, dict), f'invalid theme {skin}')
        modes_raw = spec.get('modes')
        require(isinstance(modes_raw, dict) and modes_raw, f'theme {skin} must define modes')
        skin_tokens = spec.get('tokens', {})
        validate_token_table(skin_tokens, f'themes.{skin}')
        modes = {}
        for mode, mspec in modes_raw.items():
            require(isinstance(mode, str) and mode.strip() and isinstance(mspec, dict),
                    f'invalid mode {skin}.{mode}')
            mtokens = mspec.get('tokens', {})
            mroles = mspec.get('roles', [])
            validate_token_table(mtokens, f'themes.{skin}.modes.{mode}')
            require(isinstance(mroles, list), f'invalid mode roles {skin}.{mode}')
            modes[mode] = dict(tokens=mtokens, roles=mroles)
        sroles = spec.get('roles', [])
        require(isinstance(sroles, list), f'invalid roles for theme {skin}')
        themes[skin] = dict(tokens=skin_tokens, modes=modes, roles=sroles)

    global_raw = data.get('global', {})
    require(isinstance(global_raw, dict), 'invalid global section')
    global_tokens = global_raw.get('tokens', {})
    validate_token_table(global_tokens, 'global')
    token_floors = global_raw.get('token_floors', {})
    invariants_raw = global_raw.get('invariants', [])
    global_roles_raw = global_raw.get('roles', [])
    exceptions_raw = data.get('exceptions', [])
    require(isinstance(token_floors, dict)
            and all(isinstance(k, str) and is_num(v) for k, v in token_floors.items())
            and isinstance(invariants_raw, list)
            and isinstance(global_roles_raw, list) and isinstance(exceptions_raw, list),
            'invalid global or exceptions structure')

    check_token_floors(global_tokens, token_floors, 'global.tokens')
    for skin, tspec in themes.items():
        check_token_floors(tspec['tokens'], token_floors, f'themes.{skin}.tokens')
        for mode, mspec in tspec['modes'].items():
            check_token_floors(mspec['tokens'], token_floors, f'themes.{skin}.modes.{mode}.tokens')

    compiled = {}

    def add_compiled(rule):
        rid = rule['id']
        require(rid not in compiled, f'duplicate compiled rule id {rid}')
        check_rule_floors(rule, token_floors)
        compiled[rid] = rule

    # 1. Global invariants (locked: cannot be overridden by themes, only explicit exceptions).
    invariants = []
    for raw in invariants_raw:
        validate_rule_common(raw, anchors, themes, 'global.invariant')
        scope = dict(raw.get('scope', {}))
        expect = resolve_expect(raw['expect'], global_tokens, raw['status'], raw['id'])
        rule = dict(raw, base_id=raw['id'], base_scope=dict(scope), scope=scope, expect=expect,
                    layer='global.invariant', priority=(LAYERS['global.invariant'], 1), locked=True)
        add_compiled(rule)
        invariants.append(rule)

    def check_not_overriding_invariant(rule):
        for inv in invariants:
            if inv['role'] == rule['role'] and scope_overlaps(inv['scope'], rule['scope']):
                overlap_props = set(inv['expect']) & set(rule['expect'])
                if overlap_props:
                    raise ValueError(
                        f"theme rule {rule['id']} cannot override locked global invariant "
                        f"{inv['id']} properties {sorted(overlap_props)}; add an explicit exception"
                    )

    # 2. Global default roles.
    for raw in global_roles_raw:
        validate_rule_common(raw, anchors, themes, 'global.default')
        refs = token_refs(raw['expect'])
        base_scope = dict(raw.get('scope', {}))
        applicable_skins = [
            s for s in themes
            if 'skin' not in base_scope
            or (s in base_scope['skin'] if isinstance(base_scope['skin'], list) else s == base_scope['skin'])
        ]
        skin_varies = any(
            any(ref in themes[s]['tokens'] for ref in refs) or any(ref not in global_tokens for ref in refs)
            for s in applicable_skins
        )
        mode_varies = any(
            any(ref in m['tokens'] for ref in refs)
            for s in applicable_skins for m in themes[s]['modes'].values()
        )
        if not skin_varies and not mode_varies:
            expect = resolve_expect(raw['expect'], global_tokens, raw['status'], raw['id'])
            add_compiled(dict(raw, base_id=raw['id'], base_scope=dict(base_scope), scope=base_scope,
                              expect=expect, layer='global.default',
                              priority=(LAYERS['global.default'], 1), locked=False))
            continue

        for skin in applicable_skins:
            tspec = themes[skin]
            skin_tok = {**global_tokens, **tspec['tokens']}
            skin_mode_varies = any(any(ref in m['tokens'] for ref in refs) for m in tspec['modes'].values())
            if not skin_mode_varies and all(ref in skin_tok for ref in refs):
                scope = dict(base_scope, skin=skin)
                rid = f"{raw['id']}.{skin}"
                expect = resolve_expect(raw['expect'], skin_tok, raw['status'], rid)
                add_compiled(dict(raw, id=rid, base_id=raw['id'], base_scope=dict(base_scope), scope=scope,
                                  expect=expect, layer='global.default',
                                  priority=(LAYERS['global.default'], 0), locked=False))
                continue
            for mode, mspec in tspec['modes'].items():
                if 'mode' in base_scope:
                    allowed_modes = base_scope['mode'] if isinstance(base_scope['mode'], list) else [base_scope['mode']]
                    if mode not in allowed_modes:
                        continue
                mode_tok = {**skin_tok, **mspec['tokens']}
                scope = dict(base_scope, skin=skin, mode=mode)
                rid = f"{raw['id']}.{skin}.{mode}"
                expect = resolve_expect(raw['expect'], mode_tok, raw['status'], rid)
                add_compiled(dict(raw, id=rid, base_id=raw['id'], base_scope=dict(base_scope), scope=scope,
                                  expect=expect, layer='global.default',
                                  priority=(LAYERS['global.default'], 0), locked=False))

    # 3. Per-theme and per-theme-mode roles.
    for skin, tspec in themes.items():
        skin_tok = {**global_tokens, **tspec['tokens']}
        for raw in tspec['roles']:
            base_scope = dict(raw.get('scope', {}))
            require('skin' not in base_scope or base_scope['skin'] == skin,
                    f"theme role {raw.get('id')} scope skin mismatch")
            if 'mode' in base_scope:
                allowed = base_scope['mode'] if isinstance(base_scope['mode'], list) else [base_scope['mode']]
                require(all(m in tspec['modes'] for m in allowed),
                        f"theme role {raw.get('id')} references unknown mode for theme {skin}")
            declared_layer = 'theme.mode' if 'mode' in base_scope else 'theme'
            validate_rule_common(raw, anchors, themes, declared_layer)
            refs = token_refs(raw['expect'])
            declared_scope = dict(base_scope, skin=skin)
            if 'mode' in base_scope and isinstance(base_scope['mode'], str):
                mode = base_scope['mode']
                tok = {**skin_tok, **tspec['modes'][mode]['tokens']}
                expect = resolve_expect(raw['expect'], tok, raw['status'], raw['id'])
                rule = dict(raw, base_id=raw['id'], base_scope=dict(declared_scope), scope=declared_scope,
                            expect=expect, layer='theme.mode', priority=(LAYERS['theme.mode'], 1), locked=False)
                check_not_overriding_invariant(rule)
                add_compiled(rule)
            elif all(ref in skin_tok for ref in refs) and not any(
                any(ref in m['tokens'] for ref in refs) for m in tspec['modes'].values()
            ):
                expect = resolve_expect(raw['expect'], skin_tok, raw['status'], raw['id'])
                rule = dict(raw, base_id=raw['id'], base_scope=dict(declared_scope), scope=declared_scope,
                            expect=expect, layer=declared_layer, priority=(LAYERS[declared_layer], 1), locked=False)
                check_not_overriding_invariant(rule)
                add_compiled(rule)
            else:
                for mode, mspec in tspec['modes'].items():
                    if 'mode' in base_scope:
                        allowed = base_scope['mode'] if isinstance(base_scope['mode'], list) else [base_scope['mode']]
                        if mode not in allowed:
                            continue
                    tok = {**skin_tok, **mspec['tokens']}
                    scope = dict(declared_scope, mode=mode)
                    rid = f"{raw['id']}.{mode}"
                    expect = resolve_expect(raw['expect'], tok, raw['status'], rid)
                    rule = dict(raw, id=rid, base_id=raw['id'], base_scope=dict(declared_scope), scope=scope,
                                expect=expect, layer=declared_layer, priority=(LAYERS[declared_layer], 0), locked=False)
                    check_not_overriding_invariant(rule)
                    add_compiled(rule)

        for mode, mspec in tspec['modes'].items():
            tok = {**skin_tok, **mspec['tokens']}
            for raw in mspec['roles']:
                base_scope = dict(raw.get('scope', {}))
                require('skin' not in base_scope or base_scope['skin'] == skin,
                        f"mode role {raw.get('id')} contradicts theme {skin}")
                require('mode' not in base_scope or base_scope['mode'] == mode,
                        f"mode role {raw.get('id')} contradicts mode {mode}")
                validate_rule_common(raw, anchors, themes, 'theme.mode')
                scope = dict(base_scope, skin=skin, mode=mode)
                expect = resolve_expect(raw['expect'], tok, raw['status'], raw['id'])
                rule = dict(raw, base_id=raw['id'], base_scope=dict(scope), scope=scope, expect=expect,
                            layer='theme.mode', priority=(LAYERS['theme.mode'], 1), locked=False)
                check_not_overriding_invariant(rule)
                add_compiled(rule)

    # 4. Explicit owner exceptions (strict scope containment within target rule; never leaks across themes/states).
    non_exception_rules = list(compiled.values())
    for raw in exceptions_raw:
        validate_rule_common(raw, anchors, themes, 'exception', is_exception=True)
        scope = dict(raw['scope'])
        exact_targets = [r for r in non_exception_rules if r['id'] == raw['overrides']]
        targets = exact_targets or [r for r in non_exception_rules if r.get('base_id') == raw['overrides']]
        require(targets, f"exception {raw['id']} overrides unknown rule {raw['overrides']}")
        require(all(t['role'] == raw['role'] for t in targets),
                f"exception {raw['id']} role {raw['role']} does not match {raw['overrides']}")
        # Scope MUST be strictly narrower than the declared target scope (preventing whole-rule or cross-scope overrides).
        if exact_targets:
            require(strict_scope_subset(scope, exact_targets[0]['scope'], themes),
                    f"exception {raw['id']} scope {scope} is not strictly narrower than target {raw['overrides']} scope {exact_targets[0]['scope']}")
            matched_targets = exact_targets
        else:
            target_base_scope = targets[0]['base_scope']
            require(strict_scope_subset(scope, target_base_scope, themes),
                    f"exception {raw['id']} scope {scope} is not strictly narrower than target {raw['overrides']} scope {target_base_scope}")
            matched_targets = [t for t in targets if scope_overlaps(t['scope'], scope)]
            require(matched_targets, f"exception {raw['id']} scope does not match any target variant")
        target_props = {p for t in matched_targets for p in t['expect']}
        unknown_props = set(raw['expect']) - target_props
        require(not unknown_props,
                f"exception {raw['id']} replaces unknown properties {sorted(unknown_props)} on {raw['overrides']}")

        tok = dict(global_tokens)
        if isinstance(scope.get('skin'), str) and scope['skin'] in themes:
            tok.update(themes[scope['skin']]['tokens'])
            if isinstance(scope.get('mode'), str) and scope['mode'] in themes[scope['skin']]['modes']:
                tok.update(themes[scope['skin']]['modes'][scope['mode']]['tokens'])
        expect = resolve_expect(raw['expect'], tok, raw['status'], raw['id'])
        add_compiled(dict(raw, base_id=raw['id'], base_scope=dict(scope), scope=scope, expect=expect,
                          layer='exception', priority=(LAYERS['exception'], 1), locked=False))

    meta = dict(themes=themes, global_tokens=global_tokens, token_floors=token_floors,
                principles=principles,
                precedence=data.get('precedence', list(reversed(LAYERS.keys()))), raw=data)
    return compiled, meta


def catalogue(path):
    """Return compiled rule dictionary (compatible with static resource audits and callers)."""
    rules, _ = load_catalogue(path)
    return rules


def resolve_property_rules(matches):
    """Apply precedence: exception > global.invariant > theme.mode > theme > global.default."""
    winners = {}
    for rule in matches:
        rank = (rule['priority'], scope_specificity(rule['scope']))
        for prop, target in rule['expect'].items():
            prev = winners.get(prop)
            if prev is None or rank > prev[0]:
                winners[prop] = (rank, rule, target)
            elif rank == prev[0] and prev[1]['id'] != rule['id']:
                raise ValueError(f"ambiguous rules {prev[1]['id']} and {rule['id']} for property {prop}")
    return [(prop, rule, target) for prop, (_, rule, target) in winners.items()]


def effective_expect(rules, role, context):
    """Resolve effective expectations for a role and scope context using full precedence."""
    matches = [r for r in rules.values() if r['role'] == role and matches_scope(context, r['scope'])]
    if not matches:
        return {}
    return {prop: (rule, target) for prop, rule, target in resolve_property_rules(matches)}


def validate_profiles(plan):
    profiles = plan.get('profiles')
    if profiles is None:
        return {}
    require(isinstance(profiles, dict), 'profiles must be an object')
    for name, spec in profiles.items():
        require(isinstance(name, str) and name.strip() and isinstance(spec, dict), f'invalid profile {name}')
        allowed = {'fontScale', 'widthPx', 'heightPx', 'rtl', 'density'}
        require(set(spec) <= allowed and spec, f'invalid profile keys for {name}')
        for key in ('fontScale', 'density'):
            if key in spec:
                require(is_num(spec[key]) and spec[key] > 0, f'invalid {key} in profile {name}')
        for key in ('widthPx', 'heightPx'):
            if key in spec:
                require(is_int(spec[key]) and spec[key] > 0, f'invalid {key} in profile {name}')
        if 'rtl' in spec:
            require(type(spec['rtl']) is bool, f'invalid rtl in profile {name}')
    return profiles


def index(packet, themes=None, profiles=None):
    require(re.fullmatch('[a-f0-9]{64}', packet['build']), 'invalid build SHA-256')
    rows = packet['components']
    require(isinstance(rows, list), 'components must be a list')
    captures = {}
    for row in rows:
        require(strings(row, IDENTITY + SCOPE + ('profile',)), 'incomplete component identity')
        if themes is not None:
            require(row['skin'] in themes and row['mode'] in themes[row['skin']]['modes'],
                    f"unknown skin/mode {row['skin']}/{row['mode']}")
        else:
            require(row['skin'].strip() and row['mode'].strip(), 'unknown skin or mode')
        if profiles:
            require(row['profile'] in profiles, f"unknown profile {row['profile']} not in declared profiles")
        context = tuple(row[k] for k in SCOPE + ('session', 'transition', 'profile'))
        require(captures.setdefault(row['capture'], context) == context,
                f"inconsistent capture {row['capture']}")
    return unique((tuple(row[k] for k in IDENTITY), row) for row in rows)


def verified(row, directory):
    if not strings(row, ('evidence', 'sha256')):
        return False
    path = (directory / row['evidence']).resolve()
    return (path.is_relative_to(directory.resolve()) and path.is_file()
            and path.stat().st_size > 0 and digest(path) == row['sha256'])


def equal(value, target):
    if type(target) in (float, int):
        return type(value) in (float, int) and value == target
    return type(value) is type(target) and value == target


def norm_argb(argb):
    if not isinstance(argb, str):
        return None
    clean = argb.strip().upper().lstrip('#')
    if re.fullmatch(r'[0-9A-F]{8}', clean):
        return '#' + (clean[2:] if clean.startswith('FF') else clean)
    if re.fullmatch(r'[0-9A-F]{6}', clean):
        return '#' + clean
    return None


def valid_selectors(selectors):
    """Require structured 4-state selector map (enabled, pressed, focused, disabled) with primary tint/text."""
    if not isinstance(selectors, dict) or not selectors:
        return False
    if not (set(selectors) <= SELECTOR_KEYS):
        return False
    if not ('backgroundTint' in selectors or 'textColors' in selectors):
        return False
    for arr in selectors.values():
        if not isinstance(arr, list) or len(arr) != SELECTOR_STATES_LEN:
            return False
        if not all(norm_argb(item) is not None for item in arr):
            return False
    return True


def dp_to_px(dp, density):
    return int(Decimal(str(dp)) * density + Decimal('0.5'))


def load_snapshot(path):
    """Read a generic UiAuditSnapshot JSON file, or return None if evidence is not a snapshot."""
    if path.stat().st_size > 2 * 1024 * 1024:
        return None
    raw = path.read_bytes()
    if not raw.lstrip().startswith(b'{'):
        return None
    try:
        snap = json.loads(raw.decode('utf-8'), object_pairs_hook=unique, parse_float=checked_number,
                          parse_constant=lambda x: require(False, f'invalid number {x}'))
    except (UnicodeDecodeError, ValueError, InvalidOperation):
        return None
    if (not isinstance(snap, dict) or snap.get('format') != 'ui-audit-snapshot'
            or not (is_int(snap.get('version')) and snap['version'] == 1)):
        return None
    return snap


def snapshot_profile_tuple(snap):
    viewport = snap.get('viewport')
    if not (isinstance(viewport, dict) and is_int(viewport.get('widthPx')) and viewport['widthPx'] > 0
            and is_int(viewport.get('heightPx')) and viewport['heightPx'] > 0):
        return None
    if not (is_num(snap.get('density')) and is_num(snap.get('fontScale')) and type(snap.get('rtl')) is bool):
        return None
    try:
        density = Decimal(str(snap['density']))
        font_scale = Decimal(str(snap['fontScale']))
    except InvalidOperation:
        return None
    if not (density.is_finite() and Decimal(0) < density <= Decimal(16)
            and font_scale.is_finite() and font_scale > 0):
        return None
    return (density, font_scale, viewport['widthPx'], viewport['heightPx'], snap['rtl'])


def snapshot_node(snap, row, build=None, profiles=None):
    """Verify full snapshot identity (build, capture, session, transition, profile, scope) and extract node."""
    if not snap:
        return None, None, None
    if build is not None and snap.get('build') != build:
        return None, None, None
    for key in ('capture', 'session', 'transition', 'profile'):
        if snap.get(key) != row[key]:
            return None, None, None
    for key in SCOPE:
        if not isinstance(snap.get(key), str) or snap[key].lower() != row[key].lower():
            return None, None, None
    prof = snapshot_profile_tuple(snap)
    if prof is None:
        return None, None, None
    density, font_scale, vw, vh, rtl = prof
    if profiles:
        if row['profile'] not in profiles:
            return None, None, None
        spec = profiles[row['profile']]
        if 'density' in spec and density != Decimal(str(spec['density'])):
            return None, None, None
        if 'fontScale' in spec and font_scale != Decimal(str(spec['fontScale'])):
            return None, None, None
        if 'widthPx' in spec and vw != spec['widthPx']:
            return None, None, None
        if 'heightPx' in spec and vh != spec['heightPx']:
            return None, None, None
        if 'rtl' in spec and rtl != spec['rtl']:
            return None, None, None
    nodes = snap.get('nodes')
    if not isinstance(nodes, dict):
        return None, None, None
    node = nodes.get(row['instance'])
    if not isinstance(node, dict):
        return None, None, None
    return node, density, prof


def valid_restore_node(node):
    """Fail-closed schema check for an action_restore snapshot node."""
    if node.get('kind') != 'action_restore':
        return False
    if node.get('shown') is not True:
        return False
    if not (is_int(node.get('widthPx')) and node['widthPx'] > 0
            and is_int(node.get('heightPx')) and node['heightPx'] > 0):
        return False
    if type(node.get('enabled')) is not bool:
        return False
    if norm_argb(node.get('fillArgb')) is None or norm_argb(node.get('inkArgb')) is None:
        return False
    sw = node.get('strokeWidthPx')
    if not (is_int(sw) and sw >= 0):
        return False
    if sw > 0 and norm_argb(node.get('strokeArgb')) is None:
        return False
    if not valid_selectors(node.get('selectors')):
        return False
    return True


def restore_state_signature(node):
    sw = node['strokeWidthPx']
    return (
        node['enabled'],
        norm_argb(node['fillArgb']),
        norm_argb(node['inkArgb']),
        sw,
        norm_argb(node.get('strokeArgb')) if sw > 0 else None,
        {k: [norm_argb(c) for c in v] for k, v in node['selectors'].items()},
    )


def find_inconsistent_captures(actual, directory, build=None, profiles=None):
    """Detect any capture whose sibling verified snapshot files report conflicting display tuples."""
    seen_profiles = {}
    bad = set()
    for row in actual.values():
        if not verified(row, directory):
            continue
        snap = load_snapshot(directory / row['evidence'])
        if not snap:
            continue
        prof = snapshot_profile_tuple(snap)
        if prof is None:
            continue
        cap = row['capture']
        prev = seen_profiles.get(cap)
        if prev is None:
            seen_profiles[cap] = prof
        elif prev != prof:
            bad.add(cap)
    return bad


def validated_linked_phases(expected, actual, directory, build=None, profiles=None, inconsistent_captures=()):
    """Validate 3-phase restoration groups completely BEFORE allowing any linkage PASS."""
    groups = {}
    for key, row in expected.items():
        if row['role'] in RESTORATION:
            group = tuple(row[k] for k in ('session', 'instance', 'role', 'skin', 'mode', 'screen', 'profile'))
            groups.setdefault(group, []).append(key)
    linked = {}
    for keys in groups.values():
        phases = {key[2]: key for key in keys}
        if len(keys) != 3 or set(phases) != set(PHASES):
            continue
        if not all(key in actual and verified(actual[key], directory)
                   and actual[key]['capture'] not in inconsistent_captures
                   and all(actual[key][k] == expected[key][k] for k in SCOPE + ('profile', 'role'))
                   for key in keys):
            continue
        start_row, changed_row, end_row = (actual[phases[p]] for p in PHASES)
        if not (start_row['state'] == end_row['state'] != changed_row['state']
                and changed_row['sha256'] not in (start_row['sha256'], end_row['sha256'])):
            continue
        start_snap = load_snapshot(directory / start_row['evidence'])
        changed_snap = load_snapshot(directory / changed_row['evidence'])
        end_snap = load_snapshot(directory / end_row['evidence'])
        start_node, _, start_prof = snapshot_node(start_snap, start_row, build=build, profiles=profiles)
        changed_node, _, changed_prof = snapshot_node(changed_snap, changed_row, build=build, profiles=profiles)
        end_node, _, end_prof = snapshot_node(end_snap, end_row, build=build, profiles=profiles)
        if start_node is None or changed_node is None or end_node is None:
            continue
        if not (start_prof == changed_prof == end_prof):
            continue
        if not (start_snap['session'] == changed_snap['session'] == end_snap['session']):
            continue
        if not (valid_restore_node(start_node) and valid_restore_node(changed_node) and valid_restore_node(end_node)):
            continue
        # Intervening changed state must meaningfully differ in visual/interactive state, not merely width jitter.
        if restore_state_signature(start_node) == restore_state_signature(changed_node):
            continue
        for k in keys:
            linked[k] = (start_snap, changed_snap, end_snap, start_node, changed_node, end_node)
    return linked


def measure_dp_square(width, height, expected_dp, density, allowed_px=None):
    if not (is_int(width) and is_int(height)):
        return None
    targets = set(allowed_px) if allowed_px is not None else {dp_to_px(expected_dp, density)}
    if width == height and width in targets:
        return expected_dp
    return f'{width}x{height}px'


def measure_dp_distance(measured_px, expected_dp, density):
    if not is_int(measured_px):
        return None
    return expected_dp if measured_px == dp_to_px(expected_dp, density) else f'{measured_px}px'


def measure_dp_all(px_list, expected_dp, density):
    """Require EVERY measured row/gap pixel value in a non-empty list to match expected_dp."""
    if not isinstance(px_list, list) or not px_list or not all(is_int(v) for v in px_list):
        return None
    target = dp_to_px(expected_dp, density)
    bad = [v for v in px_list if v != target]
    return expected_dp if not bad else f'{px_list}px'


def snapshot_measurement(path, row, evaluator, full_expect, build=None, profiles=None):
    """Fail-closed generic runtime JSON snapshot evaluator. Works identically for XML and imperative Java UI."""
    snap = load_snapshot(path)
    node, density, _ = snapshot_node(snap, row, build=build, profiles=profiles)
    if node is None:
        return None

    kind = node.get('kind')
    values = {}

    if evaluator == 'geometry':
        if kind not in ('help_geometry', 'back_geometry', 'delete_action') or node.get('shown') is not True:
            return {}
        target_dp = full_expect.get('targetDp')
        if kind in ('help_geometry', 'back_geometry') and is_num(target_dp):
            if is_int(node.get('widthPx')) and is_int(node.get('heightPx')):
                values['targetDp'] = measure_dp_square(node['widthPx'], node['heightPx'], target_dp, density)
        if kind == 'help_geometry':
            if is_num(full_expect.get('faceDp')) and is_int(node.get('faceWidthPx')) and is_int(node.get('faceHeightPx')):
                face_dp = full_expect['faceDp']
                allowed = {dp_to_px(face_dp, density)}
                if is_num(target_dp) and target_dp > face_dp:
                    inset_dp = (Decimal(str(target_dp)) - Decimal(str(face_dp))) / Decimal(2)
                    target_px = dp_to_px(target_dp, density)
                    allowed.add(target_px - 2 * dp_to_px(inset_dp, density))
                    # Android InsetDrawable resolves dp insets via complexToDimensionPixelOffset (truncating).
                    allowed.add(target_px - 2 * int(inset_dp * density))
                values['faceDp'] = measure_dp_square(node['faceWidthPx'], node['faceHeightPx'],
                                                     face_dp, density, allowed)
            if is_num(full_expect.get('glyphDp')) and is_int(node.get('glyphWidthPx')) and is_int(node.get('glyphHeightPx')):
                glyph_dp = full_expect['glyphDp']
                direct = dp_to_px(glyph_dp, density)
                allowed = {direct}
                if is_num(target_dp) and target_dp > glyph_dp:
                    pad_dp = (Decimal(str(target_dp)) - Decimal(str(glyph_dp))) / Decimal(2)
                    allowed.add(min(direct, dp_to_px(target_dp, density) - 2 * dp_to_px(pad_dp, density)))
                values['glyphDp'] = measure_dp_square(node['glyphWidthPx'], node['glyphHeightPx'],
                                                      glyph_dp, density, allowed)
        if kind == 'back_geometry':
            for prop, px_key in (('leadingInsetDp', 'leadingInsetPx'), ('titleGapDp', 'titleGapPx')):
                if is_int(node.get(px_key)) and is_num(full_expect.get(prop)):
                    values[prop] = measure_dp_distance(node[px_key], full_expect[prop], density)
        if kind == 'delete_action':
            if is_int(node.get('gapPx')) and is_num(full_expect.get('gapDp')):
                values['gapDp'] = measure_dp_distance(node['gapPx'], full_expect['gapDp'], density)
            for flag in ('outlined', 'aboveSave', 'fixedFooter'):
                if type(node.get(flag)) is bool:
                    values[flag] = node[flag]

    elif evaluator == 'spacing':
        if kind != 'spacing' or node.get('shown') is not True:
            return {}
        row_count = node.get('rowCount')
        if not (is_int(row_count) and row_count >= 1):
            return {}
        if is_int(node.get('firstGapPx')) and is_num(full_expect.get('firstGapDp')):
            values['firstGapDp'] = measure_dp_distance(node['firstGapPx'], full_expect['firstGapDp'], density)
        between = node.get('betweenGapsPx')
        if row_count >= 2 and isinstance(between, list) and len(between) == row_count - 1 and is_num(full_expect.get('betweenDp')):
            values['betweenDp'] = measure_dp_all(between, full_expect['betweenDp'], density)
        h_insets = node.get('horizontalInsetsPx')
        if isinstance(h_insets, list) and len(h_insets) == row_count and is_num(full_expect.get('horizontalInsetDp')):
            values['horizontalInsetDp'] = measure_dp_all(h_insets, full_expect['horizontalInsetDp'], density)
        t_insets = node.get('topInsetsPx')
        if isinstance(t_insets, list) and len(t_insets) == row_count and is_num(full_expect.get('topInsetDp')):
            values['topInsetDp'] = measure_dp_all(t_insets, full_expect['topInsetDp'], density)

    elif evaluator == 'first_line_alignment':
        if kind != 'first_line_cue' or node.get('shown') is not True:
            return {}
        try:
            screen_pair = node['iconScreen']
            size_pair = node['iconSize']
            vis_quad = node['iconVisibleInRoot']
            tscreen_pair = node['textScreen']
            tsize_pair = node['textSize']
            first_line_w = node['firstLineWidthPx']
            if not (isinstance(screen_pair, list) and len(screen_pair) == 2 and all(is_int(v) for v in screen_pair)
                    and isinstance(size_pair, list) and len(size_pair) == 2 and all(is_int(v) for v in size_pair)
                    and isinstance(vis_quad, list) and len(vis_quad) == 4 and all(is_int(v) for v in vis_quad)
                    and isinstance(tscreen_pair, list) and len(tscreen_pair) == 2 and all(is_int(v) for v in tscreen_pair)
                    and isinstance(tsize_pair, list) and len(tsize_pair) == 2 and all(is_int(v) for v in tsize_pair)
                    and is_int(node['lines']) and is_int(node['baselineY'])
                    and is_num(first_line_w) and first_line_w > 0
                    and is_num(node['ascent']) and is_num(node['descent'])):
                return {}
            _, y = map(Decimal, screen_pair)
            w, h = map(Decimal, size_pair)
            left, top, right, bottom = map(Decimal, vis_quad)
            _, ty = map(Decimal, tscreen_pair)
            tw, th = map(Decimal, tsize_pair)
            lines = Decimal(node['lines'])
            baseline = Decimal(node['baselineY'])
            ascent = Decimal(str(node['ascent']))
            descent = Decimal(str(node['descent']))
        except (KeyError, TypeError, ValueError, InvalidOperation):
            return {}
        if min(w, h, tw, th, lines, density) <= 0 or ascent >= 0 or descent < 0 or not ty <= baseline <= ty + th:
            return {}
        offset = abs(y + h / 2 - baseline - (ascent + descent) / 2)
        values['within2Dp'] = offset <= 2 * density
        values['fullyVisible'] = w <= right - left <= w + 1 and h <= bottom - top <= h + 1

    elif evaluator == 'paint':
        if kind not in ('paint', 'speech_bubble', 'header_icon', 'portrait_backdrop') or node.get('shown') is not True:
            return {}
        if kind in ('paint', 'speech_bubble'):
            for prop, src in (('fill', 'fillArgb'), ('tail', 'tailArgb'), ('ink', 'inkArgb'),
                              ('outline', 'outlineArgb'), ('edge', 'edgeArgb')):
                color = norm_argb(node.get(src))
                if color is not None:
                    values[prop] = color
            # Fail closed: hasCompoundIcon MUST be explicitly True to report iconGapDp.
            if (node.get('hasCompoundIcon') is True and is_int(node.get('iconGapPx'))
                    and node['iconGapPx'] >= 0 and is_num(full_expect.get('iconGapDp'))):
                values['iconGapDp'] = measure_dp_distance(node['iconGapPx'], full_expect['iconGapDp'], density)
            for flag in ('rounded', 'outlined'):
                if type(node.get(flag)) is bool:
                    values[flag] = node[flag]
        elif kind == 'header_icon':
            tint = norm_argb(node.get('tintArgb'))
            if tint is not None:
                values['tint'] = tint
            if is_num(full_expect.get('targetDp')) and is_int(node.get('widthPx')) and is_int(node.get('heightPx')):
                values['targetDp'] = measure_dp_square(node['widthPx'], node['heightPx'], full_expect['targetDp'], density)
        elif kind == 'portrait_backdrop':
            if type(node.get('hasBackdrop')) is bool:
                values['hasBackdrop'] = node['hasBackdrop']
            backdrop = norm_argb(node.get('backdropArgb'))
            if backdrop is not None:
                values['backdrop'] = backdrop

    elif evaluator == 'speech_padding':
        if kind != 'speech_bubble' or node.get('shown') is not True:
            return {}
        clear_start = node.get('clearStartPx')
        min_dp = full_expect.get('minClearStartDp')
        if is_int(clear_start) and is_num(min_dp):
            values['minClearStartDp'] = min_dp if clear_start >= dp_to_px(min_dp, density) else f'{clear_start}px'

    elif evaluator == 'interactive':
        if kind != 'interactive':
            return {}
        if (type(node.get('shown')) is bool and type(node.get('clipped')) is bool
                and is_int(node.get('widthPx')) and is_int(node.get('heightPx'))):
            min_px = dp_to_px(48, density)
            values['atLeast48Dp'] = (
                node['shown'] and not node['clipped']
                and node['widthPx'] >= min_px and node['heightPx'] >= min_px
            )
        if (type(node.get('shown')) is bool and type(node.get('clipped')) is bool
                and type(node.get('ellipsized')) is bool and type(node.get('textFits')) is bool
                and is_int(node.get('checkedTextCount')) and node['checkedTextCount'] >= 0):
            values['completeText'] = (
                node['shown'] and not node['clipped']
                and not node['ellipsized'] and node['textFits']
            )

    elif evaluator == 'semantics':
        if kind not in ('back_geometry', 'semantics', 'help_geometry', 'interactive', 'paint'):
            return {}
        if (type(node.get('shown')) is bool and is_int(node.get('widthPx'))
                and is_int(node.get('heightPx'))):
            values['present'] = node['shown'] and node['widthPx'] > 0 and node['heightPx'] > 0

    elif evaluator == 'action_states':
        if kind != 'action_states':
            return {}
        actions = node.get('actions')
        if isinstance(actions, dict):
            for key, prop in (('save', 'saveEnabled'), ('visit', 'visitEnabled'), ('copy', 'copyEnabled')):
                item = actions.get(key)
                if (isinstance(item, dict) and item.get('shown') is True
                        and is_int(item.get('widthPx')) and item['widthPx'] > 0
                        and is_int(item.get('heightPx')) and item['heightPx'] > 0
                        and type(item.get('enabled')) is bool):
                    values[prop] = item['enabled']

    return values


def snapshot_return_restore(linked_entry):
    """Derive restoration verdicts from already schema-validated 3-phase snapshots."""
    start_snap, changed_snap, end_snap, start_node, _, end_node = linked_entry
    s_sig = restore_state_signature(start_node)
    e_sig = restore_state_signature(end_node)
    return dict(
        initial=True,
        changed=True,
        returned=True,
        sameSession=(start_snap['session'] == changed_snap['session'] == end_snap['session']),
        sameEnabled=(s_sig[0] == e_sig[0]),
        sameFill=(s_sig[1] == e_sig[1]),
        sameInk=(s_sig[2] == e_sig[2]),
        sameStroke=(s_sig[3] == e_sig[3] and s_sig[4] == e_sig[4]),
        sameSelectors=(s_sig[5] == e_sig[5]),
    )


# Thin read-only fallback adapters for pre-v2 .raw Logcat evidence files.
CUE_RECORD = re.compile(
    r'(?P<icon>\w+) screen=\((-?\d+),(-?\d+)\) (\d+)x(\d+) '
    r'visibleInRoot=Rect\((-?\d+), (-?\d+) - (-?\d+), (-?\d+)\) '
    r'centerY=-?\d+(?:\.\d+)? textScreen=\((-?\d+),(-?\d+)\) (\d+)x(\d+) '
    r'lines=(\d+) baselineY=(-?\d+) ascent=(-?\d+(?:\.\d+)?) '
    r'descent=(-?\d+(?:\.\d+)?) firstCenterY=-?\d+(?:\.\d+)? '
    r'density=(\d+(?:\.\d+)?) deltaDp=-?\d+(?:\.\d+)?(?:E[+-]?\d+)?'
)


def legacy_cue_measurement(path, screen):
    if path.stat().st_size > 1024:
        return {}
    match = CUE_RECORD.fullmatch(path.read_bytes().decode('ascii', errors='replace').strip())
    expected = {'cleaning': 'cleaning_error_icon', 'nym_entry': 'nym_entry_failure_icon'}
    if not match or match['icon'] != expected.get(screen):
        return {}
    (_, y, w, h, left, top, right, bottom, _, ty, tw, th, lines, baseline,
     ascent, descent, density) = map(Decimal, match.groups()[1:])
    if (min(w, h, tw, th, lines, density) <= 0 or ascent >= 0 or descent < 0
            or not ty <= baseline <= ty + th):
        return {}
    offset = abs(y + h / 2 - baseline - (ascent + descent) / 2)
    return dict(within2Dp=offset <= 2 * density,
                fullyVisible=w <= right - left <= w + 1 and h <= bottom - top <= h + 1)


SETTINGS_RECORD = re.compile(
    r'(CLEAR|ZORRO) (LIGHT|DARK) (warning|error) density=(\d{1,2}(?:\.\d{1,8})?) '
    r'back=(\d+)x(\d+) inset=(-?\d+) gap=(-?\d+) help=(\d+)x(\d+) '
    r'face=(\d+)x(\d+) glyph=(\d+)x(\d+) fill=([0-9A-F]{8}) ink=([0-9A-F]{8}) '
    r'edge=([0-9A-F]{8}) iconGap=(\d+)'
)


def legacy_settings_measurement(path, row):
    if path.stat().st_size > 512:
        return {}
    m = SETTINGS_RECORD.fullmatch(path.read_bytes().decode('ascii', errors='replace').strip())
    if not m:
        return {}
    skin, mode, kind, density, *raw = m.groups()
    if (skin.lower(), mode.lower(), 'preference_' + kind) != (
            row['skin'], row['mode'], row['state']):
        return {}
    scale = Decimal(density)
    if not 0 < scale <= 16:
        return {}
    bw, bh, inset, gap, hw, hh, fw, fh, gw, gh = map(int, raw[:10])
    if row['role'] == 'help':
        return dict(targetDp=measure_dp_square(hw, hh, 48, scale),
                    faceDp=measure_dp_square(fw, fh, 28, scale, {dp_to_px(48, scale) - 2 * dp_to_px(10, scale)}),
                    glyphDp=measure_dp_square(gw, gh, 18, scale,
                                              {min(dp_to_px(18, scale), dp_to_px(48, scale) - 2 * dp_to_px(15, scale))}))
    if row['role'] == 'back_geometry':
        return dict(targetDp=measure_dp_square(bw, bh, 48, scale),
                    leadingInsetDp=measure_dp_distance(inset, 12, scale),
                    titleGapDp=measure_dp_distance(gap, 10, scale))
    if row['role'] == row['state']:
        return dict(fill=norm_argb(raw[10]), ink=norm_argb(raw[11]), edge=norm_argb(raw[12]),
                    iconGapDp=measure_dp_distance(int(raw[13]), 10, scale))
    return {}


def evaluate(rules, expected, actual, directory, build=None, profiles=None):
    inconsistent_captures = find_inconsistent_captures(actual, directory, build=build, profiles=profiles)
    linked = validated_linked_phases(expected, actual, directory, build=build, profiles=profiles,
                                     inconsistent_captures=inconsistent_captures)
    missing_by_instance = {k[:4] for k in expected if k not in actual}

    for key in sorted(expected.keys() | actual.keys()):
        wanted, seen = expected.get(key), actual.get(key)
        info = {k: (wanted or seen)[k] for k in IDENTITY + SCOPE + ('profile',)}

        def result(status, field, reason, **details):
            return dict(info, status=status, field=field, reason=reason, **details)

        if wanted is None:
            if key[:4] in missing_by_instance:
                yield result('FAIL', 'objections', 'role mismatch', observed=seen['role'])
            else:
                yield result('GAP', 'family', 'unexpected component')
            continue
        if seen is None:
            yield result('GAP', 'family', 'missing component')
        elif any(wanted[k] != seen[k] for k in SCOPE + ('profile',)):
            yield result('FAIL', 'matched', 'profile or state mismatch')
            continue
        if wanted['capture'] in inconsistent_captures:
            yield result('FAIL', 'matched', 'inconsistent display profile across capture')
            continue

        if wanted['role'] in RESTORATION:
            if key not in linked:
                yield result('GAP', 'matched', 'requires validated linked initial, changed and returned snapshots')
            if wanted['transition'] in PHASES[:2]:
                if key in linked:
                    yield result('PASS', 'matched', 'linked phase evidence')
                continue

        matches = [r for r in rules.values() if r['role'] == wanted['role']
                   and matches_scope(wanted, r['scope'])]
        if not matches:
            yield result('GAP', 'reference', 'no applicable rule')
            continue

        proof = seen is not None and verified(seen, directory)
        if seen is not None and not proof:
            yield result('GAP', 'matched', 'missing or stale evidence')

        declared_values = seen.get('values', {}) if seen else {}
        require(isinstance(declared_values, dict), 'values must be an object')
        resolved = resolve_property_rules(matches)
        # Compute full effective expectations across all winning rules so partial overrides retain inherited context.
        full_expect = {prop: target for prop, _, target in resolved}

        by_rule = {}
        for prop, rule, target in resolved:
            by_rule.setdefault(rule['id'], (rule, {}))[1][prop] = target

        for rule, prop_targets in by_rule.values():
            provenance = rule['verification']
            if rule['verification'] == 'measured':
                values = {}
                if proof:
                    evidence_path = directory / seen['evidence']
                    if rule['evaluator'] == 'return_restore':
                        if key in linked:
                            values = snapshot_return_restore(linked[key])
                    else:
                        snap_vals = snapshot_measurement(evidence_path, wanted, rule['evaluator'],
                                                         full_expect, build=build, profiles=profiles)
                        if snap_vals is not None:
                            values = snap_vals
                        elif wanted['role'] == 'first_line_cue':
                            values = legacy_cue_measurement(evidence_path, wanted['screen'])
                            if values:
                                provenance = 'legacy_log'
                        elif (wanted['screen'] == 'settings' and
                              (wanted['role'] in ('preference_warning', 'preference_error') or
                               (wanted['state'] in ('preference_warning', 'preference_error') and
                                wanted['role'] in ('back_geometry', 'help')))):
                            values = legacy_settings_measurement(evidence_path, wanted)
                            if values:
                                provenance = 'legacy_log'
            else:
                values = declared_values

            for prop, target in prop_targets.items():
                value = values.get(prop)
                advisory = {}
                if rule['status'] != 'approved':
                    comparison = 'unknown'
                    if proof and target is not None and value is not None:
                        comparison = 'match' if equal(value, target) else 'mismatch'
                    advisory['proposed_comparison'] = comparison
                    status, reason = 'GAP', 'pending authority'
                elif not proof:
                    status, reason = 'GAP', 'unverified observation'
                elif value is None:
                    status, reason = 'GAP', 'missing measurement' if rule['verification'] == 'measured' else 'missing observation'
                elif not equal(value, target):
                    status, reason = 'FAIL', 'expectation contradicted'
                else:
                    status, reason = 'PASS', 'matches'
                yield result(status, 'reference' if reason == 'pending authority' else rule['field'],
                             reason, rule=rule['id'], layer=rule['layer'], verification=provenance,
                             dimension=rule['dimension'], **advisory,
                             property=prop, expected=target, observed=value,
                             authority=rule['authority'], evidence=seen.get('evidence') if seen else None)


def render_reference(rules_path):
    """Render a deterministic Markdown summary directly from contracts.json (single source of truth)."""
    rules, meta = load_catalogue(rules_path)
    lines = [
        '# Design Contracts Reference (Generated)',
        '',
        f'Source: `{rules_path.relative_to(ROOT) if rules_path.is_relative_to(ROOT) else rules_path}` (schema v2).',
        '',
        'Precedence (highest to lowest): ' + ' > '.join(f'`{p}`' for p in meta['precedence']) + '.',
        '',
        '## Global tokens',
        '',
        '| Token | Value | Floor |',
        '| --- | --- | --- |',
    ]
    for name, value in sorted(meta['global_tokens'].items()):
        floor = meta['token_floors'].get(name, '')
        lines.append(f'| `{name}` | `{value}` | `{floor}` |' if floor != '' else f'| `{name}` | `{value}` | — |')
    lines.extend(['', '## Theme & mode tokens', '', '| Skin | Mode | Token | Value |', '| --- | --- | --- | --- |'])
    for skin, tspec in meta['themes'].items():
        for name, value in sorted(tspec['tokens'].items()):
            lines.append(f'| `{skin}` | *(all)* | `{name}` | `{value}` |')
        for mode, mspec in tspec['modes'].items():
            for name, value in sorted(mspec['tokens'].items()):
                lines.append(f'| `{skin}` | `{mode}` | `{name}` | `{value}` |')
    lines.extend(['', '## Compiled rules', '',
                  '| Layer | ID | Role | Scope | Verification | Status | Expectations | Authority |',
                  '| --- | --- | --- | --- | --- | --- | --- | --- |'])
    ordered = sorted(rules.values(), key=lambda r: (-r['priority'][0], -r['priority'][1], r['id']))
    for rule in ordered:
        scope_str = ', '.join(f'{k}={v}' for k, v in rule['scope'].items()) or '*(global)*'
        exp_str = ', '.join(f'{k}={v}' for k, v in rule['expect'].items())
        ver = rule['verification'] + (f" (`{rule['evaluator']}`)" if rule.get('evaluator') else '')
        lines.append(
            f"| `{rule['layer']}` | `{rule['id']}` | `{rule['role']}` | {scope_str} | "
            f"{ver} | `{rule['status']}` | `{exp_str}` | `{rule['authority']}` |"
        )
    return '\n'.join(lines) + '\n'


def run(args):
    rules, meta = load_catalogue(args.rules)
    plan = read(args.inventory)
    profiles = validate_profiles(plan)
    expected = index(plan, meta['themes'], profiles)
    require(expected and plan['catalogue'] == digest(args.rules), 'empty or stale inventory')
    captures = {key[0] for key in expected}
    if not args.observations:
        require(not args.review, 'review needs observations')
        checklist = []
        for row in evaluate(rules, expected, {}, Path('.'), build=plan['build'], profiles=profiles):
            if row['reason'] != 'missing component':
                for key in ('status', 'reason', 'observed', 'evidence'):
                    row.pop(key, None)
                row['authority_status'] = rules[row['rule']]['status'] if 'rule' in row else 'unclassified'
                checklist.append(row)
        return dict(pilot=True, schema_version=2, inventory=digest(args.inventory),
                    catalogue=plan['catalogue'], build=plan['build'], checklist=checklist)
    packet = read(args.observations)
    require(packet['inventory'] == digest(args.inventory) and packet['build'] == plan['build'],
            'inventory or build mismatch')
    actual = index(packet, meta['themes'], profiles)
    rows = list(evaluate(rules, expected, actual, args.observations.parent,
                         build=plan['build'], profiles=profiles))
    summary = {k: {} for k in captures}
    problems = []
    caps = {}
    provenance_summary = {}
    for row in rows:
        if 'verification' in row:
            bucket = provenance_summary.setdefault(row['verification'], Counter())
            bucket[row['status']] += 1
        if row['status'] == 'FAIL' and 'dimension' in row:
            caps.setdefault(row['capture'], {})[row['dimension']] = 9.2
    if args.review:
        ids, report = args.review
        require(set(ids.read_text().splitlines()) == captures, 'review inventory differs')
        problems = list(REVIEW['check'](ids, report))
        with report.open(encoding='utf-8', newline='') as stream:
            for item in csv.DictReader(stream, delimiter='\t'):
                for dimension, limit in caps.get(item.get('id'), {}).items():
                    mark = item.get(dimension) or ''
                    if re.fullmatch(r'(?:[1-9]\.\d|10\.0)', mark) and float(mark) > limit:
                        problems.append(f"{item['id']} {dimension} {mark} exceeds compliance cap {limit}")
                for field in FIELDS[4:9]:
                    mark = item.get(field)
                    if item.get('id') in captures and mark in LEVEL:
                        summary[item['id']][field] = mark
    for row in rows:
        fields = summary.setdefault(row['capture'], {})
        field = row['field']
        fields[field] = max(fields.get(field, 'PASS'), row['status'], key=LEVEL.get)
    fail_count = 0
    approved_measured_gaps = 0
    pending_authority_gaps = 0
    manual_review_gaps = 0
    for row in rows:
        status = row['status']
        if status == 'FAIL':
            fail_count += 1
        elif status == 'GAP':
            if row.get('reason') == 'pending authority':
                pending_authority_gaps += 1
            elif row.get('verification') == 'manual' and row.get('reason') == 'missing observation':
                manual_review_gaps += 1
            else:
                approved_measured_gaps += 1
    resolution_summary = dict(
        fail=fail_count,
        approved_measured_gaps=approved_measured_gaps,
        pending_authority_gaps=pending_authority_gaps,
        manual_review_gaps=manual_review_gaps,
        review_problems=len(problems),
    )
    approved_measured_unresolved = bool(problems or fail_count or approved_measured_gaps)
    return dict(pilot=True, schema_version=2, catalogue=plan['catalogue'], inventory=packet['inventory'],
                build=plan['build'], observations=digest(args.observations),
                score_caps=caps, review_checked=bool(args.review), review_problems=problems,
                provenance_summary={k: dict(v) for k, v in provenance_summary.items()},
                resolution_summary=resolution_summary,
                checks=rows, summary=summary,
                approved_measured_unresolved=approved_measured_unresolved,
                unresolved=bool(problems or any(r['status'] != 'PASS' for r in rows)))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('inventory', nargs='?', type=Path)
    parser.add_argument('observations', nargs='?', type=Path)
    parser.add_argument('--rules', type=Path, default=ROOT / 'docs/design/contracts.json')
    parser.add_argument('--review', nargs=2, type=Path, metavar=('IDS', 'TSV'))
    parser.add_argument('--approved-measured-only', action='store_true',
                        help='Exit 0 when all approved measured checks and review checks pass, '
                             'even if proposed-authority or missing manual-observation gaps remain')
    parser.add_argument('--render-reference', action='store_true',
                        help='Print generated Markdown reference table from the contracts catalogue')
    try:
        parsed = parser.parse_args()
        if parsed.render_reference:
            sys.stdout.write(render_reference(parsed.rules))
            sys.exit(0)
        require(parsed.inventory is not None, 'inventory path is required unless --render-reference is set')
        report = run(parsed)
        print(json.dumps(report, indent=2, allow_nan=False))
        exit_flag = 'approved_measured_unresolved' if parsed.approved_measured_only else 'unresolved'
        sys.exit(int(report.get(exit_flag, False)))
    except (OSError, ValueError, TypeError, KeyError, AttributeError, InvalidOperation) as error:
        parser.error(str(error))
