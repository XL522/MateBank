<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <%@ include file="shared/head.jspf" %>
  <title>趣味文案 · MateBank</title>
  <script type="module" src="${pageContext.request.contextPath}/assets/js/joke.js"></script>
</head>
<body data-page="joke" data-context-path="${pageContext.request.contextPath}">
  <%@ include file="shared/nav.jspf" %>
  <main id="main" class="shell">
    <section class="intro">
      <h1>趣味文案</h1>
      <p class="source">本地演示 · JokeAPI 分类示例 · 英文原文</p>
    </section>
    <section class="panel joke-panel" aria-label="英文笑话">
      <div class="toolbar">
        <div class="field">
          <label for="category">分类</label>
          <select id="category">
            <option value="all">全部</option>
            <option value="programming">编程</option>
            <option value="misc">杂项</option>
            <option value="pun">双关语</option>
          </select>
        </div>
        <button id="next-joke" type="button" class="primary">换一条</button>
      </div>
      <p id="joke-status" class="feedback" role="status"></p>
      <button id="joke-retry" type="button" hidden>重试</button>
      <article id="joke-card" class="joke-card" hidden>
        <p id="joke-category" class="muted"></p>
        <p id="joke-text" lang="en"></p>
        <button id="copy-joke" type="button">复制全文</button>
        <p id="copy-feedback" class="feedback" role="status"></p>
      </article>
    </section>
  </main>
</body>
</html>
