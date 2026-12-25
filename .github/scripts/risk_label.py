import json
import os
import re
import subprocess
import sys
from dataclasses import dataclass

COMMENT_MARKER = "<!-- risk-label -->"
COMMENT_AUTHOR = "github-actions[bot]"
MAX_FILES_PER_REASON = 2
BACKEND_CODE = r"^backend/src/main/kotlin/com/kitoha/moonroute/"

HIGH_RISK_PATHS = [
    ("DB 구조", "잘못되면 저장된 데이터가 깨지고 되돌리기 어려움", r"/db/migration/"),
    ("막차 계산", "시각이 틀리면 막차를 놓칠 수 있음", BACKEND_CODE + r"(lasttrain|timetable|busdata)/"),
    ("모임·개인정보", "닉네임이나 동네가 새거나 잘못 지워질 수 있음", BACKEND_CODE + r"meeting/"),
    ("권한·요청 제한", "남이 관리 기능을 쓰거나 정상 사용자가 막힐 수 있음", BACKEND_CODE + r"(config|ratelimit)/"),
    (
        "배포·CI 설정",
        "서버가 안 뜨거나 검사가 빠질 수 있음",
        r"^\.github/|(^|/)(Dockerfile|compose\.ya?ml|vercel\.json)$|^backend/src/main/resources/application",
    ),
    (
        "라이브러리",
        "빌드가 깨지거나 보안 문제가 들어올 수 있음",
        r"\.gradle\.kts$|^backend/gradle|(^|/)(package\.json|pnpm-lock\.yaml|pnpm-workspace\.yaml)$",
    ),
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


@dataclass(frozen=True)
class Reason:
    name: str
    problem: str
    files: list[str]


@dataclass(frozen=True)
class Assessment:
    level: Level
    reasons: list[Reason]


def assess(files):
    largest_first = sorted(files, key=lambda file: -file.get("changes", 0))
    reasons = []
    for name, problem, pattern in HIGH_RISK_PATHS:
        matched = [
            file["filename"] for file in largest_first if any(re.search(pattern, path) for path in paths_of(file))
        ]
        if matched:
            reasons.append(Reason(name, problem, matched))
    if reasons:
        return Assessment(HIGH, reasons)
    unclear = [file["filename"] for file in largest_first if not is_low_risk(file)]
    if unclear or not files:
        return Assessment(MEDIUM, [Reason("화면이나 기능 코드", "화면이나 검색이 잘못 동작할 수 있음", unclear)])
    return Assessment(LOW, [Reason("문서, 테스트, 안내 화면", "막차 계산과 저장된 정보에 영향 없음", [])])


def paths_of(file):
    return [path for path in (file["filename"], file.get("previous_filename")) if path]


def is_low_risk(file):
    if file["status"] == "removed" and re.search(TEST_PATH, file["filename"]):
        return False
    return all(any(re.search(pattern, path) for pattern in LOW_RISK_PATHS) for path in paths_of(file))


def comment_for(assessment):
    lines = [COMMENT_MARKER, f"**{assessment.level.title}**", ""]
    lines += [f"- **{reason.name}**: {reason.problem}{files_text(reason.files)}" for reason in assessment.reasons]
    return "\n".join(lines)


def files_text(paths):
    if not paths:
        return ""
    names = ", ".join(f"`{path.rsplit('/', 1)[-1]}`" for path in paths[:MAX_FILES_PER_REASON])
    hidden = len(paths) - MAX_FILES_PER_REASON
    return f" ({names} 외 {hidden}개)" if hidden > 0 else f" ({names})"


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


def own_comment(comments):
    return next(
        (
            comment
            for comment in comments
            if comment["user"]["login"] == COMMENT_AUTHOR and comment["body"].startswith(COMMENT_MARKER)
        ),
        None,
    )


def update_comment(number, text):
    previous = own_comment(list_all(f"issues/{number}/comments"))
    if previous is None:
        github(f"issues/{number}/comments", body={"body": text})
    elif previous["body"] != text:
        github(f"issues/comments/{previous['id']}", "--method", "PATCH", body={"body": text})


def main(numbers):
    for number in numbers:
        assessment = assess(list_all(f"pulls/{number}/files"))
        update_label(number, assessment.level)
        update_comment(number, comment_for(assessment))
        print(f"#{number} {assessment.level.label}: {', '.join(reason.name for reason in assessment.reasons)}")


if __name__ == "__main__":
    main([int(number) for number in sys.argv[1:]])
