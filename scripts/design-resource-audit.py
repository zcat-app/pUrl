#!/usr/bin/env python3
"""Report selected pURL source XML declarations. Never grant a screen pass."""
import argparse
from collections import Counter, defaultdict
import json
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

from design_compliance import catalogue, effective_expect

ANDROID = "{http://schemas.android.com/apk/res/android}"
APP = "{http://schemas.android.com/apk/res-auto}"
ROW = "crypto.crab.app.purl.ui.ResponsiveIllustrationRow"
PAGES = ("e_guide_page_clean", "e_guide_page_routes")
RING = "M13.50,62.00 a46.50,46.50 0 1,1 93.00,0 a46.50,46.50 0 1,1 -93.00,0 Z"
CIRCLE = "M8.00,62.00 a52.00,52.00 0 1,1 104.00,0 a52.00,52.00 0 1,1 -104.00,0 Z"
SCOPE = ("Zorro main source XML, default and -night only. Dark neutral speech tokens "
         "and Guide Clean/Routes intro ink and side/stacked layer colors. Light and "
         "dark calm portrait backdrop fill and known circular vector path. Excludes "
         "resource merging, runtime selection, geometry on screen, pixels and approval.")


class Resources:
    def __init__(self, root):
        self.root = root
        self.res = root / "app/src/main/res"
        self.entries = defaultdict(list)
        for suffix in ("", "-night"):
            for path in sorted((self.res / ("values" + suffix)).glob("*.xml")):
                for element in ET.parse(path).getroot():
                    kind = element.get("type") if element.tag == "item" else element.tag
                    if kind in ("color", "drawable", "layout"):
                        key = suffix, f"@{kind}/{element.get('name')}"
                        value = (element.text or "").strip() if not len(element) else ""
                        self.entries[key].append((path, value))

    def resolve(self, value, kind, mode, trace):
        seen = set()
        while value.startswith("@"):
            trace.append(value)
            if value in seen or not re.fullmatch(f"@{kind}/[a-zA-Z0-9_]+", value):
                raise ValueError("cycle or unsupported reference")
            seen.add(value)
            name = value.split("/")[1]
            for suffix in (("-night", "") if mode == "dark" else ("",)):
                candidates = list(self.entries.get((suffix, value), ()))
                directory = self.res / (kind + suffix)
                candidates.extend((path, None) for path in sorted(directory.glob(name + ".*"))
                                  if path.is_file())
                if candidates:
                    trace.extend(str(path.relative_to(self.root)) for path, _ in candidates)
                    if len(candidates) != 1:
                        raise ValueError("ambiguous resource")
                    path, value = candidates[0]
                    if value is None:
                        if kind == "color" or path.name != name + ".xml":
                            raise ValueError(f"unsupported {kind} file")
                        return ET.parse(path).getroot()
                    if kind == "layout":
                        raise ValueError("unsupported layout alias")
                    break
            else:
                raise ValueError("missing resource")
        if kind == "color" and re.fullmatch("#[0-9a-fA-F]{6}", value):
            return value.upper()
        raise ValueError(f"unsupported {kind} value {value!r}")


