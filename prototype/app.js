(() => {
  "use strict";

  const page = document.body.dataset.page;
  const demo = new URLSearchParams(location.search).get("demo");
  const pageSize = 12;
  const failed = new Set();
  const byId = (id) => document.getElementById(id);
  const routes = [
    ["home", "index.html", "首页"],
    ["photo", "photo.html", "图片素材库"],
    ["gif", "gif.html", "GIF 动图库"],
    ["meme", "meme.html", "表情包制作"],
    ["joke", "joke.html", "趣味文案"],
  ];

  function node(tag, attributes = {}, label) {
    const element = document.createElement(tag);
    for (const [name, value] of Object.entries(attributes)) {
      element.setAttribute(name, value);
    }
    if (label !== undefined) element.textContent = label;
    return element;
  }

  function status(element, message = "", tone = "") {
    element.textContent = message;
    element.dataset.tone = tone;
  }

  function failOnce(mode, key = mode) {
    if (demo !== mode || failed.has(key)) return false;
    failed.add(key);
    return true;
  }

  const pause = () => new Promise((resolve) => setTimeout(resolve, 350));

  function download(url, filename) {
    const link = node("a", { href: url, download: filename, hidden: "" });
    document.body.append(link);
    link.click();
    link.remove();
  }

  function renderNavigation() {
    const nav = node("nav", { class: "nav shell", "aria-label": "主导航" });
    const links = node("div", { class: "nav-links" });
    for (const [id, href, label] of routes) {
      const link = node("a", { href }, label);
      if (id === page) link.setAttribute("aria-current", "page");
      links.append(link);
    }
    nav.append(node("a", { class: "brand", href: "index.html" }, "MateBank"), links);
    byId("site-header").append(nav);
  }

  function initGallery({ items, initialQuery, emptyText, firstTitle, card }) {
    const gallery = byId("gallery");
    const more = byId("load-more");
    const retry = byId("list-retry");
    const feedback = byId("list-status");
    let query = initialQuery;
    let version = 0;
    let shown = 0;
    let loading = false;

    async function load(offset, trigger) {
      const request = ++version;
      const term = query;
      loading = true;
      retry.hidden = true;
      more.disabled = true;
      more.textContent = offset ? "加载中…" : "加载更多";
      gallery.setAttribute("aria-busy", "true");
      status(feedback, offset ? "正在加载更多…" : "加载中…");
      await pause();
      if (request !== version) return;

      let mode = offset ? "error-more" : trigger === "search" ? "error-search" : "error";
      if (page === "gif" && mode === "error" && demo === "auth-error") mode = demo;
      const failure = failOnce(mode, mode);
      const matches = demo === "empty" ? [] : items.filter((item) => {
        return !term || item.search.includes(term.toLowerCase());
      });
      loading = false;
      gallery.setAttribute("aria-busy", "false");
      more.disabled = false;
      more.textContent = "加载更多";

      if (failure) {
        retry.hidden = false;
        more.hidden = true;
        status(feedback, offset ? "加载更多失败，已保留当前结果。" : "加载失败，请重试。", "error");
        retry.onclick = () => load(offset, trigger);
        return;
      }

      const batch = matches.slice(offset, offset + pageSize);
      gallery.append(...batch.map(card));
      shown = offset + batch.length;
      more.hidden = shown >= matches.length;
      status(feedback, shown ? `已显示 ${shown} 条` : emptyText);
    }

    function start(term, trigger) {
      query = term;
      shown = 0;
      gallery.replaceChildren();
      more.hidden = true;
      byId("list-title").textContent = firstTitle(term, trigger);
      load(0, trigger);
    }

    more.addEventListener("click", () => {
      if (!loading && !more.hidden) load(shown, "more");
    });
    start(initialQuery, "initial");
    return start;
  }

  function mediaCard(item, isGif) {
    const library = isGif ? "GIPHY" : "Unsplash";
    const article = node("article", { class: "media-card" });
    const source = node("a", {
      class: "media-link", href: item.url, target: "_blank", rel: "noopener",
      "aria-label": `在 ${library} 查看 ${item.title}`,
    });
    source.append(node("img", { src: item.src, alt: item.title }));

    const info = node("div", { class: "media-info" });
    const actions = node("div", { class: "actions" });
    const button = node("button", { type: "button", "aria-label": `下载 ${item.title}` }, "下载");
    const feedback = node("p", { class: "feedback", role: "status" });
    const original = isGif ? node("a", {
      href: item.original, target: "_blank", rel: "noopener", class: "action", hidden: "",
    }, "打开原始 GIF") : null;

    button.addEventListener("click", () => {
      if (isGif && (demo === "download-blocked" || failOnce("error-download", item.filename))) {
        original.hidden = false;
        status(feedback, "直接下载受限，可打开原始 GIF 后保存。", "error");
        return;
      }
      if (failOnce("error-download", item.filename)) {
        status(feedback, "下载失败，请重试", "error");
        return;
      }
      download(item.src, `matebank-${item.filename}`);
      if (original) original.hidden = true;
      status(feedback, "已发起下载");
    });

    actions.append(button);
    if (original) actions.append(original);
    info.append(node("strong", {}, item.title), node("p", { class: "muted" },
      isGif ? library : `${item.credit} · ${library}`), actions, feedback);
    article.append(source, info);
    return article;
  }

  function initMedia(isGif) {
    const form = byId("search-form");
    const field = byId("keyword");
    const validation = byId("search-feedback");
    const trending = byId("trending");
    const start = initGallery({
      items: isGif ? MateBankGifs : MateBankPhotos,
      initialQuery: isGif ? "" : "nature",
      emptyText: isGif ? "未找到相关动图" : "未找到相关图片",
      firstTitle: (term, trigger) => {
        if (trigger === "search") return `搜索结果 · ${term}`;
        return isGif ? "热门 GIF" : "默认主题 · nature";
      },
      card: (item) => mediaCard(item, isGif),
    });

    function clearValidation() {
      field.removeAttribute("aria-invalid");
      status(validation);
    }

    field.addEventListener("input", clearValidation);
    form.addEventListener("submit", (event) => {
      event.preventDefault();
      const term = field.value.trim();
      if (!term) {
        field.setAttribute("aria-invalid", "true");
        status(validation, "请输入关键词", "error");
        field.focus();
        return;
      }
      clearValidation();
      if (trending) trending.hidden = false;
      start(term, "search");
    });
    trending?.addEventListener("click", () => {
      field.value = "";
      clearValidation();
      trending.hidden = true;
      start("", "trending");
    });
  }

  function wrapText(context, text, width) {
    return text.split(/\r?\n/).flatMap((paragraph) => {
      const lines = [];
      let line = "";
      for (const word of paragraph.match(/\s+|\S+/gu) ?? []) {
        if (context.measureText(line + word).width <= width) {
          line += word;
          continue;
        }
        if (line.trim()) lines.push(line.trimEnd());
        line = "";
        for (const char of Array.from(word.trimStart())) {
          if (context.measureText(line + char).width > width && line) {
            lines.push(line);
            line = "";
          }
          line += char;
        }
      }
      return [...lines, line.trimEnd()];
    });
  }

  async function drawMeme(template, top, bottom) {
    const image = new Image();
    image.src = template.src;
    await image.decode();
    const canvas = document.createElement("canvas");
    const scale = 800 / Math.max(image.naturalWidth, image.naturalHeight);
    canvas.width = Math.round(image.naturalWidth * scale);
    canvas.height = Math.round(image.naturalHeight * scale);
    const context = canvas.getContext("2d");
    const { width, height } = canvas;
    context.drawImage(image, 0, 0, width, height);
    const inset = Math.min(width, height) * .05;
    const limit = width - inset * 2;
    const area = top && bottom ? height * .42 : height * .84;
    const fontSize = Math.floor(Math.min(width * .10, height * .18));

    function draw(text, atBottom) {
      if (!text) return;
      let size = fontSize;
      let lines;
      let step;
      do {
        context.font = `bold ${size}px "Microsoft YaHei", sans-serif`;
        lines = wrapText(context, text, limit);
        step = size * 1.18;
        size -= 1;
      } while (lines.length * step > area && size >= 8);

      context.textAlign = "center";
      context.textBaseline = "top";
      context.lineJoin = "round";
      context.strokeStyle = "#111";
      context.fillStyle = "#fff";
      context.lineWidth = Math.max(2, (size + 1) / 12);
      const start = atBottom ? height - inset - step * lines.length : inset;
      lines.forEach((line, index) => {
        const y = start + step * index;
        context.strokeText(line, width / 2, y, limit);
        context.fillText(line, width / 2, y, limit);
      });
    }

    draw(top, false);
    draw(bottom, true);
    return canvas.toDataURL("image/png");
  }

  function initMeme() {
    const form = byId("meme-form");
    const generate = byId("generate");
    const feedback = byId("meme-feedback");
    const downloadFeedback = byId("meme-download-status");
    const result = byId("meme-result");
    const output = byId("generated-image");
    let selected;
    let selectedButton;

    initGallery({
      items: MateBankTemplates,
      initialQuery: "",
      emptyText: "暂无可用模板",
      firstTitle: () => "热门模板",
      card: (item) => {
        const button = node("button", { class: "template", type: "button", "aria-pressed": "false" });
        button.append(node("img", { src: item.src, alt: "" }), node("span", {}, item.title));
        button.addEventListener("click", () => {
          selectedButton?.setAttribute("aria-pressed", "false");
          selected = item;
          selectedButton = button;
          button.setAttribute("aria-pressed", "true");
          byId("selection").textContent = `当前模板 · ${item.title}`;
          if (!generate.disabled) status(feedback);
        });
        return button;
      },
    });

    form.addEventListener("submit", async (event) => {
      event.preventDefault();
      if (generate.disabled) return;
      const template = selected;
      const top = byId("top-text").value.trim();
      const bottom = byId("bottom-text").value.trim();
      if (!template) {
        status(feedback, "请选择模板", "error");
        return;
      }
      if (!top && !bottom) {
        status(feedback, "请至少填写一处文字", "error");
        byId("top-text").focus();
        return;
      }
      generate.disabled = true;
      status(feedback, "生成中…");
      await pause();
      try {
        if (failOnce("error-generate") || (!result.hidden && failOnce("error-regenerate"))) {
          throw new Error("Simulated generation failure");
        }
        output.src = await drawMeme(template, top, bottom);
        result.hidden = false;
        status(downloadFeedback);
        status(feedback, "已生成");
      } catch {
        status(feedback, "生成失败，请重试", "error");
      } finally {
        generate.disabled = false;
      }
    });

    byId("meme-download").addEventListener("click", () => {
      if (failOnce("error-download")) {
        status(downloadFeedback, "下载失败，请重试", "error");
        return;
      }
      download(output.src, "matebank-meme.png");
      status(downloadFeedback, "已发起下载");
    });
  }

  const categoryNames = { Programming: "编程", Misc: "杂项", Pun: "双关语" };
  const excludedFlags = ["religious", "racist", "sexist", "explicit", "nsfw"];

  async function copyText(text) {
    if (navigator.clipboard?.writeText) {
      try {
        await navigator.clipboard.writeText(text);
        return;
      } catch {
        // Some browsers restrict the Clipboard API on local files.
      }
    }
    const focus = document.activeElement;
    const input = node("textarea", { readonly: "", style: "position:fixed;left:-9999px;top:0" });
    input.value = text;
    document.body.append(input);
    input.select();
    try {
      if (!document.execCommand("copy")) throw new Error("Clipboard unavailable");
    } finally {
      input.remove();
      focus?.focus();
    }
  }

  function initJoke() {
    const category = byId("category");
    const next = byId("next-joke");
    const retry = byId("joke-retry");
    const feedback = byId("joke-status");
    const copyFeedback = byId("copy-feedback");
    const card = byId("joke-card");
    const text = byId("joke-text");
    let current;
    let version = 0;

    async function load(term, trigger) {
      const request = ++version;
      next.disabled = true;
      retry.hidden = true;
      status(copyFeedback);
      status(feedback, "加载中…");
      await pause();
      if (request !== version) return;
      next.disabled = false;
      const mode = trigger === "category" ? "error-category" : trigger === "next" ? "error-next" : "error";
      if (failOnce(mode)) {
        retry.hidden = false;
        retry.onclick = () => load(term, trigger);
        status(feedback, current ? "加载失败，请重试。当前仍在展示上一条笑话。" : "加载失败，请重试", "error");
        return;
      }

      const jokes = demo === "empty" ? [] : MateBankJokes.filter((joke) => {
        return Object.hasOwn(categoryNames, joke.category) &&
          (term === "all" || term === joke.category) &&
          !excludedFlags.some((flag) => joke.flags.includes(flag));
      });
      if (!jokes.length) {
        current = undefined;
        card.hidden = true;
        retry.hidden = false;
        retry.onclick = () => load(term, trigger);
        status(feedback, "当前分类暂无符合条件的笑话");
        return;
      }

      const alternatives = jokes.filter((joke) => joke !== current);
      const pool = alternatives.length ? alternatives : jokes;
      current = pool[Math.floor(Math.random() * pool.length)];
      byId("joke-category").textContent = categoryNames[current.category];
      text.textContent = current.type === "twopart" ? `${current.setup}\n${current.delivery}` : current.joke;
      card.hidden = false;
      status(feedback);
    }

    category.addEventListener("change", () => load(category.value, "category"));
    next.addEventListener("click", () => load(category.value, "next"));
    byId("copy-joke").addEventListener("click", async () => {
      const displayed = current;
      try {
        if (failOnce("error-copy")) throw new Error("Simulated copy failure");
        await copyText(text.textContent);
        if (current === displayed) status(copyFeedback, "已复制");
      } catch {
        if (current === displayed) status(copyFeedback, "复制失败，请重试", "error");
      }
    });
    load(category.value, "initial");
  }

  renderNavigation();
  if (page === "photo" || page === "gif") initMedia(page === "gif");
  if (page === "meme") initMeme();
  if (page === "joke") initJoke();
})();
