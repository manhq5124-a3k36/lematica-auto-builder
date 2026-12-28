# Litematica Advanced Auto Builder

Mod Fabric **client-side** cho **Minecraft 1.21.11**, xây công trình từ schematic **Litematica** bằng thao tác tương tác hợp lệ (đưa item lên tay, nhìn vào mặt block, click đặt), tôn trọng giới hạn của server.

> **Trạng thái kiểm tra (nói thẳng):**
> - Đã kiểm tra: toàn bộ mã nguồn (45 file class kể cả lớp lồng) biên dịch sạch (`javac -Xlint:all`, không cảnh báo) trên bộ stub khớp API; 25 kiểm thử logic (hàng đợi, thứ tự lớp, cửa sổ duyệt, backoff, giới hạn thử lại, phát hiện từ chối/bảo vệ, tiến độ) đều qua.
> - Các tên lớp/hàm Minecraft, Litematica, MaLiLib, Fabric API được đối chiếu với mã nguồn thật của nhánh `LTS/1.21.11` (Litematica, MaLiLib, Tweakeroo, MiniHUD) và Fabric API `1.21.11`.
> - **Chưa chạy `gradlew build` thật** vì môi trường tạo mã không truy cập được `maven.fabricmc.net`. Lần build đầu trên máy bạn có thể lộ vài lỗi nhỏ về tên API; xem mục "API chưa xác minh tuyệt đối" bên dưới và gửi log để sửa.
> - Chưa thử trong game.

## 1. Cấu trúc thư mục

```
litematica-auto-builder/
├── build.gradle / settings.gradle / gradle.properties
├── gradlew, gradlew.bat, gradle/wrapper/      (Gradle wrapper của Litematica)
├── libs/                                      (tùy chọn: đặt jar Litematica/MaLiLib)
└── src/main/
    ├── resources/
    │   ├── fabric.mod.json
    │   └── assets/litematica_auto_builder/lang/{vi_vn,en_us}.json
    └── java/dev/litematica/autobuilder/
        ├── core/           AutoBuilderMod (entrypoint, phím tắt, sự kiện), ModInfo
        ├── config/         AutoBuilderConfig (JSON, tự "sanitize")
        ├── schematic/      SchematicAccess (adapter duy nhất chạm API Litematica),
        │                   SchematicRegion, SchematicScanner (quét theo ngân sách thời gian)
        ├── builder/        AutoBuilder (bộ điều khiển), BuildQueue, BuildEntry,
        │                   LayerBuilder, SequentialBuilder, ProgressTracker, BuildState, PlacementStatus
        ├── inventory/      InventoryManager (chọn hotbar, hoán đổi từ inventory, đếm thiếu)
        ├── placement/      PlacementPlanner (Smart Placement), RotationHandler,
        │                   BlockStateValidator, InteractionFilter, PlacementPlan
        ├── networking/     ServerFeedback (ping -> thời gian chờ xác nhận)
        ├── compatibility/  ServerCompatibility, RetryManager
        ├── gui/            AutoBuilderScreen
        └── utils/          Lang, ChatUtils, MathUtils
```

## 2. Yêu cầu / phiên bản (lấy từ build của Litematica 1.21.11)

| Thành phần | Phiên bản |
|---|---|
| Minecraft | 1.21.11 |
| Java | 21 |
| Fabric Loader | >= 0.19.5 |
| Fabric API | 0.141.6+1.21.11 |
| Mappings | **Mojang official** (Litematica 1.21.11 dùng mappings này) |
| Litematica | 0.26.x (nhánh LTS/1.21.11 của sakura-ryoko) |
| MaLiLib | >= 0.27.21 |
| Gradle / Loom | Gradle wrapper kèm theo / Loom `1.17-SNAPSHOT` (giống Litematica) |

Nên dùng bản Litematica mới nhất (trang chính thức của Litematica có thông báo yêu cầu cập nhật).

## 3. Cài đặt (người chơi)

1. Cài Fabric Loader cho 1.21.11.
2. Bỏ vào `.minecraft/mods/`: Fabric API, MaLiLib, Litematica, và `litematica-auto-builder-1.0.0.jar`.
3. Vào game, tải schematic bằng Litematica và đặt placement (Litematica phải đang **bật** placement).

