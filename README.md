# GitHub AI Trending Daily

这个仓库用于保存工作日自动生成的 GitHub AI Agent / AI 编程项目日报。

## 目录规则

每个工作日报告按周归档，周目录使用当前日期所在周的周一到周五命名：

```text
YYYY-MM-DD_to_YYYY-MM-DD/YYYY-MM-DD.html
```

示例：

```text
2026-05-25_to_2026-05-29/2026-05-27.html
```

## HTML 结构要求

归档器依赖每个项目条目的稳定标记更新 `seen-projects.json` 和重复提醒。每个项目必须放在 `article` 中，并提供 `data-repo-url`：

```html
<article data-repo-url="https://github.com/owner/repo">
  <h2>项目名称</h2>
  <p class="description">项目描述。</p>
</article>
```

如果某个仓库以前已经出现过，归档器会在描述后追加：

```text
此前已在 YYYY-MM-DD 日报中总结过，本次为第 N 次出现。
```

## 归档器

归档器会完成这些工作：

- 读取当天 HTML 报告。
- 更新仓库根目录的 `seen-projects.json`。
- 为重复项目补充提醒。
- 执行 `git add`、`git commit --allow-empty` 和 `git push` 到当前分支。

Maven 可用时执行：

```bash
mvn -q compile exec:java -Dexec.args="--date YYYY-MM-DD"
```

没有 Maven 时可直接使用 Java：

```bash
mkdir -p /tmp/github-ai-trending-daily-classes
javac -d /tmp/github-ai-trending-daily-classes src/main/java/com/github/trendingdaily/ReportArchiver.java
java -cp /tmp/github-ai-trending-daily-classes com.github.trendingdaily.ReportArchiver --date YYYY-MM-DD
```

本地验证核心逻辑：

```bash
javac -d /tmp/report-archiver-test-classes src/main/java/com/github/trendingdaily/ReportArchiver.java src/test/java/com/github/trendingdaily/ReportArchiverTest.java
java -cp /tmp/report-archiver-test-classes com.github.trendingdaily.ReportArchiverTest
```
