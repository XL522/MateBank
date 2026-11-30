import { copyText } from "./clipboard.js";
import { getJoke } from "./demo/joke.js";
import { failOnce } from "./demo/scenario.js";
import { byId, status } from "./ui.js";

const categoryNames = { programming: "编程", misc: "杂项", pun: "双关语" };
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

  try {
    const joke = await getJoke({ category: term }, trigger, current?.id);
    if (request !== version) return;
    current = joke;
    if (!joke) {
      card.hidden = true;
      showRetry(term, trigger);
      status(feedback, "当前分类暂无符合条件的笑话");
      return;
    }

    byId("joke-category").textContent = categoryNames[joke.category];
    text.textContent = joke.lines.join("\n");
    card.hidden = false;
    status(feedback);
  } catch {
    if (request !== version) return;
    showRetry(term, trigger);
    status(feedback, current ? "加载失败，请重试。当前仍在展示上一条笑话。" : "加载失败，请重试", "error");
  } finally {
    if (request === version) next.disabled = false;
  }
}

function showRetry(term, trigger) {
  retry.onclick = () => load(term, trigger);
  retry.hidden = false;
}

category.addEventListener("change", () => load(category.value, "category"));
next.addEventListener("click", () => load(category.value, "next"));
byId("copy-joke").addEventListener("click", async () => {
  const displayed = current;
  if (!displayed) return;
  try {
    if (failOnce("error-copy")) throw new Error("本地演示复制失败");
    await copyText(displayed.lines.join("\n"));
    if (current === displayed) status(copyFeedback, "已复制");
  } catch {
    if (current === displayed) status(copyFeedback, "复制失败，请重试", "error");
  }
});

load(category.value, "initial");
