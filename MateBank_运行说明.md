# MateBank 运行说明 v0.1

当前仓库包含静态原型和 `matebank-app/` Maven WAR 骨架。GIF 模块已接入真实 GIPHY，其余模块仍使用本地演示数据；构建、部署和真实 Key 联调需在 `matebank-app/` 中执行。

## 1. 打开静态原型

用浏览器双击 [prototype/index.html](prototype/index.html)。本地交互用示例数据，无需安装 JDK、启动 Tomcat 或配置 API Key。外部作品链接需要联网。异常演示方法见 [prototype/README.md](prototype/README.md)。

## 2. 准备完整项目

准备 JDK 17、Maven 3.9.x 和 Tomcat 10.1.x。将终端切换到包含 pom.xml 的 `matebank-app/` 目录。在 Windows PowerShell 检查版本并构建：

~~~powershell
java -version
mvn -version
mvn clean verify
~~~

mvn -version 显示的 Java 版本应为 17。构建成功后确认存在 target/matebank.war。命令失败时先处理首个构建错误，再继续部署。

## 3. 配置 Key 并启动 Tomcat

三个 Key 可来自不同组员，JokeAPI 无需 Key。GIF 模块只使用 `GIPHY_API_KEY`，由 `GifConfigServlet` 从 Tomcat 进程环境变量读取；其他模块的 Key 可以暂时留空。用配置值所在的同一个 PowerShell 启动 Tomcat。下方使用掩码提示录入，避免把真实值写进命令历史。PowerShell 会将值以环境变量传给 Tomcat。替换 Tomcat 安装目录后，在 `matebank-app/` 中执行：

~~~powershell
$tomcatDir = 'C:\tools\apache-tomcat-10.1'
$env:UNSPLASH_ACCESS_KEY = [System.Net.NetworkCredential]::new('', (Read-Host 'Unsplash Access Key' -AsSecureString)).Password
$env:GIPHY_API_KEY = [System.Net.NetworkCredential]::new('', (Read-Host 'GIPHY 客户端 Key' -AsSecureString)).Password
$env:IMGFLIP_API_KEY = [System.Net.NetworkCredential]::new('', (Read-Host 'Imgflip API Key' -AsSecureString)).Password

Copy-Item -LiteralPath '.\target\matebank.war' -Destination (Join-Path $tomcatDir 'webapps\matebank.war') -ErrorAction Stop
& (Join-Path $tomcatDir 'bin\catalina.bat') run
~~~

上述命令适用 Tomcat 默认独立实例。若另设 CATALINA_BASE，部署到该实例实际配置的 appBase。若使用 IDE 或 Windows 服务启动，在对应运行配置或服务环境中设置变量并重启。真实 Key 存放在本机配置，仓库只记录变量名。GIPHY 使用客户端 Key，浏览器请求可见。

## 4. 启动检查与故障定位

用浏览器打开 [http://localhost:8080/matebank/](http://localhost:8080/matebank/)。如果修改了 Tomcat 端口，使用实际端口。逐项检查图片搜索及下载、GIF 热门及搜索、表情包生成及下载、随机笑话及复制。按任务与验收清单记录结果。

| 现象 | 排查方向 |
|---|---|
| 无法连接或端口被占用 | 查看启动终端和 Tomcat 日志，确认进程和实际 HTTP 端口 |
| 首页返回 404 | 确认 WAR 的部署日志、实际 appBase、WAR 文件名与访问路径 |
| 某个模块不可用 | 检查变量名和 Tomcat 启动方式，确认变更后重启了正确实例 |
| 上游认证失败或限流 | 检查对应 Key、调用权限和额度。GIPHY 在浏览器网络面板检查，其他模块看脱敏服务端日志 |
| 页面可开但资源失效 | 检查请求 URL 是否包含 /matebank 应用上下文 |
| 原型可运行而正式 API 失败 | 检查当前访问的是 Tomcat 地址，核对外网连通性及对应模块的真实联调结果 |

前台启动的实例可在启动终端按 Ctrl+C 停止。结束本次调试后关闭 PowerShell 窗口，结束本次会话的环境变量配置。

参考：[Tomcat 10.1 WAR 部署](https://tomcat.apache.org/tomcat-10.1-doc/deployer-howto.html)

