import { byId, status } from "./ui.js";

export function createGallery({ firstPage, getBatch, renderCard, emptyText, getErrorMessage }) {
  const gallery = byId("gallery");
  const more = byId("load-more");
  const retry = byId("list-retry");
  const feedback = byId("list-status");
  let query;
  let next;
  let shown = 0;
  let loading = false;
  let version = 0;

  async function load(page, trigger) {
    const request = ++version;
    const append = trigger === "more";
    loading = true;
    retry.hidden = true;
    more.disabled = true;
    more.textContent = append ? "加载中…" : "加载更多";
    gallery.setAttribute("aria-busy", "true");
    status(feedback, append ? "正在加载更多…" : "加载中…");

    try {
      const batch = await getBatch(query, page, trigger);
      if (request !== version) return;
      const cards = batch.items.map(renderCard);
      gallery.append(...cards);
      shown += cards.length;
      next = batch.next;
      more.hidden = next == null;
      status(feedback, shown ? `已显示 ${shown} 条` : emptyText);
    } catch (error) {
      if (request !== version) return;
      more.hidden = true;
      retry.onclick = () => load(page, trigger);
      retry.hidden = false;
      const fallback = append ? "加载更多失败，已保留当前结果。" : "加载失败，请重试。";
      const message = getErrorMessage?.(error, append)
        || (error?.userMessage
          ? `${error.userMessage}${append ? " 已保留当前结果。" : ""}`
          : fallback);
      status(feedback, message, "error");
    } finally {
      if (request === version) {
        loading = false;
        more.disabled = false;
        more.textContent = "加载更多";
        gallery.setAttribute("aria-busy", "false");
      }
    }
  }

  function start(term, title, trigger = "initial") {
    query = term;
    shown = 0;
    next = null;
    gallery.replaceChildren();
    more.hidden = true;
    byId("list-title").textContent = title;
    return load(firstPage, trigger);
  }

  more.addEventListener("click", () => {
    if (!loading && !more.hidden && next != null) return load(next, "more");
  });
  return start;
}
