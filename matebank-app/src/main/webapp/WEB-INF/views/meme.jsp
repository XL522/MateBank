<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <%@ include file="shared/head.jspf" %>
  <title>表情包制作 · MateBank</title>
  <script type="module" src="${pageContext.request.contextPath}/assets/js/meme.js"></script>
</head>
<body data-page="meme" data-context-path="${pageContext.request.contextPath}">
  <%@ include file="shared/nav.jspf" %>
  <main id="main" class="shell">
    <section class="intro">
      <h1>表情包制作</h1>
      <p class="source">本地演示 · 模板来源 Imgflip</p>
    </section>
    <div class="studio">
      <section aria-labelledby="list-title">
        <h2 id="list-title">热门模板</h2>
        <p id="list-status" class="feedback" role="status"></p>
        <button type="button" id="list-retry" hidden>重试</button>
        <div id="gallery" class="template-grid"></div>
        <div class="more"><button type="button" id="load-more" hidden>加载更多</button></div>
      </section>
      <section class="panel editor" aria-labelledby="editor-title">
        <h2 id="editor-title">编辑表情包</h2>
        <p id="selection" class="muted" role="status">尚未选择模板</p>
        <form id="meme-form" novalidate>
          <div class="field"><label for="top-text">顶部文字</label><textarea id="top-text" rows="2" maxlength="120"></textarea></div>
          <div class="field"><label for="bottom-text">底部文字</label><textarea id="bottom-text" rows="2" maxlength="120"></textarea></div>
          <p id="meme-hint" class="muted">至少填写一处。接入正式生成服务后，成品可能公开访问，请勿填写敏感信息。</p>
          <button id="generate" type="submit" class="primary" aria-describedby="meme-hint">生成表情包</button>
        </form>
        <p id="meme-feedback" class="feedback" role="status"></p>
        <section id="meme-result" class="result" hidden aria-labelledby="result-title">
          <h3 id="result-title">生成结果</h3>
          <img id="generated-image" alt="生成的表情包">
          <button id="meme-download" type="button">下载</button>
          <p id="meme-download-status" class="feedback" role="status"></p>
        </section>
      </section>
    </div>
  </main>
</body>
</html>
