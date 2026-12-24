import json
import os
import re
import subprocess
import sys
from dataclasses import dataclass, field

COMMENT_MARKER = "<!-- risk-label -->"
MAX_LISTED_FILES = 5
BACKEND_CODE = r"^backend/src/main/kotlin/com/kitoha/moonroute/"

HIGH_RISK_PATHS = [
    ("DB 구조", r"/db/migration/"),
    ("막차 계산", BACKEND_CODE + r"(lasttrain|timetable|busdata)/"),
    ("모임·개인정보", BACKEND_CODE + r"meeting/"),
    ("권한·요청 제한", BACKEND_CODE + r"(config|ratelimit)/"),
    ("배포·CI 설정", r"^\.github/|(^|/)(Dockerfile|compose\.ya?ml|vercel\.json)$|^backend/src/main/resources/application"),
    ("라이브러리", r"\.gradle\.kts$|^backend/gradle|(^|/)(package\.json|pnpm-lock\.yaml|pnpm-workspace\.yaml)$"),
]
TEST_PATH = r"^backend/src/test/|^frontend/src/test/|\.test\.tsx?$"
LOW_RISK_PATHS = [
    r"\.md$",
    r"^frontend/design/",
    r"^frontend/src/pages/(HomePage|HowItWorksPage)\.tsx$",
    r"(^|/)\.gitignore$",
    TEST_PATH,
]


@dataclass(frozen=True)
class Level:
    label: str
    title: str
    color: str
    description: str


LOW = Level("risk: low", "🟢 위험도 낮음", "0e8a16", "문서, 테스트, 안내 화면만 변경")
MEDIUM = Level("risk: medium", "🟡 위험도 보통", "fbca04", "화면 동작이나 조회 기능 변경")
HIGH = Level("risk: high", "🔴 위험도 높음", "d93f0b", "막차 계산, DB, 개인정보, 권한, 배포 설정 변경")
LEVELS = [LOW, MEDIUM, HIGH]


@dataclass
class Assessment:
    level: Level
    reasons: list[str] = field(default_factory=list)
    files: list[str] = field(default_factory=list)


def assess(files):
    reasons, risky_files = [], []
    for reason, pattern in HIGH_RISK_PATHS:
        matched = [file["filename"] for file in files if any(re.search(pattern, path) for path in paths_of(file))]
        if matched:
            reasons.append(reason)
            risky_files += [path for path in matched if path not in risky_files]
    if reasons:
        return Assessment(HIGH, reasons, risky_files)
    unclear = [file["filename"] for file in files if not is_low_risk(file)]
    if unclear or not files:
        return Assessment(MEDIUM, ["화면이나 기능 코드"], unclear)
    return Assessment(LOW, ["문서, 테스트, 안내 화면"], [])


def paths_of(file):
    return [path for path in (file["filename"], file.get("previous_filename")) if path]


def is_low_risk(file):
    if file["status"] == "removed" and re.search(TEST_PATH, file["filename"]):
        return False
    return all(any(re.search(pattern, path) for pattern in LOW_RISK_PATHS) for path in paths_of(file))


def comment_for(assessment):
    lines = [COMMENT_MARKER, f"**{assessment.level.title}**: {', '.join(assessment.reasons)}"]
    if assessment.files:
        lines += ["", "먼저 볼 파일"]
        lines += [f"- `{path}`" for path in assessment.files[:MAX_LISTED_FILES]]
        hidden = len(assessment.files) - MAX_LISTED_FILES
        if hidden > 0:
            lines.append(f"- 외 {hidden}개")
    return "\n".join(lines)


def github(path, *options, body=None):
    command = ["gh", "api", f"repos/{os.environ['GITHUB_REPOSITORY']}/{path}", *options]
    if body is not None:
        command += ["--input", "-"]
    result = subprocess.run(
        command,
        input=None if body is None else json.dumps(body),
        capture_output=True,
        text=True,
    )
    if result.returncode != 0:
        raise RuntimeError(f"GitHub API {path} failed: {result.stderr.strip()}")
    return json.loads(result.stdout) if result.stdout.strip() else None


def list_all(path):
    pages = github(f"{path}?per_page=100", "--paginate", "--slurp")
    return [item for page in pages for item in page]


def update_label(number, level):
    current = {label["name"] for label in list_all(f"issues/{number}/labels")}
    if level.label not in current:
        github(f"issues/{number}/labels", body={"labels": [level.label]})
    for other in LEVELS:
        if other != level and other.label in current:
            github(f"issues/{number}/labels/{other.label.replace(' ', '%20')}", "--method", "DELETE")


def update_comment(number, text):
    previous = next(
        (comment for comment in list_all(f"issues/{number}/comments") if comment["body"].startswith(COMMENT_MARKER)),
        None,
    )
    if previous is None:
        github(f"issues/{number}/comments", body={"body": text})
    elif previous["body"] != text:
        github(f"issues/comments/{previous['id']}", "--method", "PATCH", body={"body": text})


def main(numbers):
    for number in numbers:
        assessment = assess(list_all(f"pulls/{number}/files"))
        update_label(number, assessment.level)
        update_comment(number, comment_for(assessment))
        print(f"#{number} {assessment.level.label}: {', '.join(assessment.reasons)}")


if __name__ == "__main__":
    main([int(number) for number in sys.argv[1:]])
