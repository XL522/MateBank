import { getPhotos, downloadPhoto } from "./demo/photo.js";
import { initMedia, mediaCard } from "./media.js";

// 接入时使用 data-context-path 拼接 /api/photos 和 /api/photos/{id}/download。
initMedia({
  initialQuery: "nature",
  initialTitle: "默认主题 · nature",
  firstPage: 1,
  emptyText: "未找到相关图片",
  async getBatch(q, page, trigger) {
    const { items, hasMore, nextPage } = await getPhotos({ q, page }, trigger);
    return { items, next: hasMore ? nextPage : null };
  },
  renderCard: (item) => mediaCard(item, "Unsplash", downloadPhoto),
});
