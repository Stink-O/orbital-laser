"""naga's GLSL `for` loops written as GLSL `for` loops, for NVIDIA's OpenGL compiler. naga writes a WGSL for loop (or a loop with a
`continuing` block) as

    bool loop_init = true;
    while(true) {
        if (!loop_init) {
            int _e47 = o_1;
            o_1 = (_e47 + 1);
        }
        loop_init = false;
        ...

Where the continuing block is only declarations and assignments, the loop becomes

    for (;; o_1 = (o_1 + 1)) {
        ...

(a temporary the block declares is declared before the loop and assigned in the step, in the same order: the same values;
`continue` goes to the step as it went to the flag's test).

    switch_loops(text) -> (text, n)
"""
import re

PAT = re.compile(r"^([ \t]*)bool (loop_init\w*) = true;\n\1while\(true\) \{\n\1    if \(!\2\) \{\n((?:\1        [^\n]*\n)*?)\1    \}\n\1    \2 = false;\n", re.M)


def switch_loops(s):
    n = 0
    def rep(m):
        nonlocal n
        ind, flag, block = m.group(1), m.group(2), m.group(3)
        stmts = [l.strip() for l in block.splitlines() if l.strip()]
        decls, exprs = [], []
        for st in stmts:
            d = re.fullmatch(r"([a-z0-9]+) (_e\d+) = (.+);", st)
            a = re.fullmatch(r"([A-Za-z_][\w.\[\]]*) = (.+);", st)
            if d:
                decls.append(ind + d.group(1) + " " + d.group(2) + ";\n")
                exprs.append(d.group(2) + " = " + d.group(3))
            elif a:
                exprs.append(a.group(1) + " = " + a.group(2))
            else:
                return m.group(0)
        if any(re.search(r"\b" + flag + r"\b", x) for x in exprs):
            return m.group(0)
        n += 1
        return "".join(decls) + ind + "for (;; " + ", ".join(exprs) + ") {\n"
    s = PAT.sub(rep, s)
    return s, n
