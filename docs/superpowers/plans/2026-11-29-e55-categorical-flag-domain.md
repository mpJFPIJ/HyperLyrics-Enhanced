# E-55 — Boolean numeric flag domains in trace consistency

The five native-mask Kotlin `details()` producers serialize Boolean
status values as numeric `0` or `1` (including E-10's layer-active flag).
The offline parser accepts nonnegative numbers through its generic safe
metric syntax. Until now a `flag=2` might be treated as merely
incomplete without being marked internally inconsistent.

Make the source-proven 0/1 value domains explicit in `_consistent` for
all the Boolean mask-stage fields, while retaining absent fields as
unknown under E-47. Author a parameterized synthetic test spanning all
five stages. Do not change Android producer, transport or native mask;
leave Python test execution for the single final A–K gate.
