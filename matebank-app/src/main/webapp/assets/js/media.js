import { byId, node, status } from "./ui.js";
import { createGallery } from "./gallery.js";

export function mediaCard(item, library, downloadItem, {
  libraryUrl = "",
  showOriginal = false,
  downloadProgressMessage = "",
  creditPrefix = "",
} = {}) {
  const title = item.title || item.altText || (item.originalUrl ? "GIF 动图" : "图片素材");
  const card = node("article", { class: "media-card" });
  const source = node("a", {
    class: "media-link", href: item.sourceUrl, target: "_blank", rel: "noopener",
    "aria-label": `在 ${library} 查看 ${title}`,
  });
  source.append(node("img", { src: item.previewUrl, alt: item.altText || title }));

  const info = node("div", { class: "media-info" });
  const credit = node("p", { class: "muted" });
  if (item.photographerName) {
    credit.append(item.photographerUrl
      ? node("a", { href: item.photographerUrl, target: "_blank", rel: "noopener" }, item.photographerName)
      : item.photographerName, " · ");
  }
  if (creditPrefix) credit.append(creditPrefix);
  credit.append(libraryUrl
    ? node("a", { href: libraryUrl, target: "_blank", rel: "noopener" }, library)
    : library);
  const actions = node("div", { class: "actions" });
  const button = node("button", { type: "button", "aria-label": `下载 ${title}` }, "下载");
  const feedback = node("p", { class: "feedback", role: "status" });
  const original = item.originalUrl ? node("a", {
    href: item.originalUrl, target: "_blank", rel: "noopener", class: "action", hidden: "",
  }, "打开原始 GIF") : null;
  if (original && showOriginal) original.removeAttribute("hidden");

  button.addEventListener("click", async () => {
    if (button.disabled) return;
    button.disabled = true;
    if (downloadProgressMessage) status(feedback, downloadProgressMessage);
    try {
      const available = await downloadItem(item);
      if (original && !showOriginal) original.hidden = available !== false;
      if (available === false && original) {
        status(feedback, "直接下载受限，可打开原始 GIF 后保存。", "error");

      } else {
        status(feedback, "已发起下载");
      }
    } catch {
      status(feedback, "下载失败，请重试", "error");
    } finally {
      button.disabled = false;
    }
  });

  actions.append(button);
  if (original) actions.append(original);
  info.append(node("strong", {}, title), credit, actions, feedback);
  card.append(source, info);
  return card;
}

export function initMedia({ initialQuery, initialTitle, ...galleryOptions }) {
  const form = byId("search-form");
  const field = byId("keyword");
  const feedback = byId("search-feedback");
  const trending = byId("trending");
  const start = createGallery(galleryOptions);

  function clearValidation() {
    field.removeAttribute("aria-invalid");
    status(feedback);
  }

  field.addEventListener("input", clearValidation);
  form.addEventListener("submit", (event) => {
    event.preventDefault();
    const term = field.value.trim();
    if (!term) {
      field.setAttribute("aria-invalid", "true");
      status(feedback, "请输入关键词", "error");
      field.focus();
      return;
    }
    clearValidation();
    if (trending) trending.hidden = false;
    return start(term, `搜索结果 · ${term}`, "search");
  });
  trending?.addEventListener("click", () => {
    field.value = "";
    clearValidation();
    field.focus();
    trending.hidden = true;
    return start(initialQuery, initialTitle, "trending");
  });

  return start(initialQuery, initialTitle);
}
