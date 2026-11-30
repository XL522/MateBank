# MateBank · Imgflip 接口规格 v0.1

## 应用接口

| 请求 | 参数 | 成功响应 data |
|---|---|---|
| GET /api/memes/templates | 无 | items 为有序模板列表，元素包含 id（字符串）、name、previewUrl。hasMore=false，表示接口已返回整个热门列表 |
| POST /api/memes | JSON 请求体，见下方示例 | imageUrl 为生成图片的 URL，downloadPath 为应用上下文内的下载路径 |
| GET /api/memes/download?ref={ref} | ref 为生成成功时服务端签发的不透明引用 | 200 图片二进制，Content-Disposition 为 attachment |

~~~json
{"templateId":"61579","topText":"","bottomText":"Just one more change"}
~~~

## 上游映射与验收

- 后端请求 GET /get_memes，读取 data.memes。浏览器按原顺序先显示最多 12 张，再每次追加最多 12 张，无需二次请求。空数组是正常空状态。
- 校验 templateId 为非空数字字符串。topText 和 bottomText 至少一处含非空白字符。请求使用 UTF-8，将两处文字分别映射到 text0、text1，POST 表单至 /caption_image，使用后端 IMGFLIP_API_KEY 以 Bearer 方式认证，读取 success 与 data.url。
- 下载引用绑定服务端从生成响应取得的受信图片地址，建议使用带签名和有效期的引用以免依赖数据库。签发和消费时校验目标，下载接口不接受客户端提供的任意 URL。无效引用返回 400 INVALID_INPUT，过期引用返回 404 MEME_DOWNLOAD_EXPIRED 并提示重新生成。
- 无模板或无有效文字时返回 400 INVALID_INPUT。上游 success=false 属于失败，即使 HTTP 为 200 也按公共规格处理。生成过程中避免重复提交，失败时保留模板、输入和上一张成品。按公共规格提示生成链接可公开访问。
- 验收模板分页展示、只填顶部、只填底部、两处都填、空输入校验、重新生成及下载。账号权限、仅底部文字的实际布局和下载待联调。

参考：[Imgflip API](https://imgflip.com/api)

