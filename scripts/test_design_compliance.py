"""Local unit tests for the v2 fail-closed design compliance engine. No emulator required."""
import argparse
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

import design_compliance as dc

BUILD = 'a' * 64
VALID_SELECTORS = {
    'backgroundTint': ['FF1E5AA8', 'FF1E5AA8', 'FF1E5AA8', 'FFE0E3EB'],
    'textColors': ['FFFFFFFF', 'FFFFFFFF', 'FFFFFFFF', 'B346484F'],
}
CHANGED_SELECTORS = {
    'backgroundTint': ['FFE0E3EB', 'FFE0E3EB', 'FFE0E3EB', 'FFE0E3EB'],
    'textColors': ['FF606875', 'FF606875', 'FF606875', 'FF606875'],
}


def make_snapshot(*, build=BUILD, capture='night', session='session1', transition='shown',
                  profile='phone200', skin='zorro', mode='dark', screen='guide',
                  state='opening', density=2.0, font_scale=2.0, rtl=False,
                  width_px=720, height_px=1600, version=1, nodes=None):
    return {
        'format': 'ui-audit-snapshot',
        'version': version,
        'build': build,
        'capture': capture,
        'session': session,
        'transition': transition,
        'profile': profile,
        'skin': skin,
        'mode': mode,
        'screen': screen,
        'state': state,
        'density': density,
        'fontScale': font_scale,
        'rtl': rtl,
        'viewport': {'widthPx': width_px, 'heightPx': height_px},
        'nodes': nodes if nodes is not None else {},
    }


def restore_node(*, shown=True, width_px=193, height_px=84, enabled=True,
                 fill='FF1E5AA8', ink='FFFFFFFF', stroke_width=2, stroke='FF1E5AA8',
                 selectors=None):
    node = dict(
        kind='action_restore',
        shown=shown,
        widthPx=width_px,
        heightPx=height_px,
        enabled=enabled,
        fillArgb=fill,
        inkArgb=ink,
        strokeWidthPx=stroke_width,
        selectors=VALID_SELECTORS if selectors is None else selectors,
    )
    if stroke is not None:
        node['strokeArgb'] = stroke
    return node


class ComplianceTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.rules = dc.ROOT / 'docs/design/contracts.json'
        self.plan = dict(capture='night', session='session1', transition='shown',
                         instance='tip', role='neutral_speech', screen='guide',
                         state='opening', skin='zorro', mode='dark', profile='phone200')
        self.profiles = {'phone200': {'fontScale': 2.0, 'widthPx': 720, 'heightPx': 1600, 'rtl': False}}
        self.evidence = self.root / 'snapshot.json'
        self.values = {}
        self.write_snapshot(nodes={
            'tip': dict(kind='paint', shown=True, fillArgb='FFE4E2DF', tailArgb='FFE4E2DF',
                        inkArgb='FF1C1517', outlineArgb='FFA8977E')
        })

    def write_snapshot(self, path=None, **kwargs):
        target = path or self.evidence
        snap = make_snapshot(
            build=kwargs.get('build', BUILD),
            capture=kwargs.get('capture', self.plan['capture']),
            session=kwargs.get('session', self.plan['session']),
            transition=kwargs.get('transition', self.plan['transition']),
            profile=kwargs.get('profile', self.plan['profile']),
            skin=kwargs.get('skin', self.plan['skin']),
            mode=kwargs.get('mode', self.plan['mode']),
            screen=kwargs.get('screen', self.plan['screen']),
            state=kwargs.get('state', self.plan['state']),
            density=kwargs.get('density', 2.0),
            font_scale=kwargs.get('font_scale', 2.0),
            rtl=kwargs.get('rtl', False),
            width_px=kwargs.get('width_px', 720),
            height_px=kwargs.get('height_px', 1600),
            version=kwargs.get('version', 1),
            nodes=kwargs.get('nodes', {}),
        )
        target.write_text(json.dumps(snap), encoding='utf-8')
        return target

    def check(self, mutate=lambda items: None, *, review=False, build=BUILD, rules=None,
              extra_plans=(), profiles=None, evidence_by_key=None):
        rules_path = rules or self.rules
        inventory = self.root / 'inventory.json'
        observations = self.root / 'observations.json'
        plans = [self.plan, *extra_plans]
        inv_obj = dict(build=BUILD, catalogue=dc.digest(rules_path), components=plans)
        prof_map = self.profiles if profiles is None else profiles
        if prof_map:
            inv_obj['profiles'] = prof_map
        inventory.write_text(json.dumps(inv_obj))
        items = []
        for p in plans:
            ev = (evidence_by_key or {}).get((p['capture'], p['instance'], p['role']), self.evidence)
            items.append(dict(p, evidence=ev.name, sha256=dc.digest(ev), values=self.values))
        mutate(items)
        observations.write_text(json.dumps(dict(build=build, inventory=dc.digest(inventory),
                                                components=items)))
        args = argparse.Namespace(inventory=inventory, observations=observations,
                                  rules=rules_path, review=None)
        if review:
            ids, report = self.root / 'ids', self.root / 'review'
            captures = sorted({p['capture'] for p in plans})
            ids.write_text('\n'.join(captures) + '\n')
            lines = ['\t'.join(dc.FIELDS)] + [
                '\t'.join([c] + ['9.6'] * 3 + ['PASS'] * 5 + ['synthetic']) for c in captures
            ]
            report.write_text('\n'.join(lines) + '\n')
            args.review = ids, report
        return dc.run(args)

    def copy_catalogue(self):
        copy = self.root / 'docs/design/contracts.json'
        copy.parent.mkdir(parents=True, exist_ok=True)
        copy.write_bytes(self.rules.read_bytes())
        for name in dc.read(copy)['principles']:
            dest = self.root / name
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_bytes((dc.ROOT / name).read_bytes())
        return copy

    def test_r2_1_restoration_rejects_junk_jitter_hidden_1color_and_middle_session_mismatch(self):
        def run_restore(roles, start_node, changed_node, end_node, *,
                        mid_session='s1', end_font_scale=2.0):
            rows = []
            files = {}
            for role in roles:
                for cap, tr, st, sess in [
                    ('initial', 'initial', 'populated', 's1'),
                    ('changed', 'changed', 'empty', 's1'),
                    ('returned', 'returned', 'populated', 's1'),
                ]:
                    rows.append(dict(capture=cap, session=sess, transition=tr, profile='phone200',
                                     instance='share', role=role, screen='cleaning', state=st,
                                     skin='clear', mode='light'))
            for cap, tr, st, node, sess, fs in [
                ('initial', 'initial', 'populated', start_node, 's1', 2.0),
                ('changed', 'changed', 'empty', changed_node, mid_session, 2.0),
                ('returned', 'returned', 'populated', end_node, 's1', end_font_scale),
            ]:
                p = self.root / f'r21-{cap}.json'
                p.write_text(json.dumps(make_snapshot(
                    capture=cap, session=sess, transition=tr, profile='phone200',
                    skin='clear', mode='light', screen='cleaning', state=st, font_scale=fs,
                    nodes={'share': node})))
                files[cap] = p
            inv = self.root / 'r21-inv.json'
            obs = self.root / 'r21-obs.json'
            inv.write_text(json.dumps(dict(build=BUILD, catalogue=dc.digest(self.rules),
                                           profiles=self.profiles, components=rows)))
            items = [dict(r, evidence=files[r['capture']].name, sha256=dc.digest(files[r['capture']]), values={})
                     for r in rows]
            obs.write_text(json.dumps(dict(build=BUILD, inventory=dc.digest(inv), components=items)))
            return dc.run(argparse.Namespace(inventory=inv, observations=obs, rules=self.rules, review=None))

        valid_start = restore_node()
        valid_changed = restore_node(fill='FFE0E3EB', ink='FF606875', stroke='FF9BA3B0',
                                     selectors=CHANGED_SELECTORS)
        all_roles = ('return_capture', 'action_restore', 'action_paint_restore')

        # R2-8: Combined single inventory with all 3 restoration roles on one 'share' instance PASSES.
        combined = run_restore(all_roles, valid_start, valid_changed, valid_start)
        self.assertFalse(combined['unresolved'])
        self.assertEqual({'measured': {'PASS': 9}}, combined['provenance_summary'])

        # 1. Junk changed node -> GAP across all 3 roles (including no linkage PASS on initial/changed).
        res_junk = run_restore(all_roles, valid_start, {'junk': 1}, valid_start)
        self.assertTrue(res_junk['unresolved'])
        self.assertFalse(any(c['status'] == 'PASS' for c in res_junk['checks']))

        # 2. Width +1px jitter only (no real visual/interactive state change) -> GAP across all 3 roles.
        jitter = restore_node(width_px=194)
        res_jitter = run_restore(all_roles, valid_start, jitter, valid_start)
        self.assertTrue(res_jitter['unresolved'])
        self.assertFalse(any(c['status'] == 'PASS' for c in res_jitter['checks']))

        # 3. Returned Share shown=False -> GAP across all 3 roles.
        hidden_ret = restore_node(shown=False)
        res_hidden = run_restore(all_roles, valid_start, valid_changed, hidden_ret)
        self.assertTrue(res_hidden['unresolved'])
        self.assertFalse(any(c['status'] == 'PASS' for c in res_hidden['checks']))

        # 4. 1-color fake selector arrays -> GAP (must require 4-state arrays).
        one_color = restore_node(selectors={'backgroundTint': ['FF1E5AA8']})
        res_sel = run_restore(('action_restore',), one_color, valid_changed, one_color)
        self.assertTrue(res_sel['unresolved'])
        self.assertFalse(any(c['status'] == 'PASS' for c in res_sel['checks']))

        # 5. Middle snapshot session mismatch -> NO linkage PASS on initial/changed either.
        res_sess = run_restore(all_roles, valid_start, valid_changed, valid_start, mid_session='other')
        self.assertTrue(res_sess['unresolved'])
        self.assertFalse(any(c['status'] == 'PASS' for c in res_sess['checks']))

        # 6. Filled MaterialButton (strokeWidthPx=0, no strokeArgb) passes; 0->2 fails.
        filled = restore_node(stroke_width=0, stroke=None)
        self.assertFalse(run_restore(('action_paint_restore',), filled, valid_changed, filled)['unresolved'])
        leaked = restore_node(stroke_width=2, stroke='FF6F7179')
        self.assertEqual('FAIL', run_restore(('action_paint_restore',), filled, valid_changed, leaked)['summary']['returned']['family'])

    def test_r2_2_exceptions_enforce_strict_scope_containment(self):
        copy = self.copy_catalogue()
        base = dc.read(copy)

        # Escaping Clear's D-2 rule onto Zorro (missing skin=clear and state=invalid_nonempty) MUST fail.
        bad = json.loads(json.dumps(base))
        bad['exceptions'].append({
            'id': 'exc.leak',
            'overrides': 'bookmark_editor.clear.invalid_nonempty.invalid_link_actions',
            'role': 'invalid_link_actions',
            'scope': {'screen': 'bookmark_editor'},
            'field': 'family',
            'dimension': 'clarity',
            'rationale': 'Would leak onto Zorro',
            'authority': 'docs/design/ui-design-rules.md#approval-and-fidelity',
            'status': 'approved',
            'verification': 'measured',
            'evaluator': 'action_states',
            'expect': {'copyEnabled': False},
        })
        copy.write_text(json.dumps(bad))
        with self.assertRaisesRegex(ValueError, 'is not strictly narrower than target'):
            dc.catalogue(copy)

        # Equal-scope whole-rule override on exact target MUST fail.
        same = json.loads(json.dumps(base))
        same['exceptions'].append({
            'id': 'exc.whole_rule',
            'overrides': 'bookmark_editor.clear.invalid_nonempty.invalid_link_actions',
            'role': 'invalid_link_actions',
            'scope': {'screen': 'bookmark_editor', 'skin': 'clear', 'state': 'invalid_nonempty'},
            'field': 'family',
            'dimension': 'clarity',
            'rationale': 'Attempted whole-rule override',
            'authority': 'docs/design/ui-design-rules.md#approval-and-fidelity',
            'status': 'approved',
            'verification': 'measured',
            'evaluator': 'action_states',
            'expect': {'copyEnabled': True},
        })
        copy.write_text(json.dumps(same))
        with self.assertRaisesRegex(ValueError, 'is not strictly narrower than target'):
            dc.catalogue(copy)

        # Enumerating all modes of a skin is equivalent to omitting mode and MUST also fail.
        full_modes = json.loads(json.dumps(base))
        full_modes['exceptions'].append({
            'id': 'exc.all_modes',
            'overrides': 'bookmark_editor.clear.invalid_nonempty.invalid_link_actions',
            'role': 'invalid_link_actions',
            'scope': {'screen': 'bookmark_editor', 'skin': 'clear', 'mode': ['light', 'dark'],
                      'state': 'invalid_nonempty'},
            'field': 'family',
            'dimension': 'clarity',
            'rationale': 'Attempted full-mode enumeration bypass',
            'authority': 'docs/design/ui-design-rules.md#approval-and-fidelity',
            'status': 'approved',
            'verification': 'measured',
            'evaluator': 'action_states',
            'expect': {'copyEnabled': True},
        })
        copy.write_text(json.dumps(full_modes))
        with self.assertRaisesRegex(ValueError, 'is not strictly narrower than target'):
            dc.catalogue(copy)

        # Equal-scope whole-rule override on a base-ID target (global.help) MUST fail.
        same_base = json.loads(json.dumps(base))
        same_base['exceptions'].append({
            'id': 'exc.whole_help',
            'overrides': 'global.help',
            'role': 'help',
            'scope': {'screen': ['cleaning', 'settings']},
            'field': 'viewport',
            'dimension': 'theme',
            'rationale': 'Attempted whole-rule override on base ID',
            'authority': 'docs/design/ui-design-rules.md#settings-approved-batch-2026-11-24',
            'status': 'approved',
            'verification': 'measured',
            'evaluator': 'geometry',
            'expect': {'faceDp': 28},
        })
        copy.write_text(json.dumps(same_base))
        with self.assertRaisesRegex(ValueError, 'is not strictly narrower than target'):
            dc.catalogue(copy)

        # Properly narrowed exception (mode=dark inside skin=clear, state=invalid_nonempty) passes and preserves Zorro=True.
        good = json.loads(json.dumps(base))
        good['exceptions'].append({
            'id': 'exc.clear_only',
            'overrides': 'bookmark_editor.clear.invalid_nonempty.invalid_link_actions',
            'role': 'invalid_link_actions',
            'scope': {'screen': 'bookmark_editor', 'skin': 'clear', 'state': 'invalid_nonempty', 'mode': 'dark'},
            'field': 'family',
            'dimension': 'clarity',
            'rationale': 'Dark clear scoped exception',
            'authority': 'docs/design/ui-design-rules.md#approval-and-fidelity',
            'status': 'approved',
            'verification': 'measured',
            'evaluator': 'action_states',
            'expect': {'copyEnabled': True},
        })
        copy.write_text(json.dumps(good))
        rules = dc.catalogue(copy)
        zorro = dc.effective_expect(rules, 'invalid_link_actions',
                                    {'skin': 'zorro', 'mode': 'dark', 'screen': 'bookmark_editor', 'state': 'invalid_nonempty'})
        self.assertEqual(True, zorro['copyEnabled'][1])

    def test_r2_3_capture_rejects_mixed_display_profiles_and_unknown_declared_profile(self):
        self.plan.update(capture='cap1', session='s1', transition='shown', profile='p1',
                         screen='settings', skin='clear', mode='light', state='preference_warning',
                         instance='help', role='help')
        sibling = dict(self.plan, instance='back', role='back')
        snap1 = self.root / 'snap100.json'
        snap2 = self.root / 'snap200.json'
        self.write_snapshot(path=snap1, density=1.75, font_scale=1.0, nodes={
            'help': dict(kind='help_geometry', shown=True, widthPx=84, heightPx=84,
                         faceWidthPx=48, faceHeightPx=48, glyphWidthPx=32, glyphHeightPx=32),
        })
        self.write_snapshot(path=snap2, density=1.75, font_scale=2.0, nodes={
            'back': dict(kind='back_geometry', shown=True, widthPx=84, heightPx=84,
                         leadingInsetPx=21, titleGapPx=18),
        })
        ev_map = {('cap1', 'help', 'help'): snap1, ('cap1', 'back', 'back'): snap2}
        # Even with NO profiles map in inventory, mixed 100% + 200% in one capture MUST FAIL!
        res = self.check(extra_plans=[sibling], profiles={}, evidence_by_key=ev_map)
        self.assertEqual('FAIL', res['summary']['cap1']['matched'])
        self.assertFalse(any(c['status'] == 'PASS' for c in res['checks']))

        # Unknown profile key when profiles IS declared must raise ValueError (never silently skip).
        with self.assertRaisesRegex(ValueError, 'unknown profile p1'):
            self.check(profiles={'misspelled': {'fontScale': 1.0}})

    def test_r2_4_hidden_bookmark_actions_cannot_satisfy_d2(self):
        self.plan.update(role='invalid_link_actions', screen='bookmark_editor', state='invalid_nonempty',
                         skin='zorro', mode='dark', instance='actions')
        # Hidden Visit and Copy must yield GAP, NOT PASS.
        self.write_snapshot(nodes={
            'actions': dict(kind='action_states', actions=dict(
                save=dict(shown=True, widthPx=120, heightPx=84, enabled=False),
                visit=dict(shown=False, widthPx=0, heightPx=0, enabled=True),
                copy=dict(shown=False, widthPx=0, heightPx=0, enabled=True),
            ))
        })
        hidden = self.check()
        by_prop = {r['property']: r['status'] for r in hidden['checks']}
        self.assertEqual({'saveEnabled': 'PASS', 'visitEnabled': 'GAP', 'copyEnabled': 'GAP'}, by_prop)

        # Visible nonzero bounds pass.
        self.write_snapshot(nodes={
            'actions': dict(kind='action_states', actions=dict(
                save=dict(shown=True, widthPx=120, heightPx=84, enabled=False),
                visit=dict(shown=True, widthPx=120, heightPx=84, enabled=True),
                copy=dict(shown=True, widthPx=120, heightPx=84, enabled=True),
            ))
        })
        self.assertFalse(self.check()['unresolved'])

    def test_r2_5_all_row_spacing_and_child_text_container_checks(self):
        # 3 rows where row 3 has wrong padding and gap 1->2 is wrong MUST FAIL.
        self.plan.update(role='parameter_spacing', screen='cleaning', state='populated',
                         skin='zorro', mode='dark', instance='params')
        self.write_snapshot(density=2.0, nodes={
            'params': dict(kind='spacing', shown=True, rowCount=3, firstGapPx=28,
                           betweenGapsPx=[24, 16], horizontalInsetsPx=[28, 28, 20],
                           topInsetsPx=[24, 24, 24])
        })
        bad_spacing = self.check()
        by_prop = {r['property']: r['status'] for r in bad_spacing['checks']}
        self.assertEqual({'firstGapDp': 'PASS', 'betweenDp': 'FAIL',
                          'horizontalInsetDp': 'FAIL', 'topInsetDp': 'PASS'}, by_prop)

        # Interactive container with clipped child TextView (checkedTextCount=1, textFits=False) MUST FAIL.
        self.plan.update(role='interactive_target', screen='cleaning', state='populated', instance='row_cta')
        self.values = dict(visibleFocus=True)
        self.write_snapshot(density=2.0, nodes={
            'row_cta': dict(kind='interactive', shown=True, widthPx=200, heightPx=96,
                            clipped=False, ellipsized=False, textFits=False, checkedTextCount=1)
        })
        bad_cta = self.check()
        by_prop = {r['property']: r['status'] for r in bad_cta['checks']}
        self.assertEqual('FAIL', by_prop['completeText'])

    def test_r2_6_missing_first_line_width_and_compound_icon_fail_closed(self):
        # Missing firstLineWidthPx -> unknown (not match).
        self.plan.update(role='first_line_cue', screen='cleaning', state='invalid',
                         skin='zorro', mode='dark', instance='icon')
        self.write_snapshot(density=2.0, nodes={
            'icon': dict(kind='first_line_cue', shown=True,
                         iconScreen=[20, 100], iconSize=[30, 30], iconVisibleInRoot=[20, 100, 50, 130],
                         textScreen=[60, 100], textSize=[300, 100], lines=2,
                         baselineY=123, ascent=-20.0, descent=4.0)
        })
        res = self.check()
        self.assertEqual({'unknown'}, {r['proposed_comparison'] for r in res['checks']})

        # Missing hasCompoundIcon -> iconGapDp unknown (not match).
        self.plan.update(role='preference_warning', screen='settings', state='preference_warning',
                         skin='clear', mode='light', instance='msg')
        self.write_snapshot(density=1.75, nodes={
            'msg': dict(kind='paint', shown=True, fillArgb='FFFCEBC6', inkArgb='FF3E2600',
                        edgeArgb='FF7A4A00', iconGapPx=18)
        })
        res2 = self.check()
        by_prop = {r['property']: r['proposed_comparison'] for r in res2['checks']}
        self.assertEqual('unknown', by_prop['iconGapDp'])

    def test_r2_7_partial_help_override_preserves_inherited_target_for_inset_rounding(self):
        copy = self.copy_catalogue()
        data = dc.read(copy)
        data['exceptions'].append({
            'id': 'exc.settings_help_face',
            'overrides': 'global.help',
            'role': 'help',
            'scope': {'screen': 'settings', 'skin': 'clear'},
            'field': 'viewport',
            'dimension': 'theme',
            'rationale': 'Partial override retaining faceDp=28 while inheriting targetDp=48',
            'authority': 'docs/design/ui-design-rules.md#settings-approved-batch-2026-11-24',
            'status': 'approved',
            'verification': 'measured',
            'evaluator': 'geometry',
            'expect': {'faceDp': 28},
        })
        copy.write_text(json.dumps(data))
        self.plan.update(role='help', screen='settings', skin='clear', mode='light',
                         state='browsing', instance='help')
        self.write_snapshot(density=1.75, nodes={
            'help': dict(kind='help_geometry', shown=True, widthPx=84, heightPx=84,
                         faceWidthPx=48, faceHeightPx=48, glyphWidthPx=32, glyphHeightPx=32)
        })
        res = self.check(rules=copy)
        self.assertFalse(res['unresolved'])
        layers = {r['property']: r['layer'] for r in res['checks']}
        self.assertEqual({'faceDp': 'exception', 'glyphDp': 'global.default', 'targetDp': 'global.default'}, layers)

    def test_optional_indirect_token_and_boolean_version_and_role_swap(self):
        # Indirect $token: inside token table must raise ValueError.
        copy = self.copy_catalogue()
        data = dc.read(copy)
        data['themes']['zorro']['tokens']['badToken'] = '$token:missing'
        copy.write_text(json.dumps(data))
        with self.assertRaisesRegex(ValueError, 'indirect token reference'):
            dc.catalogue(copy)

        # Snapshot version=True must be rejected (not treated as 1).
        self.write_snapshot(version=True, nodes={
            'tip': dict(kind='paint', shown=True, fillArgb='FFE4E2DF', tailArgb='FFE4E2DF',
                        inkArgb='FF1C1517', outlineArgb='FFA8977E')
        })
        self.assertEqual({'GAP'}, {r['status'] for r in self.check()['checks']})

        # Swapped role on expected instance still produces FAIL objections.
        self.write_snapshot(nodes={
            'tip': dict(kind='paint', shown=True, fillArgb='FFE4E2DF', tailArgb='FFE4E2DF',
                        inkArgb='FF1C1517', outlineArgb='FFA8977E')
        })
        res = self.check(lambda rows: rows[0].update(role='back'))
        self.assertEqual('FAIL', res['summary']['night']['objections'])

    def test_help_spoofing_floors_anchors_and_malformed_cli(self):
        # Spoofed Help at density 1 still fails.
        self.plan.update(role='help', screen='settings', skin='clear', mode='light',
                         state='browsing', instance='help')
        self.write_snapshot(density=1.0, nodes={
            'help': dict(kind='help_geometry', shown=True, widthPx=48, heightPx=48,
                         faceWidthPx=20, faceHeightPx=20, glyphWidthPx=8, glyphHeightPx=8)
        })
        by_prop = {r['property']: r['status'] for r in self.check()['checks']}
        self.assertEqual({'targetDp': 'PASS', 'faceDp': 'FAIL', 'glyphDp': 'FAIL'}, by_prop)

        # Fractional density (1.75) InsetDrawable truncates 10dp inset to 17px -> 50x50px face passes; 52x52px fails.
        self.write_snapshot(density=1.75, nodes={
            'help': dict(kind='help_geometry', shown=True, widthPx=84, heightPx=84,
                         faceWidthPx=50, faceHeightPx=50, glyphWidthPx=32, glyphHeightPx=32)
        })
        self.assertEqual({'PASS'}, {r['status'] for r in self.check()['checks']})
        self.write_snapshot(density=1.75, nodes={
            'help': dict(kind='help_geometry', shown=True, widthPx=84, heightPx=84,
                         faceWidthPx=52, faceHeightPx=52, glyphWidthPx=32, glyphHeightPx=32)
        })
        by_prop = {r['property']: r['status'] for r in self.check()['checks']}
        self.assertEqual({'targetDp': 'PASS', 'faceDp': 'FAIL', 'glyphDp': 'PASS'}, by_prop)

        # Global floor blocks touchTargetDp=32.
        copy = self.copy_catalogue()
        data = dc.read(copy)
        data['themes']['clear']['tokens']['touchTargetDp'] = 32
        copy.write_text(json.dumps(data))
        with self.assertRaisesRegex(ValueError, 'violates global floor 48'):
            dc.catalogue(copy)

        # String density="NaN" handled cleanly via CLI.
        snap = make_snapshot(capture=self.plan['capture'], session=self.plan['session'],
                             transition=self.plan['transition'], profile=self.plan['profile'],
                             skin='clear', mode='light', screen='settings', state='browsing',
                             nodes={'help': dict(kind='help_geometry', shown=True, widthPx=84, heightPx=84)})
        snap['density'] = 'NaN'
        self.evidence.write_text(json.dumps(snap))
        inv = self.root / 'cli-inv.json'
        obs = self.root / 'cli-obs.json'
        inv.write_text(json.dumps(dict(build=BUILD, catalogue=dc.digest(self.rules), components=[self.plan])))
        obs.write_text(json.dumps(dict(build=BUILD, inventory=dc.digest(inv),
                                       components=[dict(self.plan, evidence=self.evidence.name,
                                                        sha256=dc.digest(self.evidence), values={})])))
        proc = subprocess.run([sys.executable, '-B', str(dc.ROOT / 'scripts/design_compliance.py'),
                               str(inv), str(obs)], capture_output=True, text=True)
        self.assertEqual(1, proc.returncode, proc.stderr)
        self.assertEqual({'GAP'}, {r['status'] for r in json.loads(proc.stdout)['checks']})

    def test_cross_screen_header_icon_speech_padding_and_portrait_backdrop(self):
        # 1. Clear Light header icon: #46484F matches, #2644B0 mismatches, missing tint fails closed.
        self.plan.update(role='header_icon', screen='saved', skin='clear', mode='light',
                         state='populated', instance='back_arrow')
        self.write_snapshot(density=2.0, nodes={
            'back_arrow': dict(kind='header_icon', shown=True, widthPx=96, heightPx=96, tintArgb='FF46484F')
        })
        by_prop = {r['property']: r['proposed_comparison'] for r in self.check()['checks']}
        self.assertEqual({'tint': 'match', 'targetDp': 'match'}, by_prop)

        self.write_snapshot(density=2.0, nodes={
            'back_arrow': dict(kind='header_icon', shown=True, widthPx=96, heightPx=96, tintArgb='FF2644B0')
        })
        by_prop = {r['property']: r['proposed_comparison'] for r in self.check()['checks']}
        self.assertEqual({'tint': 'mismatch', 'targetDp': 'match'}, by_prop)

        self.write_snapshot(density=2.0, nodes={
            'back_arrow': dict(kind='header_icon', shown=True, widthPx=96, heightPx=96)
        })
        by_prop = {r['property']: r.get('proposed_comparison') for r in self.check()['checks']}
        self.assertEqual({'tint': 'unknown', 'targetDp': 'match'}, by_prop)

        # 2. Zorro Light speech_bubble: neutral_speech + speech_padding (>=12dp vs 5dp).
        self.plan.update(role='neutral_speech', screen='home', skin='zorro', mode='light',
                         state='default', instance='intro')
        pad_plan = dict(self.plan, role='speech_padding')
        self.write_snapshot(density=2.0, nodes={
            'intro': dict(kind='speech_bubble', shown=True, fillArgb='FFFFFCF5', tailArgb='FFFFFCF5',
                          inkArgb='FF1C1517', outlineArgb='FF1C1517', clearStartPx=26)
        })
        res = self.check(extra_plans=[pad_plan])
        by_rp = {(r['rule'], r['property']): r['proposed_comparison'] for r in res['checks']}
        self.assertEqual('match', by_rp[('zorro.light.neutral_speech', 'fill')])
        self.assertEqual('match', by_rp[('zorro.light.neutral_speech', 'outline')])
        self.assertEqual('match', by_rp[('trial.speech_padding', 'minClearStartDp')])

        self.write_snapshot(density=2.0, nodes={
            'intro': dict(kind='speech_bubble', shown=True, fillArgb='FFEEE3CA', tailArgb='FFEEE3CA',
                          inkArgb='FF1C1517', outlineArgb='FF7C6B5D', clearStartPx=10)
        })
        res = self.check(extra_plans=[pad_plan])
        by_rp = {(r['rule'], r['property']): r['proposed_comparison'] for r in res['checks']}
        self.assertEqual('mismatch', by_rp[('zorro.light.neutral_speech', 'fill')])
        self.assertEqual('mismatch', by_rp[('zorro.light.neutral_speech', 'outline')])
        self.assertEqual('mismatch', by_rp[('trial.speech_padding', 'minClearStartDp')])

        # 3. Zorro portrait_backdrop: true matches, false mismatches, missing fails closed.
        self.plan.update(role='portrait_backdrop', screen='home', skin='zorro', mode='light',
                         state='default', instance='mascot')
        self.write_snapshot(density=2.0, nodes={
            'mascot': dict(kind='portrait_backdrop', shown=True, hasBackdrop=True, backdropArgb='FFC7B790')
        })
        self.assertEqual('match', self.check()['checks'][0]['proposed_comparison'])

        self.write_snapshot(density=2.0, nodes={
            'mascot': dict(kind='portrait_backdrop', shown=True, hasBackdrop=False)
        })
        self.assertEqual('mismatch', self.check()['checks'][0]['proposed_comparison'])

        self.write_snapshot(density=2.0, nodes={
            'mascot': dict(kind='portrait_backdrop', shown=True)
        })
        self.assertEqual('unknown', self.check()['checks'][0].get('proposed_comparison'))

    def test_resolution_summary_splits_approved_proposed_and_manual_gaps(self):
        # 1. Approved measured PASS + pending-authority GAP + missing manual observation GAP:
        # unresolved stays True (default exit 1), while approved_measured_unresolved is False
        # (--approved-measured-only exits 0).
        self.plan.update(role='interactive_target', screen='settings', skin='clear', mode='light',
                         state='browsing', instance='tor_switch')
        proposed_plan = dict(self.plan, role='header_icon', screen='saved', state='populated',
                             instance='back_arrow')
        self.write_snapshot(density=2.0, nodes={
            'tor_switch': dict(kind='interactive', shown=True, widthPx=96, heightPx=96,
                               clipped=False, ellipsized=False, textFits=True),
            'back_arrow': dict(kind='header_icon', shown=True, widthPx=96, heightPx=96,
                               tintArgb='FF46484F'),
        })
        # Override snapshot screen/state so both components live on separate captures.
        snap_interactive = self.root / 'snap-interactive.json'
        snap_header = self.root / 'snap-header.json'
        snap_interactive.write_text(json.dumps(make_snapshot(
            capture='cap-int', session=self.plan['session'], transition=self.plan['transition'],
            profile=self.plan['profile'], skin='clear', mode='light', screen='settings',
            state='browsing', density=2.0,
            nodes={'tor_switch': dict(kind='interactive', shown=True, widthPx=96, heightPx=96,
                                      clipped=False, ellipsized=False, textFits=True,
                                      checkedTextCount=1)})))
        snap_header.write_text(json.dumps(make_snapshot(
            capture='cap-hdr', session=self.plan['session'], transition=self.plan['transition'],
            profile=self.plan['profile'], skin='clear', mode='light', screen='saved',
            state='populated', density=2.0,
            nodes={'back_arrow': dict(kind='header_icon', shown=True, widthPx=96, heightPx=96,
                                      tintArgb='FF46484F')})))
        p_int = dict(self.plan, capture='cap-int')
        p_hdr = dict(proposed_plan, capture='cap-hdr')
        inv = self.root / 'split-inv.json'
        obs = self.root / 'split-obs.json'
        inv.write_text(json.dumps(dict(build=BUILD, catalogue=dc.digest(self.rules),
                                       components=[p_int, p_hdr])))
        obs.write_text(json.dumps(dict(build=BUILD, inventory=dc.digest(inv), components=[
            dict(p_int, evidence=snap_interactive.name, sha256=dc.digest(snap_interactive), values={}),
            dict(p_hdr, evidence=snap_header.name, sha256=dc.digest(snap_header), values={}),
        ])))
        default_proc = subprocess.run([sys.executable, '-B', str(dc.ROOT / 'scripts/design_compliance.py'),
                                       str(inv), str(obs)], capture_output=True, text=True)
        self.assertEqual(1, default_proc.returncode, default_proc.stderr)
        report = json.loads(default_proc.stdout)
        self.assertTrue(report['unresolved'])
        self.assertFalse(report['approved_measured_unresolved'])
        self.assertEqual(dict(fail=0, approved_measured_gaps=0, pending_authority_gaps=2,
                              manual_review_gaps=1, review_problems=0),
                         report['resolution_summary'])

        scoped_proc = subprocess.run([sys.executable, '-B', str(dc.ROOT / 'scripts/design_compliance.py'),
                                      '--approved-measured-only', str(inv), str(obs)],
                                     capture_output=True, text=True)
        self.assertEqual(0, scoped_proc.returncode, scoped_proc.stderr)

        # 2. Explicit FAIL on a manual rule MUST trip approved_measured_unresolved and exit 1.
        obs_manual_fail = self.root / 'split-obs-manual-fail.json'
        obs_manual_fail.write_text(json.dumps(dict(build=BUILD, inventory=dc.digest(inv), components=[
            dict(p_int, evidence=snap_interactive.name, sha256=dc.digest(snap_interactive),
                 values={'visibleFocus': False}),
            dict(p_hdr, evidence=snap_header.name, sha256=dc.digest(snap_header), values={}),
        ])))
        fail_proc = subprocess.run([sys.executable, '-B', str(dc.ROOT / 'scripts/design_compliance.py'),
                                    '--approved-measured-only', str(inv), str(obs_manual_fail)],
                                   capture_output=True, text=True)
        self.assertEqual(1, fail_proc.returncode, fail_proc.stderr)
        fail_report = json.loads(fail_proc.stdout)
        self.assertTrue(fail_report['approved_measured_unresolved'])
        self.assertEqual(1, fail_report['resolution_summary']['fail'])

        # 3. Missing approved measurement MUST trip approved_measured_unresolved and exit 1.
        snap_missing = self.root / 'snap-missing.json'
        snap_missing.write_text(json.dumps(make_snapshot(
            capture='cap-int', session=self.plan['session'], transition=self.plan['transition'],
            profile=self.plan['profile'], skin='clear', mode='light', screen='settings',
            state='browsing', density=2.0,
            nodes={'tor_switch': dict(kind='interactive', shown=True, widthPx=96, heightPx=96)})))
        obs_gap = self.root / 'split-obs-gap.json'
        obs_gap.write_text(json.dumps(dict(build=BUILD, inventory=dc.digest(inv), components=[
            dict(p_int, evidence=snap_missing.name, sha256=dc.digest(snap_missing), values={}),
            dict(p_hdr, evidence=snap_header.name, sha256=dc.digest(snap_header), values={}),
        ])))
        gap_proc = subprocess.run([sys.executable, '-B', str(dc.ROOT / 'scripts/design_compliance.py'),
                                   '--approved-measured-only', str(inv), str(obs_gap)],
                                  capture_output=True, text=True)
        self.assertEqual(1, gap_proc.returncode, gap_proc.stderr)
        gap_report = json.loads(gap_proc.stdout)
        self.assertTrue(gap_report['approved_measured_unresolved'])
        self.assertGreater(gap_report['resolution_summary']['approved_measured_gaps'], 0)


if __name__ == '__main__':
    unittest.main()
