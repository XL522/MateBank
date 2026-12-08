import { createGallery } from "./gallery.js";
import { byId, node, saveFile, status } from "./ui.js";

const api = `${document.body.dataset.contextPath}/api/memes`;
const batchSize = 12;
const blank = /^[\p{White_Space}\uFEFF]*$/u;
const extensions = new Map([
  ["image/jpeg", "jpg"], ["image/png", "png"], ["image/webp", "webp"],
  ["image/gif", "gif"], ["image/avif", "avif"],
]);

async function fetchData(url, options) {
  const response = await fetch(url, options);
  const payload = await response.json();
  if (!response.ok) throw new Error(payload.error?.code);
  return payload.data;
}

const form = byId("meme-form");
const generate = byId("generate");
const feedback = byId("meme-feedback");
const downloadButton = byId("meme-download");
const downloadFeedback = byId("meme-download-status");
const result = byId("meme-result");
const output = byId("generated-image");
const fields = byId("meme-fields");
let inputs = [];
let templates;
let selected;
let selectedButton;
let currentResult;
let selectionVersion = 0;

function renderFields(boxCount) {
  const rows = Array.from({ length: boxCount }, (_, index) => {
    const number = index + 1;
    const id = `meme-text-${number}`;
    const input = node("textarea", { id, rows: "2" });
    const row = node("div", { class: "field" });
    row.append(node("label", { for: id }, `文本${number}`), input);
    return { row, input };
  });
  inputs = rows.map(({ input }) => input);
  fields.replaceChildren(...rows.map(({ row }) => row));
}

const start = createGallery({
  firstPage: 0,
  emptyText: "暂无可用模板",
  async getBatch(_query, offset) {
    if (offset === 0) {
      templates = (await fetchData(`${api}/templates`, { headers: { Accept: "application/json" } })).items;
    }

    const items = templates.slice(offset, offset + batchSize);
    const next = offset + items.length;
    return { items, next: next < templates.length ? next : null };
  },
  renderCard(item) {
    const button = node("button", { class: "template", type: "button", "aria-pressed": "false" });
    button.append(node("img", { src: item.previewUrl, alt: "", loading: "lazy" }), node("span", {}, item.name));
    button.addEventListener("click", () => {
      if (selected === item) return;
      selectionVersion++;
      selectedButton?.setAttribute("aria-pressed", "false");
      selected = item;
      selectedButton = button;
      button.setAttribute("aria-pressed", "true");
      status(byId("selection"), `当前模板 · ${item.name}`);
      renderFields(item.boxCount);
      generate.disabled = false;
      status(feedback);
      currentResult = undefined;
      result.hidden = true;
      output.removeAttribute("src");
      downloadButton.disabled = false;
      status(downloadFeedback);
    });
    return button;
  },
});

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (generate.disabled) return;

  if (!selected) {
    status(feedback, "请选择模板", "error");
    return;
  }
  const texts = inputs.map((input) => blank.test(input.value) ? "" : input.value);
  if (!texts.some(Boolean)) {
    status(feedback, "请至少填写一处文字", "error");
    inputs[0]?.focus();
    return;
  }

  const input = { templateId: selected.id, texts };
  const version = selectionVersion;
  generate.disabled = true;
  status(feedback, "生成中…");

  try {
    const generated = await fetchData(api, {
      method: "POST",
      headers: { Accept: "application/json", "Content-Type": "application/json" },
      body: JSON.stringify(input),
    });
    if (version !== selectionVersion) return;
    const image = new Image();
    image.src = generated.imageUrl;
    await image.decode();
    if (version !== selectionVersion) return;
    currentResult = generated;
    output.src = generated.imageUrl;
    result.hidden = false;
    downloadButton.disabled = false;
    status(downloadFeedback);
    status(feedback, "已生成");
  } catch (error) {
    if (version !== selectionVersion) return;
    const message = error.message === "MODULE_UNAVAILABLE"
      ? "表情包生成暂不可用，请检查 API 配置"
      : "生成失败，请重试";
    status(feedback, message, "error");
  } finally {
    if (version === selectionVersion) generate.disabled = false;
  }
});

downloadButton.addEventListener("click", async () => {
  const displayed = currentResult;
  if (!displayed || downloadButton.disabled) return;
  downloadButton.disabled = true;
  status(downloadFeedback, "正在下载…");
  try {
    const response = await fetch(displayed.downloadPath);
    if (!response.ok) throw new Error((await response.json()).error?.code);
    const blob = await response.blob();
    if (currentResult !== displayed) return;
    const extension = extensions.get(blob.type.split(";", 1)[0]);
    if (!extension || !blob.size) throw new Error("Invalid download");
    const url = URL.createObjectURL(blob);
    try {
      saveFile(url, `matebank-meme.${extension}`);
    } finally {
      setTimeout(() => URL.revokeObjectURL(url), 1000);
    }
    if (currentResult === displayed) status(downloadFeedback, "已发起下载");
  } catch (error) {
    if (currentResult === displayed) {
      const message = error.message === "MEME_DOWNLOAD_EXPIRED"
        ? "下载链接已过期，请重新生成表情包"
        : "下载失败，请重试";
      status(downloadFeedback, message, "error");
    }
  } finally {
    if (currentResult === displayed) downloadButton.disabled = false;
  }
});

start("", "热门模板");
