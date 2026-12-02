import { initMedia, mediaCard } from "./media.js";
import { saveFile } from "./ui.js";

const api = `${document.body.dataset.contextPath}/api/photos`;
const messages = {
  MODULE_UNAVAILABLE: "图片模块暂不可用，请检查 API 配置",
  UPSTREAM_RATE_LIMIT: "图片服务请求过多，请稍后重试。",
  UPSTREAM_TIMEOUT: "图片服务响应超时，请重试。",
  UPSTREAM_ERROR: "图片服务暂时无法返回结果，请重试。",
};
const extensions = new Map([
  ["image/jpeg", "jpg"],
  ["image/png", "png"],
  ["image/webp", "webp"],
  ["image/gif", "gif"],
  ["image/avif", "avif"],
]);
const pendingDownloads = new Map();

function attributedUrl(value) {
  const url = new URL(value);
  url.searchParams.set("utm_source", "matebank");
  url.searchParams.set("utm_medium", "referral");
  return url.href;
}

function downloadPhoto({ id }) {
  if (!pendingDownloads.has(id)) {
    pendingDownloads.set(id, savePhoto(id).finally(() => pendingDownloads.delete(id)));
  }
  return pendingDownloads.get(id);
}

async function savePhoto(id) {
  const response = await fetch(`${api}/${encodeURIComponent(id)}/download`, { method: "POST" });
  if (!response.ok) throw new Error("图片下载失败");
  const blob = await response.blob();
  const extension = extensions.get(blob.type.split(";", 1)[0]);
  if (!extension || !blob.size) throw new Error("图片下载失败");

  const url = URL.createObjectURL(blob);
  try {
    saveFile(url, `matebank-${id}.${extension}`);
  } finally {
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
}

initMedia({
  initialQuery: "nature",
  initialTitle: "默认主题 · nature",
  firstPage: 1,
  emptyText: "未找到相关图片",
  async getBatch(q, page) {
    const params = new URLSearchParams({ q, page });
    const response = await fetch(`${api}?${params}`, { headers: { Accept: "application/json" } });
    const payload = await response.json();
    if (!response.ok) throw new Error(payload.error?.code);
    const { items, hasMore, nextPage } = payload.data;
    return { items, next: hasMore ? nextPage : null };
  },
  getErrorMessage(error, append) {
    const message = Object.hasOwn(messages, error.message) ? messages[error.message] : "";
    return message && append ? `${message}已保留当前结果。` : message;
  },
  renderCard(item) {
    return mediaCard({
      ...item,
      sourceUrl: attributedUrl(item.sourceUrl),
      photographerUrl: attributedUrl(item.photographerUrl),
    }, "Unsplash", downloadPhoto, {
      libraryUrl: attributedUrl("https://unsplash.com/"),
      downloadProgressMessage: "正在下载",
    });
  },
});
