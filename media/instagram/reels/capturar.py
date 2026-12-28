"""Capture Gymmr's Android session locally, keeping the artwork outside Git."""

import json
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
DRAW = Path("app/src/main/java/com/gymmr/app/training/Drawing.kt")
TEST = Path("app/src/test/java/com/gymmr/app/ScreensTest.kt")


def capture(folder: Path):
    if folder.is_relative_to(ROOT):
        raise ValueError("Use uma pasta fora do repositório para a captura.")
    sprites = folder / "sprites"
    screen = folder / "screen"
    info = json.loads((sprites / "sprites.json").read_text())
    for name in ("bench-press", "db-bench-press"):
        assert info[name] == 9 and (sprites / f"{name}.png").exists()
    screen.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=folder) as work:
        target = Path(work)
        archive = target / "android.tar"
        subprocess.run(
            [
                "git",
                "archive",
                "-o",
                archive,
                "HEAD",
                "app",
                "gradle",
                "gradlew",
                "settings.gradle.kts",
                "build.gradle.kts",
                "gradle.properties",
                "server/catalog",
                "server/bank/app.json",
            ],
            check=True,
            cwd=ROOT,
        )
        subprocess.run(["tar", "-xf", archive], check=True, cwd=target)
        drawing = target / DRAW
        src = drawing.read_text().replace(
            "val clock = rememberClock(Strip.STEP)", "val clock = reelTime", 1
        )
        drawing.write_text(
            src + "\nval reelTime = androidx.compose.runtime.mutableLongStateOf(0L)\n"
        )
        test = target / TEST
        source = test.read_text()
        start = source.index("private fun openSession(")
        source = source[:start] + source[start:].replace(
            "Sample.drawStandIns(compose.activity)",
            """
        File(compose.activity.noBackupFilesDir, "exercises").also { dest ->
            dest.mkdirs()
            listOf("bench-press", "db-bench-press").forEach { id ->
                File(SPRITES_DIR,"$id.png").copyTo(File(dest,"$id.png"),overwrite=true)
            }
        }""".replace("SPRITES_DIR", json.dumps(str(sprites))),
            1,
        )
        recorder = """
    @Test
    fun film() {
        openSession()
        fun shoot(name: String) {
            for (i in 0..8) {
                compose.runOnIdle {
                    com.gymmr.app.training.reelTime.longValue =
                        if (i == 0) 0L else 540L + (i - 1) * 90L
                }
                compose.waitForIdle()
                compose.onNode(isRoot()).captureRoboImage(File(SCREEN_DIR, "$name$i.png").absolutePath)
            }
        }
        shoot("barra")
        tap("Aparelho ocupado")
        assertEquals("db-bench-press", now.current!!.id)
        compose.onNodeWithContentDescription("Fechar").performClick()
        shoot("halter")
    }
}
"""
        test.write_text(
            source.rstrip()[:-1]
            + recorder.replace("SCREEN_DIR", json.dumps(str(screen)))
        )
        subprocess.run(
            [
                "./gradlew",
                "--max-workers=2",
                "--no-configuration-cache",
                "recordRoborazziDebug",
                "--tests",
                "*ScreensTest.film",
            ],
            cwd=target,
            check=True,
        )
    for kind in ("barra", "halter"):
        assert len({(screen / f"{kind}{i}.png").read_bytes() for i in range(9)}) == 9
    shutil.copyfile(HERE / "public/som.mp3", screen / "som.mp3")


if __name__ == "__main__":
    capture(Path(sys.argv[1]).resolve())
