<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <%@ include file="shared/head.jspf" %>
  <title>GIF 动图库 · MateBank</title>
  <script type="module" src="${pageContext.request.contextPath}/assets/js/gif.js"></script>
</head>
<body data-page="gif" data-context-path="${pageContext.request.contextPath}">
  <%@ include file="shared/nav.jspf" %>
  <main id="main" class="shell">
    <section class="intro">
      <h1>GIF 动图库</h1>
      <p class="source">实时数据 · Powered by <a href="https://giphy.com/" target="_blank" rel="noopener">GIPHY</a></p>
    </section>
    <form id="search-form" class="toolbar" novalidate>
      <div class="field">
        <label for="keyword">GIF 关键词</label>
        <input id="keyword" type="search" placeholder="例如 cat、dance、猫" aria-describedby="search-feedback">
      </div>
      <button class="primary" type="submit">搜索</button>
      <button type="button" id="trending" hidden>返回热门</button>
    </form>
    <p id="search-feedback" class="feedback" role="status"></p>
    <section class="section" aria-labelledby="list-title">
      <h2 id="list-title"></h2>
      <p id="list-status" class="feedback" role="status"></p>
      <button type="button" id="list-retry" hidden>重试</button>
      <div id="gallery" class="media-grid"></div>
      <div class="more"><button type="button" id="load-more" hidden>加载更多</button></div>
    </section>
  </main>
</body>
</html>
