import unittest

from risk_label import COMMENT_MARKER, HIGH, LOW, MEDIUM, assess, comment_for, own_comment

BACKEND = "backend/src/main/kotlin/com/kitoha/moonroute/"


def changed(filename, status="modified", previous=None):
    file = {"filename": filename, "status": status}
    return file | {"previous_filename": previous} if previous else file


def names_of(assessment):
    return [reason.name for reason in assessment.reasons]


class RiskLabelTest(unittest.TestCase):
    def test_high_risk_paths(self):
        expected_reasons = {
            "backend/src/main/resources/db/migration/V7__x.sql": "DB 구조",
            BACKEND + "lasttrain/JourneyPlanner.kt": "막차 계산",
            BACKEND + "meeting/MeetingService.kt": "모임·개인정보",
            BACKEND + "ratelimit/ClientAddress.kt": "권한·요청 제한",
            "backend/src/main/resources/application.yaml": "배포·CI 설정",
            ".github/workflows/backend.yml": "배포·CI 설정",
            "backend/build.gradle.kts": "라이브러리",
            "frontend/pnpm-lock.yaml": "라이브러리",
        }
        for path, reason in expected_reasons.items():
            with self.subTest(path):
                assessment = assess([changed("README.md"), changed(path)])
                self.assertEqual((HIGH, [reason]), (assessment.level, names_of(assessment)))

    def test_lists_most_important_reason_first(self):
        calculation, migration = BACKEND + "lasttrain/BusRide.kt", "backend/src/main/resources/db/migration/V7__x.sql"
        self.assertEqual(["DB 구조", "막차 계산"], names_of(assess([changed(calculation), changed(migration)])))

    def test_screens_search_and_unknown_files_are_medium(self):
        for path in ("frontend/src/pages/ResultPage.tsx", BACKEND + "place/PlaceSearch.kt", "unknown.txt"):
            with self.subTest(path):
                self.assertEqual(MEDIUM, assess([changed(path)]).level)

    def test_documents_tests_and_guide_pages_are_low(self):
        files = [
            changed("README.md"),
            changed("frontend/src/pages/HowItWorksPage.tsx"),
            changed("frontend/src/pages/ResultPage.test.tsx"),
            changed("backend/src/test/kotlin/com/kitoha/moonroute/lasttrain/BusRideTest.kt", "added"),
        ]
        self.assertEqual(LOW, assess(files).level)

    def test_removed_test_is_not_low(self):
        self.assertEqual(MEDIUM, assess([changed("frontend/src/pages/ResultPage.test.tsx", "removed")]).level)

    def test_moving_risky_file_away_stays_high(self):
        moved = changed("docs.md", "renamed", BACKEND + "lasttrain/BusRide.kt")
        self.assertEqual(HIGH, assess([moved]).level)

    def test_no_files_is_not_low(self):
        self.assertEqual(MEDIUM, assess([]).level)

    def test_comment_explains_problem_with_largest_files(self):
        files = [changed(f"{BACKEND}lasttrain/F{size}.kt") | {"changes": size} for size in range(5)]
        self.assertEqual(
            "<!-- risk-label -->\n**🔴 위험도 높음**\n\n"
            "- **막차 계산**: 시각이 틀리면 막차를 놓칠 수 있음 (`F4.kt`, `F3.kt` 외 3개)",
            comment_for(assess(files)),
        )

    def test_ignores_marked_comment_written_by_someone_else(self):
        copied = {"id": 1, "user": {"login": "someone"}, "body": f"{COMMENT_MARKER} low"}
        own = {"id": 2, "user": {"login": "github-actions[bot]"}, "body": f"{COMMENT_MARKER} high"}

        self.assertIsNone(own_comment([copied]))
        self.assertEqual(own, own_comment([copied, own]))

    def test_low_risk_comment_has_reason_without_files(self):
        text = comment_for(assess([changed("README.md")]))
        self.assertTrue(text.endswith("- **문서, 테스트, 안내 화면**: 막차 계산과 저장된 정보에 영향 없음"))


if __name__ == "__main__":
    unittest.main()
