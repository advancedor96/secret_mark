# Secret Mark

Vue 3 月曆與 Java Spring Boot API 放在同一個服務。月曆可切換月份；點日期後，後端更新 Google Sheet。畫面使用英文。

## 專案內容

- `frontend/`：Vue 3 + Vite。
- `src/main/java/`：Spring Boot 4.2.1 API 與 Google Sheets 存取。
- `Dockerfile`：之後部署 Cloud Run 時，先建置 Vue，再將前後端打包成一個容器。

API：

| 方法 | 路徑 | 用途 |
| --- | --- | --- |
| `GET` | `/api/marks?month=2027-01` | 從 Sheet 讀取指定月份已標記的日期，可用逗號一次查多個月（`month=2027-01,2027-02`），回傳 `{"dates":["2027-01-01"]}` |
| `PUT` | `/api/marks/2027-01-01` | 傳入 `{"marked":true}` 或 `{"marked":false}`；可使用任何有效日期 |
| `GET` | `/api/health` | 不連 Google Sheet，回傳服務狀態及標記功能是否啟用 |

Sheet ID 由環境變數 `APP_SHEET_ID` 提供（Sheet 網址中 `/d/` 與 `/edit` 之間的字串），工作表名稱是 `secret_mark`。A1、B1 須分別是 `Date`、`Status`。日期用 `YYYY-MM-DD` 文字儲存；打勾時 B 欄寫入 `did`，既有日期會更新同一列，新日期才新增一列。取消標記時會刪除該日期所在的整列，並清理資料區內先前留下的空白列，讓其餘日期往上排列。

## 先部署到 Cloud Run（暫不使用 Google Sheet）

這是正式的前端與後端容器，沒有啟用 `demo` profile。部署時以 `APP_MARKS_ENABLED=false` 暫時停用標記 API，因此不需 Google Sheet 憑證或權限。月曆可正常顯示，日期按鈕暫時無法點選；標記 API 會回傳 503。`/api/health` 回傳 200 及 `{"status":"ok","marksEnabled":false}` 代表後端已啟動。

先確認 Google Cloud CLI 已登入，並選好專案。從專案根目錄部署到華沙區域：

```bash
gcloud auth login
gcloud config set project YOUR_PROJECT_ID
gcloud run deploy secret-mark --source . --region europe-central2 --set-env-vars APP_MARKS_ENABLED=false,SPRING_PROFILES_ACTIVE=default --no-invoker-iam-check
```

部署成功後，開啟指令輸出的服務網址看月曆，再開啟 `服務網址/api/health` 確認後端。`--source .` 會使用根目錄的 `Dockerfile` 同時建置 Vue 和 Spring Boot。`.gcloudignore` 會排除本機 service account 金鑰、`.env` 和舊部署封存檔；不需把金鑰上傳到 Cloud Run。這個公開服務目前沒有標記 API 的登入保護；日後修好 Sheet 權限並加上登入驗證後，才適合把 `APP_MARKS_ENABLED` 設為 `true`。

## 先在本機跑畫面與 API（不連 Google Sheet）

以下指令都從專案根目錄開始執行。

這個 demo 模式會把資料暫存在記憶體，重啟後會清空。適合先看畫面與點擊流程。

```bash
SPRING_PROFILES_ACTIVE=demo ./mvnw spring-boot:run
```

另開 VS Code 終端機：

```bash
cd frontend
npm ci
npm run dev
```

開啟 Vite 顯示的網址，通常是 `http://localhost:5173`。Vite 會把 `/api` 請求轉給 Spring Boot 的 `localhost:8080`。

如果想在本機試「同一網址提供前後端」，先在 `frontend/` 執行 `npm run build`，再啟動 Spring Boot，開啟 `http://localhost:8080`。建置產物會放在 `src/main/resources/static/`，不納入 Git。

## 本機連接真正的 Google Sheet

本機後端使用 Google 的 Application Default Credentials (ADC)。這個專案不需要前端 API key 或 OAuth client ID；連線身分是後端的 service account。

