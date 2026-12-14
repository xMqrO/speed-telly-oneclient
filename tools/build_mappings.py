#!/usr/bin/env python3
"""Build an MCP stable_20 -> Calamus gen2 intermediary tiny v1 mapping.

Chain:
  official (obf) --joined.srg--> srg --methods.csv/fields.csv--> MCP
  official (obf) --calamus gen2--> intermediary
Join on official owner/name(/desc) to compose MCP -> intermediary.
"""
import csv
import io
import os
import sys
import zipfile
from collections import defaultdict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_MCP = os.path.expanduser(r"~\.gradle\caches\minecraft\de\oceanlabs\mcp")
DEFAULT_JOINED = os.path.join(DEFAULT_MCP, "mcp", "1.8.9", "joined.srg")
DEFAULT_METHODS = os.path.join(DEFAULT_MCP, "mcp_stable", "20", "methods.csv")
DEFAULT_FIELDS = os.path.join(DEFAULT_MCP, "mcp_stable", "20", "fields.csv")
DEFAULT_CALAMUS = os.path.expandvars(
    r"%APPDATA%\PrismLauncher\libraries\net\ornithemc\calamus-intermediary-gen2\1.8.9\calamus-intermediary-gen2-1.8.9.jar"
)
OUT = os.path.join(ROOT, "mappings", "mcp-calamus.tiny")
LOOKUP = os.path.join(ROOT, "mappings", "mcp-calamus-lookup.tsv")
REVERSE = os.path.join(ROOT, "mappings", "calamus-mcp-lookup.tsv")


