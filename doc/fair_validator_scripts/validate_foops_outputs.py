#!/usr/bin/env python3
"""
Run the calls defined in a JSON file (FOOPS, FAIROS, RSFC...) and validate
their output with the FTR validator.

Usage:
    python3 validate_foops_outputs_2.py
    python3 validate_foops_outputs_2.py -c my_calls.json -o report.json
"""

import argparse
import json
import re
import sys
import textwrap
from collections import Counter
from pathlib import Path

import requests

SCRIPT_DIR = Path(__file__).resolve().parent
DEFAULT_CALLS = SCRIPT_DIR / "foops_validation_calls.json"
DEFAULT_OUTPUT = SCRIPT_DIR / "validation_report.json"

sys.path.insert(0, str(SCRIPT_DIR / "validator-app"))
from app.schemas import SHACL_SCHEMAS


# --- input ---

def load_json(path: Path):
    with path.open(encoding="utf-8") as fh:
        return json.load(fh)


def load_context(ref: str, base_dir: Path, cache: dict):
    """Return the @context object from a URL or a local file."""
    if ref in cache:
        return cache[ref]

    if ref.startswith(("http://", "https://")):
        response = requests.get(ref, timeout=30)
        response.raise_for_status()
        obj = response.json()
    else:
        path = Path(ref)
        obj = load_json(path if path.is_absolute() else base_dir / path)

    context = obj.get("@context", obj) if isinstance(obj, dict) else obj
    cache[ref] = context
    return context


def parse_json_response(response: requests.Response):
    try:
        data = response.json()
    except ValueError:
        data = json.loads(response.text)
    # Some services return the JSON as a quoted string
    while isinstance(data, str):
        data = json.loads(data)
    return data


def normalize_jsonld(data, context_ref, base_dir: Path, cache: dict):
    """Convert the response into something the validator can read."""
    # Expanded JSON-LD is usually a list: the validator requires an object
    if isinstance(data, list):
        data = {"@graph": data}
    if not isinstance(data, dict):
        return data

    declared = data.get("@context")
    # Only touch remote contexts declared as URLs
    if isinstance(declared, str):
        wanted = context_ref or declared
        if wanted != declared:
            print(f"    warning: response declares {declared}; using {wanted}")
        data = dict(data)
        data["@context"] = load_context(wanted, base_dir, cache)
    return data


# --- violation descriptions ---

def _prefix_map(shacl):
    return dict(re.findall(r"@prefix\s+(\w+):\s*<([^>]+)>", shacl))


def _expand(term, prefixes):
    m = re.match(r"^(\w+):(.*)$", term.strip())
    return prefixes[m.group(1)] + m.group(2) if m and m.group(1) in prefixes else term.strip()


def _compact(iri, prefixes):
    for prefix, ns in prefixes.items():
        if iri.startswith(ns):
            return f"{prefix}:{iri[len(ns):]}"
    return iri


def _clause_for(message, block):
    if message.startswith("OR not satisfied"):
        m = re.search(r"sh:or\s*\([\s\S]*?\)\s*;", block)
    elif message.startswith("MinCount"):
        m = re.search(r"sh:minCount\s+\d+", block)
    elif message.startswith("NodeKind"):
        m = re.search(r"sh:nodeKind\s+sh:\w+", block)
    elif message.startswith("Shape _:"):
        m = re.search(r"sh:node\s+:\w+", block)
    else:
        m = None
    return re.sub(r"\s+", " ", m.group(0)).strip().rstrip(" ;") if m else None


def describe_violation(result, shape):
    shacl = SHACL_SCHEMAS.get(shape, "")
    prefixes = _prefix_map(shacl)
    message = result["message"].splitlines()[0]
    path = result.get("path") or "None"
    value = result.get("value")

    if path == "None" and message.startswith("NodeKind"):
        kind = re.search(r"Expected node kind: (\w+)", message)
        clause = f"sh:nodeKind sh:{kind.group(1).upper()}" if kind else "sh:nodeKind"
        return f"node {value} (no @id); violates {clause}"

    block = None
    for m in re.finditer(r"sh:property\s*\[([\s\S]*?)\]\s*;", shacl):
        pm = re.search(r"sh:path\s+([^;]+)", m.group(1))
        if pm and _expand(pm.group(1), prefixes) == path:
            block = m.group(1)
            break

    name = _compact(path, prefixes)
    clause = _clause_for(message, block) if block else None
    if clause is None:
        return f"{name}: {message}"
    if value in (None, "None"):
        return f"missing {name}; violates {clause}"
    return f"{name} = {value}; violates {clause}"


