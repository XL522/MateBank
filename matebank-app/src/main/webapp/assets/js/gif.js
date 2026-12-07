import { getGifs, downloadGif } from "./giphy.js";
import { initMedia, mediaCard } from "./media.js";

// 浏览器直连 GIPHY；q 为空时读取热门列表。
initMedia({
  initialQuery: "",
  initialTitle: "热门 GIF",
  firstPage: 0,
  emptyText: "未找到相关动图",
  async getBatch(q, offset) {
    const { items, hasMore, nextOffset } = await getGifs({ q, offset });
    return { items, next: hasMore ? nextOffset : null };
  },
  renderCard: (item) => mediaCard(item, "GIPHY", downloadGif, {
    libraryUrl: "https://giphy.com/",
    showOriginal: true,
    creditPrefix: "来源 ",
  }),
});