def read_csv_map(path):
    result = {}
    with io.open(path, "r", encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            srg = (row.get("searge") or "").strip()
            name = (row.get("name") or "").strip()
            if srg and name:
                result[srg] = name
    return result


def read_calamus(path):
    classes = {}
    fields = {}
    methods = {}
    with zipfile.ZipFile(path) as z:
        with z.open("mappings/mappings.tiny") as raw:
            text = io.TextIOWrapper(raw, encoding="utf-8")
            header = text.readline().rstrip("\n").split("\t")
            if header[:1] != ["v1"] or header[1:] != ["official", "intermediary"]:
                raise SystemExit("Unexpected Calamus header: %r" % header)
            for line in text:
                if not line or line == "\n":
                    continue
                parts = line.rstrip("\n").split("\t")
                tag = parts[0]
                if tag == "CLASS":
                    _, official, inter = parts
                    classes[official] = inter
                elif tag == "FIELD":
                    _, owner, desc, name, inter = parts
                    fields[(owner, name)] = (desc, inter)
                elif tag == "METHOD":
                    _, owner, desc, name, inter = parts
                    methods[(owner, name, desc)] = inter
    return classes, fields, methods


def read_joined(path):
    classes = {}
    fields = []  # (officialOwner, officialName, namedOwner, srgName)
    methods = []  # (officialOwner, officialName, officialDesc, namedOwner, srgName, namedDesc)
    with io.open(path, "r", encoding="utf-8", errors="replace") as f:
        for line in f:
            line = line.rstrip("\n")
            if line.startswith("CL: "):
                _, official, named = line.split(" ", 2)
                classes[official] = named
            elif line.startswith("FD: "):
                left, right = line[4:].split(" ", 1)
                official_owner, official_name = left.rsplit("/", 1)
                named_owner, srg_name = right.rsplit("/", 1)
                fields.append((official_owner, official_name, named_owner, srg_name))
            elif line.startswith("MD: "):
                parts = line[4:].split(" ")
                if len(parts) != 4:
                    continue
                official_ref, official_desc, named_ref, named_desc = parts
                official_owner, official_name = official_ref.rsplit("/", 1)
                named_owner, srg_name = named_ref.rsplit("/", 1)
                methods.append((official_owner, official_name, official_desc,
                                named_owner, srg_name, named_desc))
    return classes, fields, methods


def remap_desc(desc, class_map):
    out = []
    i = 0
    while i < len(desc):
        c = desc[i]
        if c == "L":
            end = desc.index(";", i)
            name = desc[i + 1:end]
            out.append("L" + class_map.get(name, name) + ";")
            i = end + 1
        else:
            out.append(c)
            i += 1
    return "".join(out)


def main():
    joined = os.environ.get("JOINED_SRG", DEFAULT_JOINED)
    methods_csv = os.environ.get("METHODS_CSV", DEFAULT_METHODS)
    fields_csv = os.environ.get("FIELDS_CSV", DEFAULT_FIELDS)
    calamus = os.environ.get("CALAMUS_JAR", DEFAULT_CALAMUS)

    for path in (joined, methods_csv, fields_csv, calamus):
        if not os.path.isfile(path):
            raise SystemExit("Missing input: " + path)

    method_names = read_csv_map(methods_csv)
    field_names = read_csv_map(fields_csv)
    c_classes, c_fields, c_methods = read_calamus(calamus)
    j_classes, j_fields, j_methods = read_joined(joined)

    class_rows = {}
    for official, named in j_classes.items():
        inter = c_classes.get(official)
        if inter:
            class_rows[named] = inter

    # alias: intermediary classes that are unchanged keep their name
    for official, named in j_classes.items():
        if official == named and named not in class_rows:
            class_rows[named] = named

    field_rows = {}
    for official_owner, official_name, named_owner, srg_name in j_fields:
        info = c_fields.get((official_owner, official_name))
        if not info:
            continue
        official_desc, inter_name = info
        named_desc = remap_desc(official_desc, j_classes)
        named_name = field_names.get(srg_name, srg_name)
        field_rows[(named_owner, named_name, named_desc)] = inter_name

    method_rows = {}
    for (official_owner, official_name, official_desc,
         named_owner, srg_name, named_desc) in j_methods:
        inter_name = c_methods.get((official_owner, official_name, official_desc))
        if not inter_name:
            continue
        named_name = method_names.get(srg_name, srg_name)
        method_rows[(named_owner, named_name, named_desc)] = inter_name

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with io.open(OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write("v1\tnamed\tintermediary\n")
        for named in sorted(class_rows):
            f.write("CLASS\t%s\t%s\n" % (named, class_rows[named]))
        for (owner, name, desc) in sorted(field_rows):
            f.write("FIELD\t%s\t%s\t%s\t%s\n" % (owner, desc, name, field_rows[(owner, name, desc)]))
        for (owner, name, desc) in sorted(method_rows):
            f.write("METHOD\t%s\t%s\t%s\t%s\n" % (owner, desc, name, method_rows[(owner, name, desc)]))

    with io.open(LOOKUP, "w", encoding="utf-8", newline="\n") as f:
        f.write("kind\towner\tname\tdesc\tintermediary\n")
        for (owner, name, desc), inter in sorted(field_rows.items()):
            f.write("FIELD\t%s\t%s\t%s\t%s\n" % (owner, name, desc, inter))
        for (owner, name, desc), inter in sorted(method_rows.items()):
            f.write("METHOD\t%s\t%s\t%s\t%s\n" % (owner, name, desc, inter))

    with io.open(REVERSE, "w", encoding="utf-8", newline="\n") as f:
        f.write("intermediary\towner\tname\tdesc\tkind\n")
        for (owner, name, desc), inter in sorted(field_rows.items()):
            f.write("%s\t%s\t%s\t%s\tFIELD\n" % (inter, owner, name, desc))
        for (owner, name, desc), inter in sorted(method_rows.items()):
            f.write("%s\t%s\t%s\t%s\tMETHOD\n" % (inter, owner, name, desc))
        for named, inter in sorted(class_rows.items()):
            f.write("%s\t%s\t\t\tCLASS\n" % (inter, named))

    print("classes=%d fields=%d methods=%d" % (len(class_rows), len(field_rows), len(method_rows)))
    print("wrote", OUT)


if __name__ == "__main__":
    main()
