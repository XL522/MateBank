import { getGifs, downloadGif } from "./demo/gif.js";
import { initMedia, mediaCard } from "./media.js";

// 接入时用浏览器直连 GIPHY，q 为空时读取热门列表。
initMedia({
  initialQuery: "",
  initialTitle: "热门 GIF",
  firstPage: 0,
  emptyText: "未找到相关动图",
  async getBatch(q, offset, trigger) {
    const { items, hasMore, nextOffset } = await getGifs({ q, offset }, trigger);
    return { items, next: hasMore ? nextOffset : null };
  },
  renderCard: (item) => mediaCard(item, "GIPHY", downloadGif),
});
