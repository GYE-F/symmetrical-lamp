# MoneyTrack 安卓记账 APP

黑金风格 Android 原生记账项目，使用 Kotlin + Jetpack Compose + Room。

## 功能
- 收入/支出/转账新增、编辑、删除；删除后可撤销
- 多账户管理：现金、微信、支付宝、银行卡、信用卡、其他
- 账户初始余额、转账、按账户计算余额和净资产
- 月度总预算与分类预算，超支/剩余进度
- 交易搜索、类型/账户/分类筛选、月份或自定义日期范围
- 月度收支统计、分类占比、最近交易、储蓄率、收入/支出环比
- 储蓄目标（持久化保存）
- 关键词自动分类（可在 `Categorizer` 中扩充规则）
- 微信/支付宝 CSV 账单导入：编码识别、表头识别、交易号去重、跳过不计收支
- JSON 备份与恢复（包含交易、账户、预算和设置，兼容旧版交易数组）
- Room 本地数据库，无需注册账号、无需网络即可记账
- 自定义应用图标、启动页、深色主题
- 微信/支付宝支付通知自动生成“待确认”记录，确认/编辑后入账；可在 App 内暂停自动记录
- 自动记录包含对方名称，收入通知也会生成待确认；跨来源同金额 2 分钟内会提示可能重复
- 核心逻辑单元测试（金额/日期/预算/分类/CSV 解析/编码、支付通知解析）

## 环境
- Android Studio Ladybug 或更新版本
- JDK 17
- Android SDK 35
- Gradle 8.9+（项目带 Gradle Wrapper）

## 本地构建
```bash
# Debug
./gradlew assembleDebug

# Release（需要签名环境变量）
export KEYSTORE_PATH=/path/to/moneytrack-release.p12
export KEYSTORE_PASSWORD=*** 
export KEY_ALIAS=moneytrack
export KEY_PASSWORD=***
./gradlew assembleRelease
```

Release 构建会启用 R8 混淆和资源压缩，APK 位于 `app/build/outputs/apk/release/app-release.apk`。

## 微信/支付宝账单导入
1. 在微信/支付宝官方账单页面申请导出账单文件。
2. 将可读的 CSV 文件放到手机可访问的位置。
3. 在 APP 顶部点击导入图标，选择账单文件。
4. 导入程序会识别“金额、时间/日期、收/支、交易对方/商品、支付方式、交易单号”等列，自动跳过“不计收支”和已关闭交易。
5. 导入结果会显示新增、重复跳过、忽略和无法识别的数量；相同交易单号不会重复入库。
6. 不同版本导出的文件列名、编码和格式可能不同；如导入失败，需要针对实际账单格式调整 `BillImporter`。

注意：官方导出可能是 Excel/XLSX 或加密压缩文件，而不是 CSV。此版本不承诺直接解析所有官方导出格式。不要提供支付密码、短信验证码或登录凭证。

## 自动记录（待确认）
1. 打开 App 顶部的铃铛图标，进入“待确认”页面。
2. 点击“去开启通知使用权”，在系统设置中允许 MoneyTrack 读取通知。
3. 微信或支付宝出现包含支付金额的通知后，会自动生成待确认记录；不会直接入账。
4. 在待确认页面选择“确认入账”“编辑”或“忽略”。确认后才计入余额、预算和统计。
5. 可在页面上方关闭“自动记录”开关，暂停生成新记录。

第一版只监听微信（com.tencent.mm）和支付宝（com.eg.android.AlipayGphone）的支付通知，不读取银行短信，也不使用无障碍服务。通知被隐藏金额、仅显示汇总或系统限制后台时可能漏记；需要用户在系统里授予通知使用权。

## 数据安全与限制
- 数据保存在应用私有 Room 数据库中。
- 不配置云同步，也不在后台读取微信或支付宝。
- JSON 备份由用户通过系统文件选择器保存。
- 恢复按记录 UID 去重；导入账单按交易单号去重。不要把备份文件公开分享。
- 卸载 APP 可能删除本地数据库；卸载前请先备份。
- 旧版 1.0.0 到 1.1.0 使用 Room 数据库迁移，已有交易会保留。

## 手机上通过 GitHub 云端构建 APK（无需电脑）

1. 在手机浏览器打开 GitHub 并登录/注册账号。
2. 新建一个 **Public** 仓库（例如 `MoneyTrack`）。
3. 将本项目所有文件和 `.github` 文件夹上传到仓库根目录。注意：不要把外层 `MoneyTrack` 文件夹再套一层上传。
4. 在仓库 **Settings → Secrets and variables → Actions** 中配置：
   - `KEYSTORE_BASE64`：release keystore 的 Base64
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`（当前为 `moneytrack`）
   - `KEY_PASSWORD`
5. 打开仓库的 **Actions** 页面，选择 **Build MoneyTrack APK**。
6. 推送到 `main` 或点击 **Run workflow**，等待构建完成。
7. 在成功的运行记录 **Artifacts** 中下载 `MoneyTrack-release-apk`，解压后得到 `app-release.apk`。
8. 点击 APK 安装。首次安装时，按 Android 提示允许浏览器/文件管理器安装未知来源应用。

说明：Release 包使用 GitHub Secrets 中的固定签名密钥；不要提交 keystore、密码或 `signing.properties` 到仓库。若从旧 debug 包切换过来，因为签名不同，需要先卸载旧包再安装 release 包；之后同一个密钥签名的版本可以直接覆盖升级。

## 测试
```bash
./gradlew testDebugUnitTest
```

## 当前版本
- 版本：1.3.0
- 已通过本地 `assembleDebug`、`testDebugUnitTest` 和签名 `assembleRelease` 构建验证
- 已在 Android 真机完成基础流程测试：新增、重复记账、转账、账户余额、搜索筛选、预算、储蓄目标持久化、CSV 导入、备份与恢复、旧数据库迁移
- GitHub Actions 使用较新的 action 版本（checkout v7、setup-java v6、setup-gradle v6、upload-artifact v7）
