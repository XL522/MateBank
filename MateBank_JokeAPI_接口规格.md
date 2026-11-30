# MateBank · JokeAPI 接口规格 v0.1

## 应用接口

GET /api/jokes/random?category=all

category 默认 all，接受 all、programming、misc、pun，其他值返回 400 INVALID_INPUT。每次换一条发起新的随机请求，允许随机抽到同一条。响应设置 Cache-Control: no-store。

200 示例：

~~~json
{"data":{"id":42,"category":"programming","type":"twopart","lines":["Why did the developer go broke?","Because they used up all their cache."]}}
~~~

单段笑话 type=single，lines 只有正文一项。两段式 type=twopart，lines 依次为铺垫和包袱。无符合条件内容时返回 200 和 {"data":null}。

## 上游映射与验收

- 后端将 all 映射为 Programming,Misc,Pun，其他合法值映射到对应单一分类。调用 GET https://v2.jokeapi.dev/joke/{categories}，固定 lang=en、amount=1 和 blacklistFlags=nsfw,religious,racist,sexist,explicit，无需密钥。解析结果时验证语言、分类、排除标签和正文结构。
- 使用 joke 字段处理单段，使用 setup 和 delivery 处理两段式。对于合法请求收到明确的无匹配结果（上游 code 106 且语义为没有匹配笑话），返回空结果。其他上游错误或非预期响应按公共规格处理。
- 切换分类、换一条和重试均沿用当前操作对应的分类，忽略过期响应。切换失败时保留上一条和复制入口，并提示仍在展示上一条。复制在浏览器完成，两段之间保留换行。
- 验收三种允许分类、排除标签、单段与两段式、快速切换、空结果、失败重试和剪贴板反馈。真实接口结果待联调。

参考：[JokeAPI 文档](https://v2.jokeapi.dev/)

