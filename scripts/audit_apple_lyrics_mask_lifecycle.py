"""Audit immutable Apple lyrics mask-cache callsites in an original APK.

Usage: python3 scripts/audit_apple_lyrics_mask_lifecycle.py ORIGINAL.apk classes2.dex [--shader|--layer|--matrix|--canvas|--paint]
Run once for each classes*.dex entry. `bad_methods=0` is required for a
complete instruction-width walk. With `--shader`, audit nested mask
color/stop/dirty accesses instead of cache lifecycle. This never modifies,
installs or extracts the user-supplied APK, and requires no non-stdlib
dependencies. `--layer` checks calls to the host Canvas save-layer Paint
accessors and direct accesses to its Q field. `--matrix` checks direct
shader creation and Matrix/local-matrix calls (including a subclass-typed
`setLocalMatrix` reference) from the exact host/mask classes.
`--canvas` and `--paint` list direct Canvas/Paint calls from those classes
for separate rendering-state interpretation audits.
"""

from __future__ import annotations

import struct
import sys
import zipfile


if len(sys.argv) not in (3, 4) or (
    len(sys.argv) == 4 and sys.argv[3] not in ("--shader", "--layer", "--matrix", "--canvas", "--paint")
):
    raise SystemExit(
        "Usage: audit_apple_lyrics_mask_lifecycle.py ORIGINAL.apk classesN.dex [--shader|--layer|--matrix|--canvas|--paint]"
    )
apk_path, dex_entry = sys.argv[1:3]
layer_mode = len(sys.argv) == 4 and sys.argv[3] == "--layer"
shader_mode = len(sys.argv) == 4 and sys.argv[3] == "--shader"
matrix_mode = len(sys.argv) == 4 and sys.argv[3] == "--matrix"
canvas_mode = len(sys.argv) == 4 and sys.argv[3] == "--canvas"
paint_mode = len(sys.argv) == 4 and sys.argv[3] == "--paint"
with zipfile.ZipFile(apk_path) as archive:
    dex = archive.read(dex_entry)

assert dex[:4] == b"dex\n"


def u16(p: int) -> int:
    return struct.unpack_from("<H", dex, p)[0]


def u32(p: int) -> int:
    return struct.unpack_from("<I", dex, p)[0]


def leb(p: int) -> tuple[int, int]:
    out = 0
    shift = 0
    while True:
        b = dex[p]
        p += 1
        out |= (b & 127) << shift
        if not (b & 128):
            return out, p
        shift += 7


string_count, string_off = u32(0x38), u32(0x3C)
type_count, type_off = u32(0x40), u32(0x44)
proto_count, proto_off = u32(0x48), u32(0x4C)
field_count, field_off = u32(0x50), u32(0x54)
method_count, method_off = u32(0x58), u32(0x5C)
class_count, class_off = u32(0x60), u32(0x64)

strings = []
for i in range(string_count):
    pos = u32(string_off + 4 * i)
    _, pos = leb(pos)
    strings.append(dex[pos:dex.index(b"\0", pos)].decode("utf-8", "replace"))
types = [strings[u32(type_off + 4 * i)] for i in range(type_count)]


def proto(i: int) -> str:
    pos = proto_off + 12 * i
    return_type = types[u32(pos + 4)]
    param_pos = u32(pos + 8)
    if not param_pos:
        return f"(){return_type}"
    count = u32(param_pos)
    parameters = ",".join(types[u16(param_pos + 4 + 2 * j)] for j in range(count))
    return "(" + parameters + ")" + return_type


fields = [
    f"{types[u16(field_off + 8 * i)]}->{strings[u32(field_off + 8 * i + 4)]}:{types[u16(field_off + 8 * i + 2)]}"
    for i in range(field_count)
]
methods = [
    f"{types[u16(method_off + 8 * i)]}->{strings[u32(method_off + 8 * i + 4)]}"
    f"{proto(u16(method_off + 8 * i + 2))}"
    for i in range(method_count)
]


def width(op: int, word: int, units: list[int], i: int) -> int:
    if word in (0x0100, 0x0200, 0x0300):
        if word == 0x0100:
            return 4 + units[i + 1] * 2
        if word == 0x0200:
            return 2 + units[i + 1] * 4
        element_bytes = units[i + 1]
        element_count = units[i + 2] | (units[i + 3] << 16)
        return 4 + (element_bytes * element_count + 1) // 2
    if op in (0x03, 0x06, 0x09, 0x14, 0x17, 0x1B, 0x24, 0x25, 0x26, 0x2A, 0x2B, 0x2C) or (
        0x6E <= op <= 0x72 or 0x74 <= op <= 0x78 or op in (0xFC, 0xFD)
    ):
        return 3
    if op == 0x18:
        return 5
    if op in (0xFA, 0xFB):
        return 4
    if op in (
        0x02, 0x05, 0x08, 0x13, 0x15, 0x16, 0x19, 0x1A, 0x1C,
        0x1F, 0x20, 0x22, 0x23, 0x29, 0x2D, 0x2E, 0x2F, 0x30,
        0x31, 0xFE, 0xFF,
    ):
        return 2
    if 0x32 <= op <= 0x3D or 0x44 <= op <= 0x6D or 0x90 <= op <= 0xAF or 0xD0 <= op <= 0xE2:
        return 2
    return 1


