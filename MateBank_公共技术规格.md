# MateBank 公共技术规格 v0.1

状态：评审稿。适用于首页、Unsplash 图片、GIPHY 动图、Imgflip 表情包、JokeAPI 趣味文案。产品行为以四份 PRD 为准，已完成的静态原型用于核对布局和交互。原型中的示例数据、Canvas 生成和 120 字限制属于演示实现。正式模块的字段、路径和接口样例由各模块接口规格定稿。

## 1. 开发与部署基线

| 项目 | 约定 |
|---|---|
| JDK | 17，Maven 编译目标设为 release 17 |
| 构建 | Maven 3.9.x，pom.xml 集中声明并锁定依赖和插件版本，打包 WAR |
| 容器 | Tomcat 10.1.x，使用 Jakarta Servlet 6.0 和 JSP 3.1。Servlet API 由容器提供，Maven scope 为 provided |
| 前端 | JSP、公共 CSS 和原生 JavaScript。页面及 API 地址从应用上下文生成，支持部署在非根路径 |
| 后端 | Servlet、Service、共享 HTTP 工具和 Gson。HTTP 工具采用 JDK 17 的 java.net.http.HttpClient，替代早期方案建议的 HttpURLConnection |
| 数据与配置 | 首版无数据库。环境变量注入凭据，Maven 项目和组员版本在骨架构建时统一核验 |

目标构建命令为 mvn clean verify，输出 target/matebank.war。部署到 Tomcat 后从 /matebank/ 验证首页与四个入口。当前目录有 PRD 和静态原型，未发现 pom.xml，本规范中的构建及启动命令尚未在项目中实跑。

## 2. 目录与职责

| 位置 | 职责 |
|---|---|
| src/main/java/com/matebank/web | 页面与应用接口 Servlet，负责解析和校验输入、设置响应状态及转发 JSP |
| src/main/java/com/matebank/service | 按模块处理业务、调用上游、映射应用数据与错误 |
| src/main/java/com/matebank/integration | 复用 HttpClient、超时配置和 JSON 解析，隔离上游协议 |
| src/main/java/com/matebank/config | 读取环境变量，提供模块级配置 |
| src/main/webapp/WEB-INF/views | 首页、四个 JSP 页面及公共导航片段 |
| src/main/webapp/assets | 公共样式与各模块脚本。静态评审版继续位于 prototype/ |

由公共骨架提供导航、布局、提示样式和错误响应工具。页面脚本维护本页的加载、结果、空结果与重试状态。每个模块复用公共约定，独立维护上游数据映射。

## 3. 应用层接口约定

- 应用 JSON 路由统一置于 /api/。普通读取使用 GET，生成和触发下载追踪等有副作用的操作使用 POST。请求和响应使用 UTF-8，JSON 响应使用 application/json。
- 成功返回 HTTP 200 和 { "data": ... }。列表使用 data.items 和 data.hasMore。可用分页标记由模块规格定义。空结果返回正常成功及空数组或 null，并以该模块契约为准。
- 错误结构统一为 { "error": { "code": "INVALID_INPUT", "message": "请输入关键词" } }。二进制下载成功返回对应媒体类型和 Content-Disposition，失败沿用 JSON 错误结构。
- 400 INVALID_INPUT 用于参数不合法。503 MODULE_UNAVAILABLE 用于缺少模块配置，503 UPSTREAM_RATE_LIMIT 用于上游限流，502 UPSTREAM_ERROR 用于上游认证/响应异常，504 UPSTREAM_TIMEOUT 用于超时，500 INTERNAL_ERROR 用于未预期的应用错误。浏览器直连 GIPHY 的失败由前端映射到同等页面状态。
- 搜索和生成参数由服务端校验。空白关键词直接在界面拦截。页面请求期间避免重复提交，列表首批最多 12 条。切换查询时隔离旧请求响应。加载更多失败保留已有列表并重试同一批。表情包生成失败保留输入和上一次成品。
- HTTP 工具采用可配置超时，初始建议连接 3 秒、单次请求 10 秒。超时或限流交给页面提供重试反馈，生成与下载追踪不自动重放。Servlet 与共享客户端保持线程安全，用户交互状态留在浏览器。

## 4. 第三方接入与凭据

| 模块 | 调用方 | 配置与边界 |
|---|---|---|
| Unsplash | Java 后端请求搜索与下载追踪，浏览器直接加载返回的预览 URL | UNSPLASH_ACCESS_KEY 仅在服务端。展示摄影师及来源，下载操作触发 download_location，随后发起文件下载。下载处理通过所选图片 ID 解析上游地址 |
| GIPHY | 浏览器直接请求搜索、热门和媒体 | GIPHY_API_KEY 由服务端配置后提供给页面，该客户端 Key 对用户可见。遵循原始 URL 和来源标识规范。站内直下在平台及浏览器均允许时启用，否则使用「打开原始 GIF」。验收前实测该路径 |
| Imgflip | Java 后端请求模板和生成，浏览器展示生成结果 | 账号凭据保存在后端。实施时按实际账号权限验证认证。模板列表获取后按批展示。生成图可通过返回链接公开访问，页面在提交前提示用户避免填写敏感内容 |
| JokeAPI | Java 后端请求 | 无需凭据。服务端按 PRD 固定英文、允许分类与排除标签，统一映射单段和两段式格式 |

- GIPHY 请求与媒体均不经 MateBank 服务端代理，不持久化缓存上游响应或媒体。实际下载能力按平台规则和端到端实测确认。
- 私有凭据不得出现在仓库、HTML、前端脚本、响应或日志中。配置示例只列变量名。凭据缺失时仅受影响的模块提示不可用。
- 上游请求使用固定服务主机。下载服务仅访问从受信响应解析且符合 HTTPS 主机允许清单的地址，重定向逐跳校验，并限制大小和耗时。日志保留模块、状态和耗时，省略密钥、带密钥的 URL 和表情包输入。
- 外部文本按文本内容渲染并转义，避免插入 HTML。用户反馈使用可读文案，详细上游响应留在应用内部。

## 5. 公共骨架验收

1. 同一套 JDK、Maven、Tomcat 版本下可构建 WAR 并部署，首页和四个页面入口可打开。
2. 在 /matebank/ 上下文验证导航、样式、脚本和 API 请求路径。
3. 用模拟数据验证空结果、超时、限流和配置缺失的错误映射。用快速切换操作验证过期响应不会覆盖当前页面。
4. 用实际凭据逐项验证 Unsplash 下载追踪、GIPHY 直连及下载降级、Imgflip 生成权限，以及 JokeAPI 内容筛选。分别记录结果，原型演示不计为真实接口联调。
5. 在桌面和窄屏验证核心操作。记录已测环境、失败项和复现步骤。

## 参考资料

- [Apache Tomcat 10.1 兼容性](https://tomcat.apache.org/migration-10.1.html)
- [Unsplash API 接入规范](https://help.unsplash.com/en/articles/2511245-unsplash-api-guidelines)
- [GIPHY 接入规范](https://developers.giphy.com/docs/api/best-practices/)
- [Imgflip API](https://imgflip.com/api)
- [JokeAPI](https://v2.jokeapi.dev/)

