# MateBank · Imgflip 接口规格 v0.1

## 应用接口

| 请求 | 参数 | 成功响应 data |
|---|---|---|
| GET /api/memes/templates | 无 | items 为有序模板列表，元素包含 id（字符串）、name、previewUrl 和 boxCount（默认文字框数量）。hasMore=false，表示接口已返回整个热门列表 |
| POST /api/memes | JSON 请求体，见下方示例 | imageUrl 为生成图片的 URL，downloadPath 为应用上下文内的下载路径 |
| GET /api/memes/download?ref={ref} | ref 为生成成功时服务端签发的不透明引用 | 200 图片二进制，Content-Disposition 为 attachment |

~~~json
{"templateId":"87743020","texts":["第一框","","第三框"]}
~~~

## 上游映射与验收

- 后端请求 GET /get_memes，读取 data.memes。浏览器按原顺序先显示最多 12 张，再每次追加最多 12 张，无需二次请求。空数组是正常空状态。
- 将上游的 box_count 映射为 boxCount，页面据此显示文字框。texts 必须是字符串数组，长度与当前模板一致且不超过 20，至少一处含非空白字符。空框以空字符串占位，索引与模板框一一对应。
- templateId 必须为非空数字字符串。兼容原有 topText 和 bottomText 请求，两种格式不可混用。旧请求和两框模板的新请求使用 text0、text1，其余模板按索引发送 boxes[n][text]，包括空框。以 UTF-8 表单 POST 到 /caption_image，使用后端 IMGFLIP_API_KEY 做 Bearer 认证，读取 success 和 data.url。
- 下载引用绑定服务端从生成响应取得的受信图片地址，建议使用带签名和有效期的引用以免依赖数据库。签发和消费时校验目标，下载接口不接受客户端提供的任意 URL。无效引用返回 400 INVALID_INPUT，过期引用返回 404 MEME_DOWNLOAD_EXPIRED 并提示重新生成。
- 无模板或无有效文字时返回 400 INVALID_INPUT。上游 success=false 属于失败，即使 HTTP 为 200 也按公共规格处理。生成过程中避免重复提交，失败时保留模板、输入和上一张成品。按公共规格提示生成链接可公开访问。
- 验收模板分页展示、两框兼容、跳过中间框、只填最后一框、空输入校验、重新生成及下载。

参考：[Imgflip API](https://imgflip.com/api)

