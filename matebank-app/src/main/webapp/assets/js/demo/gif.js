import samples from "./gif-samples.js";
import { batchSize, blockedDownloadDemo, emptyDemo, failOnce, waitForList } from "./scenario.js";
import { saveFile } from "../ui.js";

const gifs = samples.map((item) => ({
  ...item,
  previewUrl: new URL(item.previewUrl, import.meta.url).href,
}));

export async function getGifs({ q, offset }, trigger) {
  await waitForList(trigger, true);
  const matches = emptyDemo ? [] : gifs.filter((item) => item.search.includes(q.toLowerCase()));
  const items = matches.slice(offset, offset + batchSize);
  const hasMore = offset + items.length < matches.length;
  return { items, hasMore, nextOffset: hasMore ? offset + items.length : null };
}

export async function downloadGif(item) {
  if (blockedDownloadDemo || failOnce("error-download", item.id)) return false;
  saveFile(item.previewUrl, `matebank-${item.filename}`);
  return true;
}