## 4. Build file JAR

```bash
# Linux / macOS
./gradlew build
# Windows
gradlew.bat build
```

File mod: `build/libs/litematica-auto-builder-1.0.0.jar` (không dùng file `-sources`).

### Cách nhanh nhất nếu không muốn cài gì: build bằng GitHub Actions

1. Tạo một repository **mới** trên GitHub, giải nén zip rồi upload **toàn bộ nội dung bên trong thư mục `litematica-auto-builder`** (nhớ cả thư mục ẩn `.github`) lên nhánh chính.
2. Vào tab **Actions** > workflow **Build mod jar** (tự chạy sau khi push, hoặc bấm **Run workflow**).
3. Khi chạy xong (khoảng 3-6 phút), mở lần chạy đó, kéo xuống **Artifacts** và tải `litematica-auto-builder-jar`. Giải nén sẽ có file `litematica-auto-builder-1.0.0.jar`.

Nếu lần chạy báo đỏ, mở log của bước **Build** và gửi cho mình đoạn lỗi.

### Build trên máy của bạn

- Cần JDK 21 và Internet lần đầu (tải Minecraft, mappings, Loom, thư viện).
- Nếu Maven của Litematica/MaLiLib không tải được: tải 2 jar bản 1.21.11 từ Modrinth rồi đặt vào `libs/` (tên bắt đầu bằng `litematica` và `malilib`); `build.gradle` sẽ tự dùng chúng.
- Chạy thử trong môi trường dev: `./gradlew runClient`.
- Nếu `1.17-SNAPSHOT` của Loom không còn, đổi theo phiên bản Loom mà `build.gradle` của Litematica đang dùng.

## 5. Sử dụng

| Phím mặc định | Chức năng |
|---|---|
| `[` | Mở giao diện Auto Builder |
| `]` | Bắt đầu / Tạm dừng / Tiếp tục |
| `\` | Dừng |

Đổi phím tại Options > Controls > "Litematica Auto Builder".

Giao diện gồm: bật/tắt Auto Builder; Bắt đầu/Tạm dừng/Tiếp tục/Dừng; quét lại; chọn thứ tự xây (từng lớp / tuần tự / gần nhất); chế độ nhìn; bật/tắt chế độ plugin bảo vệ; thông tin schematic; block hoàn thành/còn lại; % tiến độ + tốc độ + ETA; block còn thiếu (so với inventory); trạng thái đặt block; trạng thái tương thích server.

**Thanh HUD tiến độ** (giữa phía trên màn hình, giống mod Auto Printer trong video bạn gửi): tên, %, tốc độ block/giây, thanh tiến độ, trạng thái đặt block và ping. Hiện khi Auto Builder đang chạy/tạm dừng/vừa xong; bật/tắt bằng nút "Thanh HUD" trong GUI hoặc khóa `showHud` trong cấu hình. Không hiện khi nhấn F1.

Mod **không tự di chuyển** và **không phá block**. Hãy đứng gần công trình; khi hết tầm với, trạng thái sẽ báo "Ngoài tầm với".

## 6. Cách mod tương thích với server

- Chỉ dùng thao tác của người chơi thật: `MultiPlayerGameMode#useItemOn`, chọn ô hotbar, click hoán đổi ô inventory. **Không tạo/giả mạo packet, không đụng tới xác thực tài khoản.**
- Không click trúng block có hành động sử dụng (rương, cửa, nút...) vì mod không giả lập sneak.
- Chế độ nhìn **STRICT** (mặc định): chỉ đặt khi có tia nhìn thẳng tới mặt block và góc nhìn đúng hướng vào điểm click (giống người chơi thật). Chế độ **FLEXIBLE** (tùy chọn) xoay tới các góc rời rạc để ép hướng block (stairs, piston...) và **có thể bị anti-cheat nghi ngờ**; mod không che giấu hay làm mờ điều này.
- Tốc độ mặc định 1 block / 5 tick (4 block/giây), tối thiểu 2 tick; không vượt quá nhịp của người chơi.
- Sau mỗi lần đặt, mod chờ `ping + vài tick` rồi đọc lại trạng thái block: khớp = server chấp nhận; trở về như cũ = **bị từ chối**. Có kiểm tra lại lần hai để bắt "block ma".
- Bị từ chối: thử lại có giới hạn với backoff lũy tiến (mặc định tối đa 3 lần), sau đó bỏ qua và chỉ thử lại sau cooldown dài. **Không bao giờ lặp vô hạn.**
- Từ chối liên tiếp (mặc định 5) => tự **tạm dừng**. Nhiều từ chối trong cùng chunk => đánh dấu **vùng có thể bị bảo vệ** và bỏ qua chunk đó một thời gian.
- Chế độ "plugin bảo vệ": đọc tin nhắn chat/action bar ngay sau lần đặt (từ khóa trong cấu hình) để nhận ra thiếu quyền (WorldGuard, claim...) => tạm dừng; nhận ra "quá nhanh/cooldown" => tự giãn nhịp.
- Mod **không** cố vượt anti-cheat, giới hạn tương tác hay quyền xây của server.

