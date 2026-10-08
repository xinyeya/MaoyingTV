# 旧电视 HTTPS 兼容

照片中的 Trust anchor for certification path not found 是证书链未被电视系统信任。可能是旧系统缺少根证书，也可能是源站证书链不完整；403 则是另一类 HTTP 拒绝。

0.1.6 用 TlsCompat 补充公共 CA：先按系统信任管理器验证，不通过再按随包附带的 Mozilla 根证书库验证。保留 HttpsURLConnection 默认域名验证，不接受任意证书，不修改全局 SSL 配置。测速、视频清单、分片、密钥和直连海报使用相同网络层。

- 来源：https://curl.se/ca/cacert.pem
- 官方说明：https://curl.se/docs/caextract.html
- Mozilla 数据日期：2026-09-25，121 张根证书。
- 下载日期：2026-10-08。
- SHA256：a41b5d356aea97a529fe27e0f7316d2f9d946d75927476cf9cf1b90637d00505
- 已与官方 cacert.pem.sha256 对比一致。

旧 Android 对带说明注释的 PEM 合集解析不一致，逐段解析每张证书后建立 KeyStore。测试模拟系统证书库不认识 ISRG Root X1，确认补充库可验证该公开信任锚；未知自签证书仍拒绝，默认域名验证器保留。

根证书补充无法修复过期证书、域名不匹配、服务器缺失中间证书或设备时间错误。界面显示简短中文错误，测速失败仍可手动尝试实际播放。