def observe(resources, mode, instance, prop, trace):
    def resolve(value, kind="color"):
        return resources.resolve(value, kind, mode, trace)

    if instance == "tokens":
        return resolve("@color/e_speech_neutral_" + prop)

    page, variant = instance.split("/")
    layout = resolve("@layout/" + page, "layout")
    row, = layout.findall(ROW)
    overrides = {"alpha", "backgroundTint", "foreground", "foregroundTint", "tint"}
    if any(attr.rsplit("}", 1)[-1] in overrides
           for node in (layout, row, *row) for attr in node.attrib):
        raise ValueError("unsupported layout paint override")
    if variant == "portrait":
        image, = row.findall("ImageView")
        if image.get(ANDROID + "src") != "@drawable/e_mascot_calm":
            raise ValueError("calm portrait binding missing")
        vector = resolve(image.attrib[ANDROID + "background"], "drawable")
        # Both observations depend on a visible, unobscured two-path backdrop.
        if (vector.tag != "vector" or [node.tag for node in vector] != ["path", "path"]
                or vector.attrib != {ANDROID + "width": "120dp", ANDROID + "height": "120dp",
                                     ANDROID + "viewportWidth": "120", ANDROID + "viewportHeight": "120"}):
            raise ValueError("unrecognized vector structure")
        for path, geometry, width in zip(vector, (CIRCLE, RING), ("2.4", "1.4")):
            attrs = dict(path.attrib)
            if path is vector[0]:
                fill = attrs.pop(ANDROID + "fillColor")
            attrs.pop(ANDROID + "strokeColor")
            if len(path) or attrs != {ANDROID + "pathData": geometry, ANDROID + "strokeWidth": width,
                                      ANDROID + "strokeLineCap": "round", ANDROID + "strokeLineJoin": "round"}:
                raise ValueError("unrecognized backdrop path")
        return resolve(fill) if prop == "backdrop" else "round"

    text, = row.findall("TextView")
    if prop == "ink":
        return resolve(text.attrib[ANDROID + "textColor"])
    background = (row.attrib[APP + "stackedProseBackground"] if variant == "stacked"
                  else text.attrib[ANDROID + "background"])
    layers = resolve(background, "drawable")
    if layers.tag != "layer-list" or len(layers) != 5:
        raise ValueError("unrecognized speech layers")
    for i, item in enumerate(layers):
        if item.tag != "item" or len(item) != 1 or ANDROID + "drawable" in item.attrib:
            raise ValueError("unsupported layer item")
        shape = item[0]
        if i in (2, 4):
            if shape.tag != "rotate" or len(shape) != 1 or ANDROID + "drawable" in shape.attrib:
                raise ValueError("unsupported tail")
            shape = shape[0]
        if (shape.tag != "shape" or shape.attrib
                or [child.tag for child in shape] != (["solid"] if i in (2, 4) else ["solid", "corners"])
                or any(len(child) for child in shape)
                or set(shape[0].attrib) != {ANDROID + "color"}):
            raise ValueError("unsupported speech shape")
    index, selector = {
        "body_outline": (1, "shape/solid"),
        "tail_outline": (2, "rotate/shape/solid"),
        "fill": (3, "shape/solid"),
        "tail": (4, "rotate/shape/solid"),
    }[prop]
    trace.append(f"item[{index+1}]/{selector}")
    solid, = layers[index].findall(selector)
    return resolve(solid.attrib[ANDROID + "color"])


def checks():
    for prop in ("fill", "ink", "outline"):
        yield "neutral_speech", "dark", "tokens", prop
    for page in PAGES:
        for mode in ("light", "dark"):
            for prop in ("backdrop", "shape"):
                yield "neutral_portrait", mode, page + "/portrait", prop
        yield "neutral_speech", "dark", page + "/text", "ink"
        for variant in ("side", "stacked"):
            for prop in ("fill", "tail", "body_outline", "tail_outline"):
                yield "neutral_speech", "dark", page + "/" + variant, prop


def audit(root, contracts):
    catalog = catalogue(contracts)
    resources = Resources(root)
    rows = []
    for role, mode, instance, prop in checks():
        context = {"skin": "zorro", "mode": mode}
        if instance != "tokens":
            context["screen"] = "guide"
            context["state"] = "opening"
        effective = effective_expect(catalog, role, context)
        key = "outline" if prop.endswith("_outline") else prop
        if key not in effective:
            raise ValueError(f"missing effective expectation for {role}.{key}")
        rule, expected = effective[key]
        if rule.get("status") != "approved" or not isinstance(expected, str):
            raise ValueError(f"missing approved expectation for {role}.{key}")
        trace = []
        try:
            observed = observe(resources, mode, instance, prop, trace)
            status = "PASS" if observed == expected else "FAIL"
        except (ValueError, KeyError, OSError, ET.ParseError) as error:
            observed = f"unresolved: {error}"
            status = "GAP"
        rows.append(dict(rule=rule["id"], mode=mode, instance=instance, property=prop,
                         path=trace, observed=observed, expected=expected, status=status))
    return dict(scope=SCOPE, root=str(root), contracts=str(contracts), version=1,
                counts=Counter(row["status"] for row in rows), rows=rows)


def main():
    project = Path(__file__).resolve().parents[1]
    parser = argparse.ArgumentParser(description=__doc__, epilog=SCOPE)
    parser.add_argument("--root", type=Path, default=project,
                        help="candidate project containing app/src/main/res")
    parser.add_argument("--contracts", type=Path, default=project / "docs/design/contracts.json",
                        help="reference catalogue, defaults to this script's project")
    args = parser.parse_args()
    try:
        report = audit(args.root.resolve(), args.contracts.resolve())
    except (OSError, ValueError, TypeError, KeyError, ET.ParseError) as error:
        print(f"Cannot audit source XML: {error}", file=sys.stderr)
        return 2
    print(json.dumps(report, indent=2))
    return 0  # Reporting only. Read individual FAIL and GAP rows.


if __name__ == "__main__":
    sys.exit(main())
