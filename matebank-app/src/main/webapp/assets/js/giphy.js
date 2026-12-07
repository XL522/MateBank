import { saveFile } from "./ui.js";

const API_ROOT = "https://api.giphy.com/v1/gifs";
const BATCH_SIZE = 12;
const MAX_TRENDING_OFFSET = 499;
const MAX_SEARCH_OFFSET = 4_999;
const REQUEST_TIMEOUT_MS = 10_000;
const DOWNLOAD_TIMEOUT_MS = 20_000;

let configPromise = null;
let listController = null;

export class GiphyError extends Error {
  constructor(code, userMessage) {
    super(userMessage);
    this.name = "GiphyError";
    this.code = code;
    this.userMessage = userMessage;
  }
}

function contextPath() {
  const value = document.body?.dataset?.contextPath || "";
  return value === "/" ? "" : value.replace(/\/+$/, "");
}

function safeHttpsUrl(value) {
  return typeof value === "string" && value.startsWith("https://") ? value : "";
}

async function timedFetch(url, {
  timeoutMs,
  signal,
  networkMessage,
  timeoutMessage,
  ...options
}) {
  const controller = new AbortController();
  let timedOut = false;
  const forwardAbort = () => controller.abort();
  signal?.addEventListener("abort", forwardAbort, { once: true });
  const timer = setTimeout(() => {
    timedOut = true;
    controller.abort();
  }, timeoutMs);

  try {
    return await fetch(url, { ...options, signal: controller.signal });
  } catch (error) {
    if (timedOut) throw new GiphyError("UPSTREAM_TIMEOUT", timeoutMessage);
    if (signal?.aborted || error?.name === "AbortError") throw error;
    throw new GiphyError("NETWORK_ERROR", networkMessage);
  } finally {
    clearTimeout(timer);
    signal?.removeEventListener("abort", forwardAbort);
  }
}

function errorForStatus(status) {
  if (status === 401 || status === 403) {
    return new GiphyError("UPSTREAM_AUTH", "GIPHY 认证失败，请检查 API Key 是否有效。");
  }
  if (status === 429) {
    return new GiphyError("UPSTREAM_RATE_LIMIT", "GIPHY 请求过于频繁，请稍后重试。");
  }
  return new GiphyError("UPSTREAM_ERROR", "GIPHY 服务暂时不可用，请稍后重试。");
}

async function parseJson(response) {
  try {
    return await response.json();
  } catch (error) {
    if (error?.name === "AbortError") throw error;
    throw new GiphyError("UPSTREAM_ERROR", "GIPHY 返回了无法解析的数据，请稍后重试。");
  }
}

async function readConfig() {
  let response;
  try {
    response = await timedFetch(`${contextPath()}/api/gifs/config`, {
      timeoutMs: 5_000,
      networkMessage: "无法读取 GIPHY 配置，请确认应用已启动。",
      timeoutMessage: "读取 GIPHY 配置超时，请刷新页面重试。",
      headers: { Accept: "application/json" },
      cache: "no-store",
    });
  } catch (error) {
    if (error instanceof GiphyError && error.code === "UPSTREAM_TIMEOUT") {
      throw new GiphyError("CONFIG_UNAVAILABLE", error.userMessage);
    }
    if (error instanceof GiphyError) throw error;
    throw new GiphyError("CONFIG_UNAVAILABLE", "无法读取 GIPHY 配置，请刷新页面重试。");
  }

  if (!response.ok) {
    throw new GiphyError("CONFIG_UNAVAILABLE", "读取 GIPHY 配置失败，请确认应用已重新部署。");
  }

  let payload;
  try {
    payload = await parseJson(response);
  } catch {
    throw new GiphyError("CONFIG_UNAVAILABLE", "读取 GIPHY 配置失败，请刷新页面重试。");
  }
  const data = payload?.data;
  const apiKey = typeof data?.apiKey === "string" ? data.apiKey.trim() : "";
  if (data?.configured !== true || !apiKey) {
    throw new GiphyError(
      "MODULE_UNAVAILABLE",
      "GIPHY 模块未配置，请设置 GIPHY_API_KEY 后重启 Tomcat。",
    );
  }
  return apiKey;
}

function getApiKey() {
  if (!configPromise) {
    const pending = readConfig();
    configPromise = pending.catch((error) => {
      configPromise = null;
      throw error;
    });
  }
  return configPromise;
}

export function buildGiphyUrl({ apiKey, q, offset }) {
  const term = typeof q === "string" ? q.trim() : "";
  const params = new URLSearchParams({
    api_key: apiKey,
    limit: String(BATCH_SIZE),
    offset: String(offset),
  });
  if (term) params.set("q", term);
  return `${API_ROOT}/${term ? "search" : "trending"}?${params.toString()}`;
}

