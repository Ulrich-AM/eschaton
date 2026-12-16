"""Verify production packaging without imposing a fixed set of future content assets."""
import pathlib
import re
import sys
import zipfile

root = pathlib.Path(__file__).resolve().parents[1]
runtime = root / "src/yugen/graphics/animation"
fixtures = root / "tests/fixtures/animations"
required = {
    "yugen/graphics/animation/" + path.stem + ".class"
    for path in runtime.glob("*.java")
}
assert required, "No reusable animation classes found"
for path in (root / "assets/animations").rglob("*.json"):
    required.add(path.relative_to(root / "assets").as_posix())
required.add("mod.hjson")
mechanical = root / "src/yugen/systems/mechanical"
required.update("yugen/systems/mechanical/" + p.stem + ".class" for p in mechanical.glob("*.java"))
if mechanical.exists():
    required.add("yugen/world/blocks/mechanical/MechanicalBlock.class")
pressure = root / "src/yugen/systems/pressure"
required.update("yugen/systems/pressure/" + p.stem + ".class" for p in pressure.glob("*.java"))
required.update({"yugen/world/blocks/fluid/PressureBlock.class", "yugen/systems/IndustrialSimulation.class"})
industrial = root / "src/yugen/systems/industrial"
required.update("yugen/systems/industrial/" + p.stem + ".class" for p in industrial.glob("*.java"))
required.update("yugen/world/blocks/industrial/" + p.stem + ".class" for p in (root / "src/yugen/world/blocks/industrial").glob("*.java"))
required.add("yugen/graphics/IndustrialVisuals.class")
required.update("sprites/blocks/placeholder-"+n+".png" for n in ("1x1","2x2","3x3","directional"))
fixture_names = {p.name for p in fixtures.glob("*.json")}
test_classes = {p.stem for p in (root / "tests").rglob("*.java")}

for filename in sys.argv[1:]:
    with zipfile.ZipFile(filename) as archive:
        names = set(archive.namelist())
        missing = required - names
        assert not missing, f"{filename}: missing {sorted(missing)}"
        forbidden = [
            name for name in names
            if re.search(r"(^|/)(TestHatchBlock|TestTurretBlock)(\$[^/]+)?\.class$", name)
            or re.search(r"(^|/)test-(hatch|turret)[^/]*\.png$", name)
            or name.startswith(("tests/", "fixtures/", "org/junit/", "org/opentest4j/", "org/apiguardian/"))
            or pathlib.PurePosixPath(name).name in fixture_names
            or any(pathlib.PurePosixPath(name).name.split("$")[0].removesuffix(".class") == cls
                   and name.endswith(".class") for cls in test_classes)
        ]
        assert not forbidden, f"{filename}: forbidden entries {sorted(forbidden)}"
        bundle = "bundles/bundle.properties"
        if bundle in names:
            text = archive.read(bundle).decode("utf-8")
            assert "block.yugen-test-hatch." not in text and "block.yugen-test-turret." not in text
        if pathlib.Path(filename).name == "yugen.jar":
            assert "classes.dex" in names, "Combined JAR missing Android dex"
        print(f"PRODUCTION PACKAGING PASSED: {filename} ({len(required)} required entries)")