1. 在 [Google Cloud Console](https://console.cloud.google.com/) 選擇你的專案，到 **APIs & Services → Library** 啟用 **Google Sheets API**。
2. 到 **IAM & Admin → Service Accounts** 建立一個 service account，複製它的 email（通常結尾是 `.iam.gserviceaccount.com`）。不需要授予專案管理員角色。
3. 打開你的 Google Sheet，按 **Share**，把 service account email 加為 **Editor**。工作表仍可保持私人。
4. 回到 service account 的 **Keys → Add key → Create new key → JSON**，下載本機用的金鑰，放在專案根目錄並命名為 `google_sheet_secret-mark-credentials.json`。這個檔名已加入 `.gitignore` 和 `.dockerignore`；不要提交到 Git，也不要貼在聊天中。
5. 在啟動 Spring Boot 的終端機執行：

   ```bash
   export APP_SHEET_ID="你的 Sheet ID"
   export GOOGLE_APPLICATION_CREDENTIALS="$PWD/google_sheet_secret-mark-credentials.json"
   unset SPRING_PROFILES_ACTIVE
   ./mvnw spring-boot:run
   ```

另開終端機啟動前端：

```bash
cd frontend
npm ci
npm run dev
```

開啟 `http://localhost:5173`，用左右箭頭切換月份，點日期後會出現紅色葉子。到 Sheet 的 `secret_mark` 分頁檢查是否新增 `YYYY-MM-DD` / `did`。取消標記後，該日期的整列會刪除，後面的資料列會往上移。重新整理網頁會從 Sheet 重新讀取。

也可以先直接檢查後端讀取是否成功：

```bash
curl -i 'http://localhost:8080/api/marks?month=2027-01'
```

不啟動網站也能直接驗證金鑰與 Sheet 讀取權限（這個測試不會修改 Sheet）：

```bash
APP_SHEET_ID="你的 Sheet ID" GOOGLE_APPLICATION_CREDENTIALS="$PWD/google_sheet_secret-mark-credentials.json" ./mvnw -Dtest=GoogleSheetsConnectionTest -DverifySheet=true test
```

如需驗證實際新增及整列刪除，可執行下列測試；它會在 Sheet 新增一筆專用測試列，然後刪除：

```bash
APP_SHEET_ID="你的 Sheet ID" GOOGLE_APPLICATION_CREDENTIALS="$PWD/google_sheet_secret-mark-credentials.json" ./mvnw -Dtest=GoogleSheetsWriteTest -DverifySheetWrite=true test
```

正常會回傳 HTTP 200 和 `{"dates":[...]}`。若回傳 HTTP 502，查看 Spring Boot 終端機中的錯誤：`APP_SHEET_ID is not set` 表示沒有設定 Sheet ID；`Google credentials are unavailable` 表示程式找不到憑證；`Could not obtain Google access token` 表示無法連線到 Google 登入服務或金鑰無效；Google 回傳 403 時，檢查 Sheet 是否分享給正確的 service account，以及 Sheets API 是否啟用；404 時檢查 Sheet ID 和 `secret_mark` 分頁名稱。

若你使用 IntelliJ，在 Spring Boot Run Configuration 的 environment variables 加入 `APP_SHEET_ID`，以及 `GOOGLE_APPLICATION_CREDENTIALS` 及 JSON 金鑰的**絕對路徑**，並確認沒有啟用 `demo` profile。可以用 IntelliJ 跑後端、VS Code 終端機跑前端。

之後部署 Cloud Run 時，應將同一個 service account 設為 Cloud Run 的 **service identity**；Cloud Run 可自動提供憑證，不需上傳 JSON key。[Google 官方說明](https://docs.cloud.google.com/run/docs/securing/service-identity)

## PWA（安裝到手機或電腦）

前端可安裝成 App，設定在 `frontend/public/`：`manifest.json`（名稱、圖示、顏色）、`sw.js`（service worker）和 `icons/`。

- iPhone：用 Safari 開啟網站，選 **分享 → 加入主畫面**。
- Android／電腦：用 Chrome 開啟網站，選 **安裝應用程式**。

離線時只能開啟月曆畫面；`/api` 不快取，所以讀取和修改標記都需要網路。Service worker 只在正式建置中啟用，`npm run dev` 不會啟用。

## 測試

```bash
./mvnw test
cd frontend && npm run build
```

目前版本未加入「只有擁有者可修改」的登入驗證。這版供本機功能測試；正式公開部署前，需要保護 `PUT /api/marks/{date}`。
