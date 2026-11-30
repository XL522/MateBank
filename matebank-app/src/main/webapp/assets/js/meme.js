import { downloadMeme, generateMeme, getTemplates } from "./demo/meme.js";
import { batchSize, waitForList } from "./demo/scenario.js";
import { createGallery } from "./gallery.js";
import { byId, node, status } from "./ui.js";

const form = byId("meme-form");
const generate = byId("generate");
const feedback = byId("meme-feedback");
const downloadButton = byId("meme-download");
const downloadFeedback = byId("meme-download-status");
const result = byId("meme-result");
const output = byId("generated-image");
const top = byId("top-text");
const bottom = byId("bottom-text");
let templates;
let selected;
let selectedButton;
let currentResult;

const start = createGallery({
  firstPage: 0,
  emptyText: "暂无可用模板",
  async getBatch(_query, offset, trigger) {
    if (trigger === "more") await waitForList(trigger);
    else templates = (await getTemplates(trigger)).items;

    const items = templates.slice(offset, offset + batchSize);
    const next = offset + items.length;
    return { items, next: next < templates.length ? next : null };
  },
  renderCard(item) {
    const button = node("button", { class: "template", type: "button", "aria-pressed": "false" });
    button.append(node("img", { src: item.previewUrl, alt: "" }), node("span", {}, item.name));
    button.addEventListener("click", () => {
      selectedButton?.setAttribute("aria-pressed", "false");
      selected = item;
      selectedButton = button;
      button.setAttribute("aria-pressed", "true");
      status(byId("selection"), `当前模板 · ${item.name}`);
      if (!generate.disabled) status(feedback);
    });
    return button;
  },
});

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (generate.disabled) return;

  const topText = top.value.trim();
  const bottomText = bottom.value.trim();
  if (!selected) {
    status(feedback, "请选择模板", "error");
    return;
  }
  if (!topText && !bottomText) {
    status(feedback, "请至少填写一处文字", "error");
    top.focus();
    return;
  }

  const input = { templateId: selected.id, topText, bottomText };
  generate.disabled = true;
  status(feedback, "生成中…");

  try {
    const generated = await generateMeme(input, Boolean(currentResult));
    currentResult = generated;
    output.src = generated.imageUrl;
    result.hidden = false;
    status(downloadFeedback);
    status(feedback, "已生成");
  } catch {
    status(feedback, "生成失败，请重试", "error");
  } finally {
    generate.disabled = false;
  }
});

downloadButton.addEventListener("click", async () => {
  const displayed = currentResult;
  if (!displayed) return;
  downloadButton.disabled = true;
  try {
    await downloadMeme(displayed);
    if (currentResult === displayed) status(downloadFeedback, "已发起下载");
  } catch {
    if (currentResult === displayed) status(downloadFeedback, "下载失败，请重试", "error");
  } finally {
    downloadButton.disabled = false;
  }
});

start("", "热门模板");
