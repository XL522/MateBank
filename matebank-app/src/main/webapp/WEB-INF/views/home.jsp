<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <%@ include file="shared/head.jspf" %>
  <title>MateBank</title>
</head>
<body data-page="home">
  <%@ include file="shared/nav.jspf" %>
  <main id="main" class="shell">
    <section class="intro home-intro">
      <h1>MateBank</h1>
      <p>素材与创作。找一张图片、一段动图，或者为今天做一个表情包。</p>
    </section>
    <div class="module-grid">
      <a class="module" href="${pageContext.request.contextPath}/photo"><span class="module-type">Unsplash</span><h2>图片素材库</h2><p>搜索图片，查看摄影师与作品来源。</p></a>
      <a class="module" href="${pageContext.request.contextPath}/gif"><span class="module-type">GIPHY</span><h2>GIF 动图库</h2><p>浏览热门动图，按关键词搜索并保存。</p></a>
      <a class="module" href="${pageContext.request.contextPath}/meme"><span class="module-type">Imgflip</span><h2>表情包制作</h2><p>挑选模板，添加文字并下载成品。</p></a>
      <a class="module" href="${pageContext.request.contextPath}/joke"><span class="module-type">JokeAPI</span><h2>趣味文案</h2><p>随机读一条英文笑话，喜欢就复制。</p></a>
    </div>
  </main>
</body>
</html>
