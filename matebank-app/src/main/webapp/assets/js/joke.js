import { copyText } from "./clipboard.js";
import { byId, status } from "./ui.js";

const categoryNames = {
  programming: "编程",
  misc: "杂项",
  pun: "双关语"
};
const category = byId("category");
const next = byId("next-joke");
const retry = byId("joke-retry");
const feedback = byId("joke-status");
const copyFeedback = byId("copy-feedback");
const card = byId("joke-card");
const text = byId("joke-text");
const contextPath = document.body.dataset.contextPath || "";
let current = null;
let version = 0;

async function load(term, trigger) {
  const request = ++version;
  next.disabled = true;
  retry.hidden = true;
  status(copyFeedback);
  status(feedback, "加载中…");

  try {
    const response = await fetch(
      `${contextPath}/api/jokes/random?category=${encodeURIComponent(term)}`,
      { headers: { Accept: "application/json" }, cache: "no-store" }
    );
    const result = await response.json();

    if (request !== version) return;
    if (!response.ok) {
      throw new Error(result?.error?.message || "笑话加载失败");
    }
    if (!Object.prototype.hasOwnProperty.call(result, "data")) {
      throw new Error("接口返回格式不正确");
    }

    if (!result.data) {
      current = null;
      card.hidden = true;
      showRetry(term);
      status(feedback, "当前分类暂无符合条件的笑话");
      return;
    }

    const joke = result.data;
    if (!Array.isArray(joke.lines) || joke.lines.length < 1 ||
        !["single", "twopart"].includes(joke.type) ||
        (joke.type === "single" && joke.lines.length !== 1) ||
        (joke.type === "twopart" && joke.lines.length !== 2)) {
      throw new Error("笑话数据格式不正确");
    }

    current = joke;
    byId("joke-category").textContent = categoryNames[joke.category] || "笑话";
    text.textContent = joke.lines.join("\n");
    card.hidden = false;
    status(feedback);
  } catch {
    if (request !== version) return;
    showRetry(term);
    status(
      feedback,
      current
        ? "加载失败，请重试。当前仍在展示上一条笑话。"
        : "加载失败，请重试",
      "error"
    );
  } finally {
    if (request === version) {
      next.disabled = false;
    }
  }
}

function showRetry(term) {
  retry.onclick = () => load(term, "retry");
  retry.hidden = false;
}

category.addEventListener("change", () => load(category.value, "category"));
next.addEventListener("click", () => load(category.value, "next"));

byId("copy-joke").addEventListener("click", async () => {
  const displayed = current;
  if (!displayed) return;
  try {
    await copyText(displayed.lines.join("\n"));
    if (current === displayed) status(copyFeedback, "已复制");
  } catch {
    if (current === displayed) status(copyFeedback, "复制失败，请重试", "error");
  }
});

load(category.value, "initial");
