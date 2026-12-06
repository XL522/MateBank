# MateBank

MateBank 提供首页、使用 Unsplash API 的图片素材库，以及 GIF、表情包和趣味文案本地演示。

## 构建与启动

准备 JDK 17、Maven 3.9.x 和 Tomcat 10.1.x。在 `matebank-app/` 中执行以下命令。确认 `mvn -version` 显示使用 JDK 17。

```powershell
mvn -version
mvn clean verify
```

构建成功后，将 `target/matebank.war` 放入 Tomcat 实例的 `webapps/`。以下命令适用于默认配置。若设置了独立的 `CATALINA_BASE`，将 WAR 放入该实例的实际应用目录。

```powershell
$tomcatDir = 'C:\tools\apache-tomcat-10.1'
$env:UNSPLASH_ACCESS_KEY = [System.Net.NetworkCredential]::new('', (Read-Host 'Unsplash Access Key' -AsSecureString)).Password
Copy-Item -LiteralPath '.\target\matebank.war' -Destination (Join-Path $tomcatDir 'webapps\matebank.war') -ErrorAction Stop
& (Join-Path $tomcatDir 'bin\catalina.bat') run
```

浏览器打开 `http://localhost:8080/matebank/`。若更改了 HTTP 端口，请使用实际端口。运行上面的命令后，按提示输入 Unsplash 应用的 Access Key。需要从设置变量的同一个 PowerShell 窗口启动或重启 Tomcat。应用从 Tomcat 进程读取 `UNSPLASH_ACCESS_KEY`。[.env.example](.env.example) 仅列出变量名，应用不会自动加载 `.env`。缺少该变量时，图片 API 返回 HTTP 503 和 `MODULE_UNAVAILABLE`，其余模块可继续使用本地演示。

| 页面 | 默认部署入口 |
| --- | --- |
| 首页 | `/matebank/` |
| 图片素材库 | `/matebank/photo` |
| GIF 动图库 | `/matebank/gif` |
| 表情包制作 | `/matebank/meme` |
| 趣味文案 | `/matebank/joke` |

## GIPHY 真实接口

GIF 页面已从本地演示切换到浏览器直连 GIPHY，热门、搜索、分页和文件下载均使用真实接口。客户端 Key 由 `GifConfigServlet` 从 Tomcat 进程环境变量读取，并通过 `GET /api/gifs/config` 提供给页面；仓库、JSP 和前端脚本中不保存 Key。

在启动 Tomcat 的同一个 PowerShell 会话中设置 Key，再重新构建和部署：

```powershell
$env:GIPHY_API_KEY = '你的 GIPHY 客户端 Key'
```

