package com.github.trendingdaily;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

public final class ReportArchiverTest {
    public static void main(String[] args) throws Exception {
        archivesReportIntoWeekFolderAndUpdatesSeenProjects();
        appendsDuplicateNoticeAndBuildsGitCommands();
        doesNotIncrementSeenCountWhenRerunForSameDate();
        restoresDuplicateNoticeWhenSameDateReportIsRegenerated();
        treatsTrailingSlashRepoUrlAsSameProject();
    }

    private static void treatsTrailingSlashRepoUrlAsSameProject() throws Exception {
        Path root = Files.createTempDirectory("report-archiver-url-normalization-test");
        Files.writeString(root.resolve("seen-projects.json"), """
                {
                  "projects": [
                    {
                      "repoUrl": "https://github.com/example/alpha",
                      "firstSeenDate": "2026-05-20",
                      "lastSeenDate": "2026-05-20",
                      "seenCount": 1
                    }
                  ]
                }
                """);
        Path report = root.resolve("2026-05-25_to_2026-05-29").resolve("2026-05-27.html");
        Files.createDirectories(report.getParent());
        Files.writeString(report, """
                <article data-repo-url="https://github.com/example/alpha/">
                  <p class="description">Agent tooling.</p>
                </article>
                """);

        ReportArchiver.archive(root, LocalDate.parse("2026-05-27"), true);

        String seen = Files.readString(root.resolve("seen-projects.json"));
        assertContains(seen, "\"repoUrl\": \"https://github.com/example/alpha\"");
        assertContains(seen, "\"seenCount\": 2");
        assertDoesNotContain(seen, "\"repoUrl\": \"https://github.com/example/alpha/\"");
    }

    private static void restoresDuplicateNoticeWhenSameDateReportIsRegenerated() throws Exception {
        Path root = Files.createTempDirectory("report-archiver-regenerated-test");
        Files.writeString(root.resolve("seen-projects.json"), """
                {
                  "projects": [
                    {
                      "repoUrl": "https://github.com/example/alpha",
                      "firstSeenDate": "2026-05-20",
                      "lastSeenDate": "2026-05-27",
                      "seenCount": 2
                    }
                  ]
                }
                """);
        Path report = root.resolve("2026-05-25_to_2026-05-29").resolve("2026-05-27.html");
        Files.createDirectories(report.getParent());
        Files.writeString(report, """
                <article data-repo-url="https://github.com/example/alpha">
                  <p class="description">Agent tooling.</p>
                </article>
                """);

        ReportArchiver.archive(root, LocalDate.parse("2026-05-27"), true);

        String html = Files.readString(report);
        assertContains(html, "此前已在 2026-05-20 日报中总结过，本次为第 2 次出现。");
        String seen = Files.readString(root.resolve("seen-projects.json"));
        assertContains(seen, "\"seenCount\": 2");
    }

    private static void doesNotIncrementSeenCountWhenRerunForSameDate() throws Exception {
        Path root = Files.createTempDirectory("report-archiver-rerun-test");
        Files.writeString(root.resolve("seen-projects.json"), """
                {
                  "projects": [
                    {
                      "repoUrl": "https://github.com/example/alpha",
                      "firstSeenDate": "2026-05-20",
                      "lastSeenDate": "2026-05-27",
                      "seenCount": 2
                    }
                  ]
                }
                """);
        Path report = root.resolve("2026-05-25_to_2026-05-29").resolve("2026-05-27.html");
        Files.createDirectories(report.getParent());
        Files.writeString(report, """
                <article data-repo-url="https://github.com/example/alpha">
                  <p class="description">Agent tooling. <span class="duplicate-notice">此前已在 2026-05-20 日报中总结过，本次为第 2 次出现。</span></p>
                </article>
                """);

        ReportArchiver.archive(root, LocalDate.parse("2026-05-27"), true);

        String seen = Files.readString(root.resolve("seen-projects.json"));
        assertContains(seen, "\"seenCount\": 2");
    }

    private static void archivesReportIntoWeekFolderAndUpdatesSeenProjects() throws Exception {
        Path root = Files.createTempDirectory("report-archiver-test");
        Path report = root.resolve("2026-05-25_to_2026-05-29").resolve("2026-05-27.html");
        Files.createDirectories(report.getParent());
        Files.writeString(report, """
                <html><body>
                <article data-repo-url="https://github.com/example/alpha">
                  <h2>Alpha</h2>
                  <p class="description">Agent tooling.</p>
                </article>
                </body></html>
                """);

        ReportArchiver.Result result = ReportArchiver.archive(root, LocalDate.parse("2026-05-27"), true);

        assertEquals(root.resolve("seen-projects.json"), result.seenProjectsPath(), "seen path");
        String seen = Files.readString(root.resolve("seen-projects.json"));
        assertContains(seen, "\"https://github.com/example/alpha\"");
        assertContains(seen, "\"firstSeenDate\": \"2026-05-27\"");
        assertContains(seen, "\"lastSeenDate\": \"2026-05-27\"");
        assertContains(seen, "\"seenCount\": 1");
    }

    private static void appendsDuplicateNoticeAndBuildsGitCommands() throws Exception {
        Path root = Files.createTempDirectory("report-archiver-duplicate-test");
        Files.writeString(root.resolve("seen-projects.json"), """
                {
                  "projects": [
                    {
                      "repoUrl": "https://github.com/example/alpha",
                      "firstSeenDate": "2026-05-20",
                      "lastSeenDate": "2026-05-20",
                      "seenCount": 1
                    }
                  ]
                }
                """);
        Path report = root.resolve("2026-05-25_to_2026-05-29").resolve("2026-05-27.html");
        Files.createDirectories(report.getParent());
        Files.writeString(report, """
                <article data-repo-url="https://github.com/example/alpha">
                  <p class="description">Agent tooling.</p>
                </article>
                """);

        ReportArchiver.Result result = ReportArchiver.archive(root, LocalDate.parse("2026-05-27"), true);

        String html = Files.readString(report);
        assertContains(html, "此前已在 2026-05-20 日报中总结过，本次为第 2 次出现。");
        String seen = Files.readString(root.resolve("seen-projects.json"));
        assertContains(seen, "\"lastSeenDate\": \"2026-05-27\"");
        assertContains(seen, "\"seenCount\": 2");
        assertEquals(List.of(
                List.of("git", "add", "2026-05-25_to_2026-05-29/2026-05-27.html", "seen-projects.json"),
                List.of("git", "commit", "--allow-empty", "-m", "添加 2026-05-27 AI Agent 日报"),
                List.of("git", "push")
        ), result.gitCommands(), "git commands");
    }

    private static void assertContains(String actual, String expected) {
        if (!actual.contains(expected)) {
            throw new AssertionError("Expected content to contain: " + expected + "\nActual:\n" + actual);
        }
    }

    private static void assertDoesNotContain(String actual, String unexpected) {
        if (actual.contains(unexpected)) {
            throw new AssertionError("Expected content not to contain: " + unexpected + "\nActual:\n" + actual);
        }
    }

    private static void assertEquals(Object expected, Object actual, String label) {
        if (!expected.equals(actual)) {
            throw new AssertionError(label + "\nExpected: " + expected + "\nActual: " + actual);
        }
    }
}