export function mapGif(raw) {
  const id = typeof raw?.id === "string" ? raw.id.trim() : "";
  const images = raw?.images || {};
  const previewUrl = safeHttpsUrl(
    images.fixed_width?.url
      || images.downsized_medium?.url
      || images.original?.url,
  );
  if (!id || !previewUrl) return null;

  const title = typeof raw.title === "string" ? raw.title.trim() : "";
  const originalUrl = safeHttpsUrl(images.original?.url) || previewUrl;
  const sourceUrl = safeHttpsUrl(raw.url) || `https://giphy.com/gifs/${encodeURIComponent(id)}`;

  return {
    id,
    title,
    sourceUrl,
    previewUrl,
    originalUrl,
    altText: title || "GIPHY 动图",
    filename: `${id}.gif`,
  };
}

export function nextOffsetFor(pagination, offset, rawCount, maxOffset = Infinity) {
  const count = Number(pagination?.count);
  const total = Number(pagination?.total_count);
  const batch = Number.isFinite(count) && count >= 0 ? count : rawCount;

  if (!rawCount || batch <= 0) return null;
  if (Number.isFinite(total) && offset + batch >= total) return null;
  if (batch < BATCH_SIZE) return null;
  const nextOffset = offset + batch;
  return nextOffset > maxOffset ? null : nextOffset;
}

export async function getGifs({ q = "", offset = 0 } = {}) {
  const page = Number(offset);
  const term = typeof q === "string" ? q.trim() : "";
  if (!Number.isInteger(page) || page < 0) {
    throw new GiphyError("INVALID_INPUT", "分页参数无效。");
  }

  const apiKey = await getApiKey();

  listController?.abort();
  const controller = new AbortController();
  listController = controller;

  const response = await timedFetch(buildGiphyUrl({ apiKey, q: term, offset: page }), {
    timeoutMs: REQUEST_TIMEOUT_MS,
    signal: controller.signal,
    networkMessage: "网络连接失败，请检查网络后重试。",
    timeoutMessage: "GIPHY 请求超时，请重试。",
    headers: { Accept: "application/json" },
    cache: "no-store",
  });

  if (!response.ok) throw errorForStatus(response.status);

  const payload = await parseJson(response);
  const metaStatus = Number(payload?.meta?.status);
  if (Number.isFinite(metaStatus) && metaStatus !== 200) throw errorForStatus(metaStatus);
  if (!Array.isArray(payload?.data)) {
    throw new GiphyError("UPSTREAM_ERROR", "GIPHY 返回了非预期的数据，请稍后重试。");
  }

  const items = payload.data.map(mapGif).filter(Boolean);
  const maxOffset = term ? MAX_SEARCH_OFFSET : MAX_TRENDING_OFFSET;
  const nextOffset = nextOffsetFor(payload.pagination, page, payload.data.length, maxOffset);
  return {
    items,
    hasMore: nextOffset != null,
    nextOffset,
  };
}

function filenameFor(item, contentType) {
  const id = typeof item?.id === "string"
    ? item.id.replace(/[^A-Za-z0-9_-]/g, "").slice(0, 80)
    : "";
  const extension = contentType.includes("gif")
    ? "gif"
    : contentType.includes("webp")
      ? "webp"
      : contentType.includes("png")
        ? "png"
        : contentType.includes("jpeg")
          ? "jpg"
          : "gif";
  return `${id || "giphy"}.${extension}`;
}

export async function downloadGif(item) {
  const url = safeHttpsUrl(item?.originalUrl);
  if (!url) return false;

  let response;
  try {
    response = await timedFetch(url, {
      timeoutMs: DOWNLOAD_TIMEOUT_MS,
      networkMessage: "GIF 文件获取失败。",
      timeoutMessage: "GIF 文件获取超时。",
      mode: "cors",
      cache: "no-store",
    });
  } catch {
    return false;
  }

  if (!response.ok) return false;
  const contentType = (response.headers.get("content-type") || "").toLowerCase();
  if (!contentType.startsWith("image/")) return false;

  let blob;
  try {
    blob = await response.blob();
  } catch {
    return false;
  }
  if (!blob.size) return false;

  const objectUrl = URL.createObjectURL(blob);
  try {
    saveFile(objectUrl, filenameFor(item, contentType));
  } finally {
    setTimeout(() => URL.revokeObjectURL(objectUrl), 10_000);
  }
  return true;
}