Key 可在 [GIPHY Developer Dashboard](https://developers.giphy.com/dashboard/) 申请。GIPHY 的客户端 Key 会出现在浏览器请求中，这是浏览器直连方式的要求；不要把服务端 Secret 或其他私有凭据放进前端。缺少 Key 时 GIF 页面提示「GIPHY 模块未配置」，其他模块不受影响。

当前自动化验证使用模拟 GIPHY 响应，覆盖热门首批、加载更多、搜索、空结果、认证失败、加载更多失败保留、快速切换的旧响应隔离、分页 offset 上限，以及下载成功和下载受限降级。真实 Key 的最终联调需在部署后完成。

## 目录与公共文件

| 位置 | 职责 |
| --- | --- |
| `pom.xml` | 公共构建配置，Java 17、Servlet 6.0 和 WAR 打包 |
| `src/main/java/com/matebank/web/PageServlet.java` | 公共页面路由，转发到 JSP |
| `src/main/java/com/matebank/web/GifConfigServlet.java` | 从环境变量向 GIF 页面提供 GIPHY 客户端 Key |
| `src/main/webapp/WEB-INF/views/` | 首页、四个模块 JSP，`shared/` 内是公共页头与导航 |
| `src/main/webapp/assets/style.css` | 公共响应式布局、表单、卡片和状态样式 |
| `src/main/webapp/assets/js/` | 四个模块的页面入口，以及公共列表、卡片、状态提示和剪贴板代码；`giphy.js` 是 GIF 真实接口实现 |
| `src/main/webapp/assets/js/demo/` | 各模块的本地数据入口、原型样例数据与异常演示 |
| `src/main/webapp/assets/preview/` | 从原型提取的图片、动图和表情模板 |

模块负责人优先在自己的 JSP、JavaScript 和 Java 模块类中开发。变更公共路由、导航、样式或构建配置前，先在组内协调。

## 模块交接

表中 JSP 相对于 `src/main/webapp/WEB-INF/views/`，JavaScript 相对于 `src/main/webapp/assets/js/`。GIPHY 和 Unsplash 已完成真实接口接入；Imgflip、JokeAPI 仍使用演示入口。接入其余模块时，把页面入口导入的 `./demo/<模块>.js` 换成真实数据实现，沿用现有页面事件与渲染。应用端接口以 `document.body.dataset.contextPath` 拼接路径，默认前缀为 `/matebank`。应用端 JSON 响应由数据实现取出 `data` 再交给页面。异常演示使用 `demo/scenario.js`，正式模块接入时移除对应的演示挂钩。

| 负责人 | JSP / JavaScript | 接口与接手内容 |
| --- | --- | --- |
| Unsplash | `photo.jsp` / `photo.js` | `GET /api/photos?q=nature&page=1` 由 Java 后端搜索 Unsplash，每页最多 12 张，返回 `items`、`hasMore`、`nextPage`。图片直连 Unsplash，作品及摄影师链接包含归属参数。`POST /api/photos/{id}/download` 在站内下载图片。后端按原地址触发 Unsplash 下载追踪，再从允许的 CDN 请求原图。文件上限为 20 MiB，支持 JPEG、PNG、WebP、GIF 和 AVIF。[接口规格](../MateBank_Unsplash_接口规格.md) |
| GIPHY | `gif.jsp` / `gif.js` | 已接入。`giphy.js` 的 `getGifs({q, offset})` 映射浏览器直连的热门或搜索响应，返回 `items`、`hasMore`、`nextOffset`。若平台或浏览器限制直下，`downloadGif(item)` 返回 `false`，卡片显示原始文件入口。[接口规格](../MateBank_GIPHY_接口规格.md) |
| Imgflip | `meme.jsp` / `meme.js` | `getTemplates()` 对应 `GET /api/memes/templates`，浏览器按原顺序每批显示 12 张。`generateMeme({templateId, topText, bottomText})` 对应 `POST /api/memes`，返回 `imageUrl` 和 `downloadPath`。将演示 PNG 下载切换为接口返回的应用下载路径。Canvas 和 120 字限制属于演示行为，正式校验按接口规格。[接口规格](../MateBank_Imgflip_接口规格.md) |
| JokeAPI | `joke.jsp` / `joke.js` | `getJoke({category})` 对应 `GET /api/jokes/random`，返回带 `type`、`lines` 的笑话或 `null`。分类和过滤由后端执行，浏览器继续按 `lines` 显示并复制。[接口规格](../MateBank_JokeAPI_接口规格.md) |

应用 API Servlet 新增在 `com.matebank.web`。业务与结果映射放在 `com.matebank.service`，环境变量读取放在 `com.matebank.config`，上游接入与共享 JDK HttpClient 放在 `com.matebank.integration`。图片接口使用 Gson 解析 JSON，并由 `ApiJson` 输出统一响应。接口响应、超时和错误约定见 [公共技术规格](../MateBank_公共技术规格.md)，联调按 [任务与验收清单](../MateBank_任务与验收清单.md) 执行。

## 演示操作

- 配好 Access Key 后，图片素材库默认搜索 `nature`。可搜索 `forest` 或 `海岸`、继续加载，并打开作品或摄影师的 Unsplash 页面。
- GIF 首批加载 GIPHY 实时热门 12 条。可搜索 `cat` 或 `sleep`，继续加载，再用「返回热门」恢复默认列表；需要先配置 `GIPHY_API_KEY`。
- 表情包可选择模板，填写顶部、底部或两处文字，生成后下载 PNG。
- 趣味文案可按分类切换或换一条。同一分类的样例覆盖单段和两段式，复制两段式时保留换行。
- 表情包和趣味文案仍可在路由后加 `?demo=场景` 进入异常演示，支持 `empty` 和 `error`，以及 `error-more`、`error-download`、`error-generate`、`error-category` 等场景。图片和 GIF 已接入真实接口，不再使用 `?demo=`；其异常通过真实网络、Key 或浏览器限制验证。

## 当前验证记录

- 合并 Unsplash 后，使用 JDK 17.0.21.1 和 Maven 3.10.2 执行 `mvn clean verify`，构建成功，17 个 Unsplash 后端测试通过，产物为 `target/matebank.war`。
- 在隔离的 Tomcat 10.1.62 中部署该 WAR：`/matebank/gif` 返回 HTTP 200，JSP 正常编译；`/matebank/api/gifs/config` 返回配置 JSON；`/assets/js/giphy.js` 以 `text/javascript` 返回。页面 HTML 不包含 API Key。
- 使用模拟 GIPHY 响应执行 5 个场景、49 项断言，覆盖热门首批、加载更多、搜索、空结果、认证失败、加载更多失败保留、快速切换的旧响应隔离、分页 offset 上限，以及下载成功和下载受限降级。
- 真实 GIPHY 联调仍需有效客户端 Key 和可访问 `api.giphy.com`、`media.giphy.com` 的网络。当前构建环境直接请求 GIPHY 失败，因此真实主流程和浏览器 CORS/下载行为需在目标网络补验。