def summarize(results, shape):
    def key_of(r):
        return (
            r["path"],
            re.sub(r"_[0-9a-f]{10,}", "_:SHAPE", r["message"].splitlines()[0])[:80],
        )

    counts = Counter(key_of(r) for r in results)
    sample = {}
    for r in results:
        sample.setdefault(key_of(r), r)

    return [
        {
            "path": p,
            "message": m,
            "count": n,
            "description": describe_violation(sample[(p, m)], shape),
        }
        for (p, m), n in counts.most_common()
    ]


def print_groups(entry):
    """Print the violation groups already computed by summarize()."""
    for group in entry.get("violations_grouped", []):
        prefix = f"    {group['count']:>3}x  "
        print(textwrap.fill(
            group.get("description", ""),
            width=100,
            initial_indent=prefix,
            subsequent_indent=" " * len(prefix),
        ))


def print_summary(report):
    """Print the final summary."""
    s = report["summary"]
    conforming = [e.get("name", "?") for e in report["results"]
                  if e.get("conforms") is True]
    not_conforming = [f"{e.get('name', '?')} ({len(e.get('results', []))})"
                      for e in report["results"] if e.get("conforms") is False]

    print("\n" + "=" * 80)
    print("SUMMARY")
    print("=" * 80)
    print(f"  Calls: {s['total']}  |  Conforming: {s['conforms']}  |  "
          f"Not conforming: {s['not_conforms']}  |  Errors: {s['errors']}")
    print(f"  Conforming:     {', '.join(conforming) or '-'}")
    print(f"  Not conforming:  {', '.join(not_conforming) or '-'}")


# --- execution ---

def run_call(call, settings, base_dir: Path, cache: dict):
    timeout = settings.get("timeout", 120)
    fmt = call.get("format", "jsonld")
    method = str(call.get("method", "GET")).upper()
    request_kwargs = {k: call[k] for k in ("json", "data", "params", "headers") if k in call}

    print(f"    TOOL: {method} {call['url']}")
    tool_response = requests.request(method, call["url"], timeout=timeout, **request_kwargs)
    tool_response.raise_for_status()

    data = None
    if fmt == "turtle":
        validator_kwargs = {
            "data": tool_response.text.encode("utf-8"),
            "headers": {"Content-Type": "text/plain"},
        }
    else:
        data = parse_json_response(tool_response)
        context_ref = call.get("context_url", settings.get("context_url"))
        data = normalize_jsonld(data, context_ref, base_dir, cache)
        validator_kwargs = {"json": data}

    shape = call["validate"]
    validator_url = f"{settings['validator_base'].rstrip('/')}/validate/{shape}/{fmt}"
    print(f"    VALIDATOR: POST {validator_url}")
    validator_response = requests.post(validator_url, timeout=timeout, **validator_kwargs)
    validator_response.raise_for_status()
    report = validator_response.json()
    results = report.get("results", [])

    warning = None
    if report.get("conforms") is True and not results and fmt == "jsonld":
        target = "ftr:" + shape[0].upper() + shape[1:]
        iri = "https://w3id.org/ftr#" + shape[0].upper() + shape[1:]
        payload = json.dumps(data, ensure_ascii=False)
        if target not in payload and iri not in payload:
            warning = f"No {target} nodes found; validation was vacuous"

    return {
        "name": call["name"],
        "request": {"method": method, "url": call["url"]},
        "validator": {"shape": shape, "format": fmt, "url": validator_url},
        "tool_status": tool_response.status_code,
        "validator_status": validator_response.status_code,
        "conforms": report.get("conforms"),
        "results": results,
        "violations_grouped": summarize(results, shape),
        "error": None,
        "warning": warning,
    }

