"""naga's GLSL constant tables made switches, for NVIDIA's OpenGL compiler (build_shader.py's step 5c; see
java/docs/round-2026-12-01-port/passes.md).

A WGSL `const` array that is indexed with a value known only as the pass runs comes out of naga as a global

    const float HB_RAD[15] = float[15](4.84, 3.91, ...);

and NVIDIA's OpenGL compiler keeps such an array in local memory: every pixel first copies the whole table there (a store a
value), and every read is a local-memory load. Here each becomes a function that returns the value for its index from a `switch`
(the same values; an index past the end returns the type's zero, where the original read is undefined), and each read a call:

    float HB_RAD_at(int i) { switch (i) { case 0: return 4.84; ... default: return 0.0; } }

    python tools/glsl_tables.py IN.glsl OUT.glsl     (or `switch_tables(text)` from Python)
"""
import re
import sys

DECL = re.compile(r"^const ([a-z0-9]+) ([A-Za-z_][A-Za-z0-9_]*)\[(\d+)\] = \1\[\3\]\(", re.M)
ZERO = {"float": "0.0", "int": "0", "uint": "0u", "bool": "false"}


def _args(s, at):
    """The top-level comma-separated items of the parenthesised list opening at `at`, and the index just past its `)`."""
    depth, items, start = 0, [], at + 1
    for i in range(at, len(s)):
        c = s[i]
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                items.append(s[start:i].strip())
                return items, i + 1
        elif c == "," and depth == 1:
            items.append(s[start:i].strip())
            start = i + 1
    raise AssertionError("unclosed list")


def _index(s, at):
    """The index expression of the `[` at `at`, and the index just past its `]`."""
    depth = 0
    for i in range(at, len(s)):
        if s[i] == "[":
            depth += 1
        elif s[i] == "]":
            depth -= 1
            if depth == 0:
                return s[at + 1:i], i + 1
    raise AssertionError("unclosed index")


def switch_tables(s, names=None):
    done = []
    for m in list(DECL.finditer(s)):
        ty, name, n = m.group(1), m.group(2), int(m.group(3))
        if names is not None and name not in names:
            continue
        decl_at = s.index(m.group(0))
        items, end = _args(s, decl_at + len(m.group(0)) - 1)
        assert s[end] == ";" and len(items) == n, (name, len(items), n)
        zero = ZERO.get(ty, ty + "(0)")
        fn = ty + " " + name + "_at(int i) {\n    switch (i) {\n" + "".join(
            "        case %d: return %s;\n" % (k, v) for k, v in enumerate(items)) + "        default: return " + zero + ";\n    }\n}"
        s = s[:decl_at] + fn + s[end + 1:]
        # (every read of it: NAME[expr] -> NAME_at(int(expr)), the innermost first so an index that reads a table comes out whole)
        reads = 0
        while True:
            hit = None
            for r in re.finditer(r"\b" + re.escape(name) + r"\[", s):
                idx, e = _index(s, r.end() - 1)
                if re.search(r"\b" + re.escape(name) + r"\[", idx) is None:
                    hit = (r.start(), idx, e)
                    break
            if hit is None:
                break
            a, idx, e = hit
            s = s[:a] + name + "_at(int(" + idx + "))" + s[e:]
            reads += 1
        assert re.search(r"\b" + re.escape(name) + r"\b(?!_at)", s[s.index(fn) + len(fn):]) is None, name + " used other than by index"
        done.append((name, n, reads))
    return s, done


LOCAL = re.compile(r"^([ \t]+)([a-z0-9]+) ([A-Za-z_][A-Za-z0-9_]*)\[(\d+)\] = \2\[\4\]\(", re.M)
LITERAL = re.compile(r"^-?[0-9.]+(e[-+]?[0-9]+)?u?$|^(u|i)?vec[234]\(\s*-?[0-9.e+u -]+(,\s*-?[0-9.e+u-]+)*\)$")


def switch_locals(s):
    """A function's own array that is filled with constants where it is declared and only ever read: hoisted to a table function as
    the globals are (NAME_FN_at), a function's name added so two functions' arrays of one name stay apart. (Known: of a function's
    several tables only the last is taken, since hoisting it moves the others in the text this loop found them in: the Earthquake's
    `rises`, `base_3`, `share`, `long_`, `lo_1`, the Sky Breaks' `tl` are left. Taking them all, by finding each again in the text as
    it stands, was measured in java/docs/round-2026-12-01-port/passes3.md: the Sky Breaks the same, the Earthquake's local memory the
    same and its stages 0-15% slower; so it is left as it is, and the Sky Breaks' pass as measured.)"""
    done = []
    for m in reversed(list(LOCAL.finditer(s))):
        ind, ty, name, n = m.group(1), m.group(2), m.group(3), int(m.group(4))
        items, end = _args(s, m.end() - 1)
        if s[end] != ";" or len(items) != n or not all(LITERAL.match(v) for v in items):
            continue
        # (the function it is in: from the declaration back to the function's head, and on to the function's closing brace)
        head = s.rfind("\n}\n", 0, m.start()) + 3
        close = s.index("\n}\n", m.start()) + 3
        body = s[end + 1:close]
        if re.search(r"\b" + re.escape(name) + r"\b(\[[^\]]*\])?\s*(=(?!=)|\+=|-=|\*=|/=|\+\+|--)", body) or \
                re.search(r"\b" + re.escape(name) + r"\s*[,)]", body):
            continue  # (written to, or handed on whole: not a table)
        fname = re.search(r"^[a-zA-Z0-9_]+ ([A-Za-z0-9_]+)\(", s[head:m.start()], re.M).group(1)
        tname = name + "_" + fname
        zero = ZERO.get(ty, ty + "(0)")
        fn = ty + " " + tname + "_at(int i) {\n    switch (i) {\n" + "".join(
            "        case %d: return %s;\n" % (k, v) for k, v in enumerate(items)) + "        default: return " + zero + ";\n    }\n}\n"
        reads = 0
        while True:
            r = re.search(r"\b" + re.escape(name) + r"\[", body)
            if r is None:
                break
            idx, e = _index(body, r.end() - 1)
            body = body[:r.start()] + tname + "_at(int(" + idx + "))" + body[e:]
            reads += 1
        assert re.search(r"\b" + re.escape(name) + r"\b", body) is None, name + " used other than by index"
        s = s[:head] + fn + s[head:m.start()] + body + s[close:]
        done.append((tname, n, reads))
    return s, done


if __name__ == "__main__":
    src = open(sys.argv[1], encoding="utf-8").read()
    out, done = switch_tables(src)
    if "--locals" in sys.argv:
        out, more = switch_locals(out)
        done += more
    open(sys.argv[2], "w", encoding="utf-8", newline="\n").write(out)
    for name, n, reads in done:
        print("%s: %d values, %d reads" % (name, n, reads))