owner = "Lcom/apple/android/music/common/views/FullWidthAlphaGradientFlexboxLayout;"
mask_owner = "Lcom/apple/android/music/common/views/FullWidthAlphaGradientFlexboxLayout$a;"
targets = (
    "->v()", "->w(", "->onSizeChanged(", "->setPadding(",
    "->z(", "->x(", "->y(", "->getAllMasks(",
)


def wanted_method(target: str) -> bool:
    if paint_mode:
        return target.startswith("Landroid/graphics/Paint;->")
    if canvas_mode:
        return target.startswith("Landroid/graphics/Canvas;->")
    if matrix_mode:
        return "->setLocalMatrix(" in target or target.startswith((
            "Landroid/graphics/Matrix;->",
            "Landroid/graphics/Paint;->setShader(",
            "Landroid/graphics/LinearGradient;-><init>(",
        ))
    if layer_mode:
        return target.startswith(owner) and any(
            marker in target for marker in (
                "->getCanvasLayerPaint()", "->setCanvasLayerPaint("
            )
        )
    if shader_mode:
        return target.startswith(mask_owner) and any(
            marker in target for marker in ("->a(Z)V", "->b([I,[F,", "-><init>(")
        )
    return target.startswith(owner) and any(marker in target for marker in targets)


def wanted_field(target: str) -> bool:
    if matrix_mode or canvas_mode or paint_mode:
        return False
    if layer_mode:
        return target.startswith(owner) and "->Q:" in target
    if shader_mode:
        return (
            target.startswith(mask_owner) and any(
                marker in target for marker in (
                    "->g:", "->h:", "->i:", "->j:", "->e:", "->f:", "->k:",
                )
            ) or (
                target.startswith(owner) and any(
                    marker in target for marker in ("->R:", "->Q:")
                )
            )
        )
    return target.startswith(owner) and ("->O:" in target or "->P:" in target)


callers: dict[str, list[tuple[str, int, int]]] = {}
count_instructions = 0
count_methods = 0
bad_methods = 0
bad_examples: list[tuple[str, int, int, int]] = []
for cls in range(class_count):
    pos = class_off + 32 * cls
    cd = u32(pos + 24)
    if not cd:
        continue
    sf, cd = leb(cd)
    inf, cd = leb(cd)
    dm, cd = leb(cd)
    vm, cd = leb(cd)
    for _ in range(sf + inf):
        _, cd = leb(cd)
        _, cd = leb(cd)
    for method_section in (dm, vm):
        last = 0
        for _ in range(method_section):
            delta, cd = leb(cd)
            last += delta
            _, cd = leb(cd)
            code, cd = leb(cd)
            if not code:
                continue
            count_methods += 1
            count = u32(code + 12)
            units = list(struct.unpack_from(f"<{count}H", dex, code + 16))
            i = 0
            while i < count:
                word = units[i]
                op = word & 255
                try:
                    step = width(op, word, units, i)
                except (IndexError, OverflowError):
                    bad_methods += 1
                    bad_examples.append((methods[last], i, word, count))
                    break
                if step < 1 or i + step > count:
                    bad_methods += 1
                    bad_examples.append((methods[last], i, word, count))
                    break
                if (
                    0x6E <= op <= 0x72 or 0x74 <= op <= 0x78 or op in (0xFA, 0xFB)
                ) and step >= 2:
                    method_id = units[i + 1]
                    if method_id < len(methods):
                        target = methods[method_id]
                        if wanted_method(target) and (
                            not (matrix_mode or canvas_mode or paint_mode) or
                            methods[last].startswith((owner, mask_owner))
                        ):
                            callers.setdefault(target, []).append((methods[last], i, op))
                if (0x52 <= op <= 0x6D) and step >= 2:
                    field_id = units[i + 1]
                    if field_id < len(fields):
                        target = fields[field_id]
                        if wanted_field(target):
                            callers.setdefault(target, []).append((methods[last], i, op))
                i += step
                count_instructions += 1

prefix = f"DEX={dex_entry}" + (
    " mode=paint" if paint_mode else " mode=canvas" if canvas_mode else
    " mode=matrix" if matrix_mode else
    " mode=layer" if layer_mode else " mode=shader" if shader_mode else ""
)
print(f"{prefix} methods={count_methods} instructions={count_instructions} bad_methods={bad_methods}")
for item in bad_examples[:12]:
    print("UNPARSED", item)
for target, uses in sorted(callers.items()):
    print(f"TARGET {target} refs={len(uses)}")
    for caller, offset, op in uses:
        print(f"  {caller} +{offset:04d} opcode={op:02x}")
if bad_methods:
    raise SystemExit(f"Incomplete DEX walk: {bad_methods} unparsed methods")
