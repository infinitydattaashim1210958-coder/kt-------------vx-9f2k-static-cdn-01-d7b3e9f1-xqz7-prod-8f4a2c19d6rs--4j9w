#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="${ARTEFACT_OUT_DIR:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)}"
OVERLAY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../artefact-overlay" && pwd)"

ARTEFACT_REPO="https://github.com/ArtefactApp/Artefact.git"
ARTEFACT_COMMIT="4e90790ed36a1e3fe5ab7158df00ceab3147d581"
MARKER_FILE="${ROOT_DIR}/artefact/.artefact-commit"

apply_overlay() {
  echo "=== Applying Swadhyay integration overlay to artefact/ ==="
  cp "${OVERLAY_DIR}/build.gradle.kts" "${ROOT_DIR}/artefact/build.gradle.kts"
  cp "${OVERLAY_DIR}/AndroidManifest.xml" "${ROOT_DIR}/artefact/src/main/AndroidManifest.xml"
  cp "${OVERLAY_DIR}/ArtefactHost.kt" "${ROOT_DIR}/artefact/src/main/java/com/chethan616/clearpdf/ArtefactHost.kt"
  cp "${OVERLAY_DIR}/ArtefactApplication.kt" "${ROOT_DIR}/artefact/src/main/java/com/chethan616/clearpdf/ArtefactApplication.kt"
  cp "${OVERLAY_DIR}/ArtefactFileProvider.kt" "${ROOT_DIR}/artefact/src/main/java/com/chethan616/clearpdf/ArtefactFileProvider.kt"

  if [[ -f "${ROOT_DIR}/artefact/src/main/res/xml/file_paths.xml" ]]; then
    mv "${ROOT_DIR}/artefact/src/main/res/xml/file_paths.xml" "${ROOT_DIR}/artefact/src/main/res/xml/artefact_file_paths.xml"
  fi

  python3 - "${ROOT_DIR}" <<'PY'
import pathlib, sys

root = pathlib.Path(sys.argv[1])

def replace_once(path: pathlib.Path, old: str, new: str) -> None:
    text = path.read_text(encoding="utf-8")
    if new in text and old not in text:
        return  # already patched
    count = text.count(old)
    if count != 1:
        raise RuntimeError(f"Expected 1 occurrence of {old!r} in {path}, found {count}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")

qp = root / "artefact/src/main/java/com/chethan616/clearpdf/preview/QuickPreviewActivity.kt"
replace_once(qp, "import com.chethan616.clearpdf.ArtefactApplication", "import com.chethan616.clearpdf.ArtefactHost")
replace_once(qp, "private val app get() = application as ArtefactApplication", "private val appEngine get() = ArtefactHost.engine(application)")
replace_once(qp, "val eng = app.engine.await().getOrNull() ?: run {", "val eng = appEngine.await().getOrNull() ?: run {")

avm = root / "artefact/src/main/java/com/chethan616/clearpdf/ui/AppViewModel.kt"
replace_once(avm, "import com.chethan616.clearpdf.ArtefactApplication", "import com.chethan616.clearpdf.ArtefactHost")
replace_once(avm, "private val application = app as ArtefactApplication", "private val appEngine get() = ArtefactHost.engine(getApplication<Application>())")
replace_once(avm, "val mime = runCatching { application.contentResolver.getType(uri) }.getOrNull()", "val mime = runCatching { getApplication<Application>().contentResolver.getType(uri) }.getOrNull()")
replace_once(avm, "val intent = Intent(application, WindowActivity::class.java)", "val intent = Intent(getApplication<Application>(), WindowActivity::class.java)")
replace_once(avm, "if (application.checkUriPermission(uri, android.os.Process.myPid(), android.os.Process.myUid(), flag)", "if (getApplication<Application>().checkUriPermission(uri, android.os.Process.myPid(), android.os.Process.myUid(), flag)")
replace_once(avm, "val eng = engine ?: application.engine.await().getOrNull() ?: run {", "val eng = engine ?: appEngine.await().getOrNull() ?: run {")
replace_once(avm, "val found = (engine ?: application.engine.await().getOrNull())?.let", "val found = (engine ?: appEngine.await().getOrNull())?.let")
replace_once(avm, "application.engine.await().onSuccess { engine = it }.onFailure { engineProblem = it.userMessage }", "appEngine.await().onSuccess { engine = it }.onFailure { engineProblem = it.userMessage }")
PY
}

if [[ -f "${MARKER_FILE}" ]] && [[ "$(cat "${MARKER_FILE}")" == "${ARTEFACT_COMMIT}" ]] && \
   [[ -d "${ROOT_DIR}/artefact-engine/mobile" ]] && [[ -d "${ROOT_DIR}/backdrop/src" ]]; then
  echo "Artefact ${ARTEFACT_COMMIT} already fetched; re-applying overlay."
  apply_overlay
  exit 0
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "${TMP_DIR}"' EXIT

echo "=== Fetching ArtefactApp/Artefact @ ${ARTEFACT_COMMIT} ==="
mkdir -p "${TMP_DIR}/repo"
git -C "${TMP_DIR}/repo" init -q
git -C "${TMP_DIR}/repo" remote add origin "${ARTEFACT_REPO}"
git -C "${TMP_DIR}/repo" fetch --depth 1 origin "${ARTEFACT_COMMIT}"
git -C "${TMP_DIR}/repo" checkout -q FETCH_HEAD

rm -rf "${ROOT_DIR}/artefact-engine" "${ROOT_DIR}/backdrop" "${ROOT_DIR}/artefact"
mkdir -p "${ROOT_DIR}/third_party/artefact"
cp -a "${TMP_DIR}/repo/engine" "${ROOT_DIR}/artefact-engine"
cp -a "${TMP_DIR}/repo/android/backdrop" "${ROOT_DIR}/backdrop"
cp -a "${TMP_DIR}/repo/android/app" "${ROOT_DIR}/artefact"
cp -a \
  "${TMP_DIR}/repo/LICENSE-MIT" \
  "${TMP_DIR}/repo/LICENSE-APACHE" \
  "${TMP_DIR}/repo/NOTICE" \
  "${TMP_DIR}/repo/ATTRIBUTION.md" \
  "${ROOT_DIR}/third_party/artefact/"

apply_overlay
printf '%s\n' "${ARTEFACT_COMMIT}" > "${MARKER_FILE}"
echo "=== Artefact ${ARTEFACT_COMMIT} ready ==="
