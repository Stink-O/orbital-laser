"""naga's GLSL local arrays held as plain variables, for NVIDIA's OpenGL compiler: a function's own array that is indexed as the
pass runs is kept in local memory by NVIDIA's OpenGL compiler (its NV_gpu_program5 assembly declares it `TEMP lmemN[...]`, every
element a 16-byte slot, every read and write a local-memory access); here each element becomes a variable of its own and each access
by index a `switch` over them, which the compiler keeps in registers. The same values are read and written.

    switch_arrays(text, names) -> (text, done)    names: {"function": ["array", ...]}; "" for the module's own (private) arrays

Only the statement forms naga writes are taken: `NAME = TYPE[N](...);`, `NAME[expr] = value;` and `TYPE VAR = NAME[expr];` (a swizzle after it too); any other use fails.
"""
import re

NL = chr(10)


def _fn_span(s, fname):
    m = re.search(r"^[A-Za-z_][\w]* " + re.escape(fname) + r"\([^;{]*\) \{$", s, re.M)
    assert m, fname
    return m.start(), s.index(NL + "}" + NL, m.start()) + 2


def _split(items):
    """The top-level comma-separated items of a constructor's list."""
    out, depth, cur = [], 0, ""
    for ch in items + ",":
        if ch == "," and depth == 0:
            out.append(cur.strip())
            cur = ""
            continue
        depth += (ch == "(") - (ch == ")")
        cur += ch
    return out


def switch_arrays(s, names):
    done = []
    for fname, arrays in names.items():
        a, b = _fn_span(s, fname) if fname else (0, len(s))
        body = s[a:b]
        for name in arrays:
            m = re.search(r"^([ \t]" + ("+" if fname else "*") + r")([a-z0-9]+) " + re.escape(name) + r"\[(\d+)\]( = \2\[\3\]\(([^;]*)\))?;$", body, re.M)
            assert m, (fname, name)
            ind, ty, n = m.group(1), m.group(2), int(m.group(3))
            init = None
            if m.group(5) is not None:
                init = _split(m.group(5))
                assert len(init) == n, (name, len(init))
            decl = ind + ty + " " + ", ".join(name.rstrip("_") + "_r" + str(k) + ("" if init is None else " = " + init[k]) for k in range(n)) + ";"
            body = body[:m.start()] + decl + body[m.end():]

            def write(w):
                i2, idx, val = w.group(1), w.group(2), w.group(3)
                return (i2 + "switch (int(" + idx + ")) {" + NL + "".join(i2 + "    case " + str(k) + ": " + name.rstrip("_") + "_r" + str(k) + " = " + val
                        + "; break;" + NL for k in range(n)) + i2 + "    default: break;" + NL + i2 + "}")

            def read(r):
                i2, t2, v, idx, sw = r.group(1), r.group(2), r.group(3), r.group(4), r.group(5) or ""
                return (i2 + t2 + " " + v + ";" + NL + i2 + "switch (int(" + idx + ")) {" + NL + "".join(i2 + "    case " + str(k) + ": " + v + " = "
                        + name.rstrip("_") + "_r" + str(k) + sw + "; break;" + NL for k in range(n - 1)) + i2 + "    default: " + v + " = " + name.rstrip("_") + "_r" + str(n - 1)
                        + sw + "; break;" + NL + i2 + "}")
            def whole(w):
                i2, items = w.group(1), _split(w.group(2))
                assert len(items) == n, (name, "whole assignment")
                return NL.join(i2 + name.rstrip("_") + "_r" + str(k) + " = " + items[k] + ";" for k in range(n))
            body, nwh = re.subn(r"^([ \t]+)" + re.escape(name) + r" = " + ty + r"\[" + str(n) + r"\]\((.*)\);$", whole, body, flags=re.M)
            body, nw = re.subn(r"^([ \t]+)" + re.escape(name) + r"\[([^\]=;]+)\] = ([^;]+);$", write, body, flags=re.M)
            body, nr = re.subn(r"^([ \t]+)([a-z0-9]+) (\w+) = " + re.escape(name) + r"\[([^\]=;]+)\](\.[xyzw]+)?;$", read, body, flags=re.M)
            assert re.search(r"\b" + re.escape(name) + r"\[", body) is None, (fname, name, "used other than as naga writes it")
            done.append(((fname + "." if fname else "") + name, n, nw + nwh, nr))
        s = s[:a] + body + s[b:]
    return s, done