**Lưu ý:** nhiều server cấm mod kiểu "printer/auto-build". Hãy đọc luật server trước khi dùng; việc sử dụng là trách nhiệm của bạn.

## 7. Cấu hình

File `config/litematica_auto_builder.json` (tự tạo lần chạy đầu). Các khóa chính: `buildOrder`, `aimMode`, `placeIntervalTicks`, `scanBudgetMicros`, `rescanIntervalTicks`, `maxRetriesPerBlock`, `retryBackoffTicks`, `pauseAfterConsecutiveRejections`, `protectionAware`, `showHud`, `stopOnProtectionMessage`, `rejectionKeywords`, `rateLimitKeywords`, `autoRestockHotbar`, `restoreViewAfterPlace`, `maxQueueEntries`. Giá trị sai/ngoài khoảng được tự chỉnh về mức an toàn.

## 8. Hiệu năng

- Quét schematic theo lớp với **ngân sách thời gian mỗi tick** (mặc định 1,2 ms), không bao giờ quét toàn bộ trong một tick.
- Hàng đợi sắp xếp theo `TreeMap`; mỗi tick chỉ duyệt một "cửa sổ" (mặc định 1024 entry) và lập kế hoạch tối đa 3 block.
- Bộ đếm thiếu block cập nhật tăng dần; quét lại định kỳ (mặc định 20 giây) để phát hiện thay đổi và chunk mới tải.
- Mọi vòng lặp đều có giới hạn; lỗi bất ngờ được bắt và đưa Auto Builder về trạng thái Lỗi thay vì làm sập game.

## 9. Giới hạn đã biết

- Không phá block sai; block sai hướng/sai loại đang chiếm vị trí được đếm là "bị chặn".
- Đặt chất lỏng, portal, lửa, đầu piston... bị bỏ qua. Nửa trên của cửa/cây hai ô và đầu giường được tự xử lý khi đặt nửa dưới. Slab đôi đặt hai bước.
- Block cần hướng từ "vị trí đứng" (stairs, observer...) có thể không đặt được từ chỗ bạn đang đứng ở chế độ STRICT; hãy đổi chỗ đứng hoặc dùng FLEXIBLE (xem cảnh báo).
- Item đặc biệt (vật phẩm có dữ liệu riêng) dùng item mà Litematica `MaterialCache` trả về.

## 10. API chưa xác minh tuyệt đối

Đã đối chiếu mã nguồn thật cho gần như mọi lệnh gọi. Các điểm còn dựa vào kiến thức về Mojang mappings (nếu lỗi biên dịch, đây là nơi nên xem trước): `Abilities.mayBuild` (ServerCompatibility.canBuild), `Screen`/`Button.builder`/`GuiGraphics.drawString` trong `AutoBuilderScreen`, tọa độ Maven `fi.dy.masa.litematica:litematica-fabric-1.21.11:0.26.17` (nếu không tải được, dùng `libs/`).

## 11. Mở rộng

- Thuật toán thứ tự mới: implement `BuildStrategy` rồi thêm vào `AutoBuilder#strategyFor`.
- Đổi nguồn schematic: chỉ cần sửa `SchematicAccess`.
- Thêm block cần xử lý đặc biệt: `BlockStateValidator` (so sánh trạng thái) và `PlacementPlanner` (cách click).