def expand_test_calls(catalog_call, settings, base_dir, cache):
    timeout = settings.get("timeout", 120)
    response = requests.get(catalog_call["url"], timeout=timeout)
    response.raise_for_status()
    data = parse_json_response(response)

    items = data.get("@graph", data) if isinstance(data, dict) else data
    if isinstance(items, dict):
        items = [items]

    calls = []
    for item in items:
        if not isinstance(item, dict):
            continue
        test_id = item.get("@id") or item.get("identifier") or ""
        if isinstance(test_id, dict):
            test_id = test_id.get("@id") or test_id.get("value") or ""
        test_id = str(test_id).rstrip("/").split("/")[-1]
        if not test_id:
            continue
        base = catalog_call["url"].rstrip("/")
        calls.append({
            "name": f"test-{test_id}",
            "url": f"{base}/{test_id}",
            "validate": catalog_call.get("validate", "test"),
            "format": catalog_call.get("format", "jsonld"),
        })
    return calls

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "-c", "--calls", default=str(DEFAULT_CALLS),
        help="JSON file with the calls (default: foops_validation_calls.json)",
    )
    parser.add_argument(
        "-o", "--output", default=str(DEFAULT_OUTPUT),
        help="Output JSON file (default: validation_report.json)",
    )
    args = parser.parse_args()

    calls_path = Path(args.calls).expanduser().resolve()
    if not calls_path.is_file():
        sys.exit(f"ERROR: {calls_path} does not exist")

    config = load_json(calls_path)
    settings = config.get("settings", {})
    calls = config.get("calls", [])
    if not calls:
        sys.exit("ERROR: no calls to run (check 'calls' in the JSON file)")

    entries = []
    cache = {}
    expanded_calls = []
    for call in calls:
        if call.get("expand") == "tests":
            print(f"[expand] {call.get('name', call.get('url'))}")
            try:
                children = expand_test_calls(call, settings, calls_path.parent, cache)
                print(f"    -> {len(children)} tests found")
                expanded_calls.extend(children)
            except Exception as exc:
                response = getattr(exc, "response", None)
                detail = response.text[:800] if response is not None else str(exc)
                expanded_calls.append({
                    "name": call.get("name"),
                    "request": {"method": "GET", "url": call.get("url")},
                    "error": detail,
                })
        else:
            expanded_calls.append(call)
    calls = expanded_calls


    for index, call in enumerate(calls, start=1):
        print(f"[{index}/{len(calls)}] {call.get('name', call.get('url'))}")
        try:
            entry = run_call(call, settings, calls_path.parent, cache)
            conforms = entry["conforms"]
            label = {True: "True", False: "False"}.get(conforms)
            if label:
                if entry.get("warning"):
                    print(f"    -> conforms={label} (0 results) WARNING: {entry['warning']}")
                else:
                    unit = "results" if conforms else "violations"
                    print(f"    -> conforms={label} ({len(entry['results'])} {unit})")
            else:
                print("    -> validator response has no 'conforms'")
            print_groups(entry)
        except Exception as exc:
            response = getattr(exc, "response", None)
            detail = response.text[:800] if response is not None else str(exc)
            entries.append({
                "name": call.get("name"),
                "request": {"method": call.get("method", "GET"), "url": call.get("url")},
                "error": detail,
            })
            print(f"    -> ERROR: {detail}")
        else:
            entries.append(entry)

    errors = sum(1 for e in entries if e.get("error"))
    report = {
        "validator_base": settings.get("validator_base"),
        "calls_file": str(calls_path),
        "summary": {
            "total": len(entries),
            "errors": errors,
            "conforms": sum(1 for e in entries if e.get("conforms") is True),
            "not_conforms": sum(1 for e in entries if e.get("conforms") is False),
        },
        "results": entries,
    }

    output_path = Path(args.output).expanduser().resolve()
    output_path.write_text(
        json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8"
    )
    print_summary(report)
    print(f"Report written to: {output_path}")

    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())