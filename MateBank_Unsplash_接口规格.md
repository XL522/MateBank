# MateBank · Unsplash 接口规格 v0.1

## 应用接口

| 请求 | 参数 | 成功响应 |
|---|---|---|
| GET /api/photos?q=nature&page=1 | q 必填，去除首尾空白后不能为空。page 为正整数，默认 1。服务端固定每页 12 条 | 200 JSON，见下方示例 |
| POST /api/photos/{id}/download | 路径参数为图片 ID，客户端无需传 URL | 200 图片二进制，Content-Type 为实际图片类型，Content-Disposition 为 attachment |

搜索成功示例（示例地址只展示结构）：

~~~json
{"data":{"items":[{"id":"abc123","previewUrl":"https://images.unsplash.com/photo-example","sourceUrl":"https://unsplash.com/photos/abc123","altText":"Forest","photographerName":"Alex","photographerUrl":"https://unsplash.com/@alex"}],"hasMore":true,"nextPage":2}}
~~~

## 上游映射与验收

- 后端使用 UNSPLASH_ACCESS_KEY 调用 GET /search/photos，将 q 映射到 query，固定 per_page=12。预览使用返回的 urls.regular，作品和摄影师链接遵循 Unsplash 归属规范。altText 缺失时用通用替代文本。以当前页和 total_pages 判定是否还有下一页，末页 nextPage 为 null。首批空结果返回空 items，hasMore 为 false。
- 下载时按 ID 读取图片元数据，使用原样 download_location（含查询参数）发起一次授权追踪，再从受信的 urls.full 获取文件。预览继续直连 Unsplash。分别限制追踪和媒体请求的目标主机、重定向、大小及耗时，不向媒体主机转发认证头。
- 输入无效返回 400 INVALID_INPUT。所选图片已不存在时返回 404 PHOTO_NOT_FOUND。超时、限流、上游认证和其他失败按公共规格映射。下载响应尚未提交时返回标准 JSON 错误。传输中断由客户端按下载失败处理。
- 验收默认 nature、空关键词不请求、搜索空结果、追加及重试、切换关键词后丢弃旧响应、下载时触发追踪且文件可打开。真实下载待联调。

参考：[Unsplash API](https://unsplash.com/documentation) · [下载追踪](https://help.unsplash.com/en/articles/2511258-guideline-triggering-a-download)

