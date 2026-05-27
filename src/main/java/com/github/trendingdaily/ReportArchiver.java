package com.github.trendingdaily;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ReportArchiver {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final Pattern ARTICLE_PATTERN = Pattern.compile(
            "(?s)<article\\b(?=[^>]*\\bdata-repo-url=\"([^\"]+)\")[^>]*>.*?</article>");
    private static final Pattern DESCRIPTION_PATTERN = Pattern.compile("(?s)(<p\\b[^>]*\\bclass=\"description\"[^>]*>)(.*?)(</p>)");
    private static final Pattern PROJECT_PATTERN = Pattern.compile(
            "(?s)\\{\\s*\"repoUrl\"\\s*:\\s*\"([^\"]+)\"\\s*,\\s*\"firstSeenDate\"\\s*:\\s*\"([^\"]+)\"\\s*,\\s*\"lastSeenDate\"\\s*:\\s*\"([^\"]+)\"\\s*,\\s*\"seenCount\"\\s*:\\s*(\\d+)\\s*\\}");

    private ReportArchiver() {
    }

    public static void main(String[] args) throws Exception {
        Config config = Config.from(args);
        Result result = archive(config.repoRoot(), config.date(), config.dryRun());
        System.out.println("Report: " + result.reportPath());
        System.out.println("Seen projects: " + result.seenProjectsPath());
        if (config.dryRun()) {
            System.out.println("Dry run: git commit and push skipped.");
        }
    }

    public static Result archive(Path repoRoot, LocalDate date, boolean dryRun) throws IOException, InterruptedException {
        Path normalizedRoot = repoRoot.toAbsolutePath().normalize();
        String weekFolder = weekFolderName(date);
        Path reportPath = normalizedRoot.resolve(weekFolder).resolve(DATE.format(date) + ".html");
        if (!Files.exists(reportPath)) {
            throw new IOException("Report file does not exist: " + reportPath);
        }

        Path seenProjectsPath = normalizedRoot.resolve("seen-projects.json");
        Map<String, SeenProject> seenProjects = readSeenProjects(seenProjectsPath);
        String html = Files.readString(reportPath);
        String updatedHtml = updateHtmlAndSeenProjects(html, date, seenProjects);
        if (!updatedHtml.equals(html)) {
            Files.writeString(reportPath, updatedHtml);
        }
        Files.writeString(seenProjectsPath, toJson(seenProjects));

        List<List<String>> gitCommands = List.of(
                List.of("git", "add", weekFolder + "/" + DATE.format(date) + ".html", "seen-projects.json"),
                List.of("git", "commit", "--allow-empty", "-m", "添加 " + DATE.format(date) + " AI Agent 日报"),
                List.of("git", "push")
        );
        if (!dryRun) {
            for (List<String> command : gitCommands) {
                run(normalizedRoot, command);
            }
        }

        return new Result(reportPath, seenProjectsPath, gitCommands);
    }

    public static String weekFolderName(LocalDate date) {
        LocalDate monday = date.with(DayOfWeek.MONDAY);
        LocalDate friday = date.with(DayOfWeek.FRIDAY);
        return DATE.format(monday) + "_to_" + DATE.format(friday);
    }

    private static String updateHtmlAndSeenProjects(String html, LocalDate date, Map<String, SeenProject> seenProjects) {
        Matcher matcher = ARTICLE_PATTERN.matcher(html);
        StringBuffer output = new StringBuffer();
        while (matcher.find()) {
            String repoUrl = normalizeRepoUrl(matcher.group(1));
            SeenProject existing = seenProjects.get(repoUrl);
            String article = matcher.group(0);
            String dateText = DATE.format(date);
            boolean alreadyRecordedToday = existing != null && existing.lastSeenDate().equals(dateText);
            int nextCount = nextSeenCount(existing, alreadyRecordedToday);
            if (existing != null && !existing.firstSeenDate().equals(dateText) && !article.contains("此前已在 ")) {
                String notice = "此前已在 " + existing.firstSeenDate() + " 日报中总结过，本次为第 " + nextCount + " 次出现。";
                article = appendDuplicateNotice(article, notice);
            }
            SeenProject updated = existing == null
                    ? new SeenProject(repoUrl, dateText, dateText, 1)
                    : new SeenProject(repoUrl, existing.firstSeenDate(), dateText, nextCount);
            seenProjects.put(repoUrl, updated);
            matcher.appendReplacement(output, Matcher.quoteReplacement(article));
        }
        matcher.appendTail(output);
        return output.toString();
    }

    private static int nextSeenCount(SeenProject existing, boolean alreadyRecordedToday) {
        if (existing == null) {
            return 1;
        }
        if (alreadyRecordedToday) {
            return existing.seenCount();
        }
        return existing.seenCount() + 1;
    }

    private static String appendDuplicateNotice(String article, String notice) {
        Matcher description = DESCRIPTION_PATTERN.matcher(article);
        if (description.find()) {
            String replacement = description.group(1)
                    + description.group(2).stripTrailing()
                    + " <span class=\"duplicate-notice\">" + notice + "</span>"
                    + description.group(3);
            return description.replaceFirst(Matcher.quoteReplacement(replacement));
        }
        return article.replaceFirst("(?s)</article>\\s*$",
                "<p class=\"duplicate-notice\">" + Matcher.quoteReplacement(notice) + "</p></article>");
    }

    private static Map<String, SeenProject> readSeenProjects(Path path) throws IOException {
        Map<String, SeenProject> projects = new LinkedHashMap<>();
        if (!Files.exists(path)) {
            return projects;
        }
        Matcher matcher = PROJECT_PATTERN.matcher(Files.readString(path));
        while (matcher.find()) {
            SeenProject project = new SeenProject(
                    normalizeRepoUrl(unescapeJson(matcher.group(1))),
                    matcher.group(2),
                    matcher.group(3),
                    Integer.parseInt(matcher.group(4)));
            projects.put(project.repoUrl(), project);
        }
        return projects;
    }

    private static String toJson(Map<String, SeenProject> projects) {
        StringBuilder json = new StringBuilder();
        json.append("{\n  \"projects\": [\n");
        int index = 0;
        for (SeenProject project : projects.values()) {
            if (index++ > 0) {
                json.append(",\n");
            }
            json.append("    {\n")
                    .append("      \"repoUrl\": \"").append(escapeJson(project.repoUrl())).append("\",\n")
                    .append("      \"firstSeenDate\": \"").append(project.firstSeenDate()).append("\",\n")
                    .append("      \"lastSeenDate\": \"").append(project.lastSeenDate()).append("\",\n")
                    .append("      \"seenCount\": ").append(project.seenCount()).append("\n")
                    .append("    }");
        }
        json.append("\n  ]\n}\n");
        return json.toString();
    }

    private static void run(Path cwd, List<String> command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command)
                .directory(cwd.toFile())
                .inheritIO()
                .start();
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new IOException("Command failed with exit code " + exitCode + ": " + String.join(" ", command));
        }
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String unescapeJson(String value) {
        return value.replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private static String normalizeRepoUrl(String repoUrl) {
        String normalized = repoUrl.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (normalized.endsWith(".git")) {
            normalized = normalized.substring(0, normalized.length() - 4);
        }
        return normalized;
    }

    public record Result(Path reportPath, Path seenProjectsPath, List<List<String>> gitCommands) {
    }

    private record SeenProject(String repoUrl, String firstSeenDate, String lastSeenDate, int seenCount) {
    }

    private record Config(Path repoRoot, LocalDate date, boolean dryRun) {
        private static Config from(String[] args) {
            Path repoRoot = Path.of(".");
            LocalDate date = LocalDate.now();
            boolean dryRun = false;
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--repo-root" -> repoRoot = Path.of(requireValue(args, ++i, "--repo-root"));
                    case "--date" -> date = LocalDate.parse(requireValue(args, ++i, "--date"));
                    case "--dry-run" -> dryRun = true;
                    default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
                }
            }
            return new Config(repoRoot, date, dryRun);
        }

        private static String requireValue(String[] args, int index, String option) {
            if (index >= args.length) {
                throw new IllegalArgumentException("Missing value for " + option);
            }
            return args[index];
        }
    }
}
