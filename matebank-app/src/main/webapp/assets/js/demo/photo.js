import samples from "./photo-samples.js";
import { batchSize, emptyDemo, failOnce, waitForList } from "./scenario.js";
import { saveFile } from "../ui.js";

const photos = samples.map((item) => ({
  ...item,
  previewUrl: new URL(item.previewUrl, import.meta.url).href,
}));

export async function getPhotos({ q, page }, trigger) {
  await waitForList(trigger);
  const matches = emptyDemo ? [] : photos.filter((item) => item.search.includes(q.toLowerCase()));
  const offset = (page - 1) * batchSize;
  const items = matches.slice(offset, offset + batchSize);
  const hasMore = offset + items.length < matches.length;
  return { items, hasMore, nextPage: hasMore ? page + 1 : null };
}

export async function downloadPhoto(item) {
  if (failOnce("error-download", item.id)) throw new Error("本地演示下载失败");
  saveFile(item.previewUrl, `matebank-${item.filename}`);
}
