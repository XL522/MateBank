import samples from "./meme-samples.js";
import { drawMeme } from "./canvas.js";
import { emptyDemo, failOnce, pause, waitForList } from "./scenario.js";
import { saveFile } from "../ui.js";

const templates = samples.map((item) => ({
  ...item,
  previewUrl: new URL(item.previewUrl, import.meta.url).href,
}));

export async function getTemplates(trigger) {
  await waitForList(trigger);
  return { items: emptyDemo ? [] : templates, hasMore: false };
}

export async function generateMeme({ templateId, topText, bottomText }, hasResult) {
  await pause();
  if (failOnce("error-generate") || (hasResult && failOnce("error-regenerate"))) {
    throw new Error("本地演示生成失败");
  }
  const template = templates.find((item) => item.id === templateId);
  const imageUrl = await drawMeme(template.previewUrl, topText, bottomText);
  return { imageUrl, downloadPath: imageUrl };
}

export async function downloadMeme({ downloadPath }) {
  if (failOnce("error-download")) throw new Error("本地演示下载失败");
  saveFile(downloadPath, "matebank-meme.png");
}
