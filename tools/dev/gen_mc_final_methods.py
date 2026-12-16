#!/usr/bin/env python3
"""Writes loader/src/main/resources/legacyconnector/forward/1.20.1/mc-final-methods.txt.gz: the final instance methods of the Minecraft 1.21.1 + NeoForge
classes that mod classes can extend (public or protected methods of public classes). Older versions left some of them open
(CropBlock.isMaxAge, LivingEntity.eat); a translated mod class that overrides one gets a `public-f` / `protected-f` line in its jar's access
transformer (ClassShape1201), or the class fails to load ("overrides final method"). Final classes count too: a mod class that extends one
(a record such as MapDecoration, listed in mc-closed.txt.gz) has the class opened, but the record's final equals/hashCode/toString stay final.

One line per method: owner TAB name+desc TAB public|protected.

usage: gen_mc_final_methods.py <merged.jar> [out.txt.gz]
"""
import gzip, struct, sys, zipfile

PREFIXES = ("net/minecraft/", "net/neoforged/neoforge/", "com/mojang/blaze3d/", "com/mojang/math/")
ACC_PUBLIC, ACC_PRIVATE, ACC_PROTECTED, ACC_STATIC, ACC_FINAL = 0x1, 0x2, 0x4, 0x8, 0x10
ACC_SYNTHETIC, ACC_BRIDGE, ACC_INTERFACE, ACC_ENUM = 0x1000, 0x40, 0x200, 0x4000


def parse(data):
    pos = 8
    n = struct.unpack_from(">H", data, pos)[0]; pos += 2
    utf = {}; cls = {}
    i = 1
    while i < n:
        t = data[pos]
        if t == 1:
            ln = struct.unpack_from(">H", data, pos + 1)[0]
            utf[i] = data[pos + 3:pos + 3 + ln].decode("utf-8", "replace"); pos += 3 + ln
        elif t == 7: cls[i] = struct.unpack_from(">H", data, pos + 1)[0]; pos += 3
        elif t in (3, 4, 9, 10, 11, 12, 17, 18): pos += 5
        elif t in (5, 6): pos += 9; i += 1
        elif t in (8, 16, 19, 20): pos += 3
        elif t == 15: pos += 4
        else: raise ValueError(t)
        i += 1
    acc, this, sup = struct.unpack_from(">HHH", data, pos); pos += 6
    nif = struct.unpack_from(">H", data, pos)[0]; pos += 2 + 2 * nif

    def members(pos):
        count = struct.unpack_from(">H", data, pos)[0]; pos += 2
        out = []
        for _ in range(count):
            macc, name, desc, nattr = struct.unpack_from(">HHHH", data, pos); pos += 8
            for _ in range(nattr):
                ln = struct.unpack_from(">I", data, pos + 2)[0]; pos += 6 + ln
            out.append((macc, utf[name], utf[desc]))
        return out, pos

    _, pos = members(pos)  # fields
    methods, pos = members(pos)
    return utf[cls[this]], acc, methods


def main():
    src = sys.argv[1]
    out = sys.argv[2] if len(sys.argv) > 2 else "loader/src/main/resources/legacyconnector/forward/1.20.1/mc-final-methods.txt.gz"
    lines = []
    with zipfile.ZipFile(src) as z:
        for nm in z.namelist():
            if not nm.endswith(".class") or not nm.startswith(PREFIXES): continue
            try: name, acc, methods = parse(z.read(nm))
            except Exception: continue
            if acc & (ACC_INTERFACE | ACC_ENUM) or not acc & ACC_PUBLIC: continue
            for macc, mname, mdesc in methods:
                if not macc & ACC_FINAL or macc & (ACC_STATIC | ACC_PRIVATE | ACC_SYNTHETIC | ACC_BRIDGE) or mname.startswith("<"): continue
                vis = "public" if macc & ACC_PUBLIC else "protected" if macc & ACC_PROTECTED else None
                if vis: lines.append(name + "\t" + mname + mdesc + "\t" + vis)
    lines.sort()
    with gzip.open(out, "wt", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    print(len(lines), "final methods ->", out)


main()
