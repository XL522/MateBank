# MateBank · GIPHY 接口规格 v0.1

## 浏览器直连

| 操作 | GET 地址 | 查询参数 |
|---|---|---|
| 热门 | https://api.giphy.com/v1/gifs/trending | api_key、limit=12、offset |
| 搜索 | https://api.giphy.com/v1/gifs/search | api_key、q、limit=12、offset |

页面使用配置的客户端 GIPHY_API_KEY。页面启动时通过 `GET /api/gifs/config` 从服务端环境变量取得该客户端 Key；接口只返回 GIPHY 客户端 Key，不返回其他凭据。q 去除首尾空白后不能为空。首次进入、提交新搜索、返回热门均从 offset=0 开始。没有配置时显示模块不可用。

响应读取 data、pagination 和 meta。前端适配为 items、hasMore、nextOffset。每条卡片包含 id、title、sourceUrl（作品 url）、previewUrl（动态图 rendition，例如 images.fixed_width.url）和 originalUrl（images.original.url）。URL 值原样使用，按上游顺序渲染并显示 GIPHY 来源标识。GIPHY 热门列表的 offset 上限为 499，搜索为 4999；到达上限时隐藏加载更多。

示例：offset=0、count=12、total_count=30 时，nextOffset=12、hasMore=true。下一页偏移使用返回的 offset + count。空批次或达到结果总数、接口分页上限时，hasMore=false、nextOffset=null。

## 状态与验收

- 使用 HTTP 状态和 meta.status 区分成功与失败。认证失败不是空列表。搜索请求成功且 data 为空时显示「未找到相关动图」。网络错误、超时、限流和上游异常提供重试，保留已追加结果并重试原偏移。
- 热门、搜索与追加结果均自动循环播放。点击作品打开 GIPHY 作品页。文件入口独立，只有平台与浏览器均允许时才启用站内直下，否则显示「打开原始 GIF」。文件请求直连上游，服务端无 GIPHY 或媒体代理，不持久化缓存这些结果。
- 验收热门、搜索、返回热门、分页、空结果、认证失败、旧响应隔离、桌面和触屏自动播放，以及实际下载或原始文件入口。实际账号额度、分页边界和文件获取方式待联调。

参考：[GIPHY 端点](https://developers.giphy.com/docs/api/endpoint/) · [接入规范](https://developers.giphy.com/docs/api/best-practices/)

