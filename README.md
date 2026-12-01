# Ghi Âm Cuộc Gọi (cho Honor 400 Pro)

App Android tự làm để ghi âm cuộc gọi mà **không phát lời thông báo ghi âm** như app Điện thoại của Honor.

## App làm được gì

- Tự động ghi âm mọi cuộc gọi đến và đi (có thể tắt).
- Hiện một **nút ghi âm nổi** trong lúc gọi: chạm để bắt đầu hoặc dừng, kéo để đổi vị trí. Khi đang ghi, nút chuyển đỏ và đếm giờ.
- Tên file có ngày giờ, chiều gọi, tên trong danh bạ và số điện thoại, ví dụ
  `2026-12-01_20-15-03_GoiDen_Nguyen Van A_0901234567.m4a`.
- Bản ghi lưu trong **Quản lý tệp › Bộ nhớ trong › Recordings › GhiAmCuocGoi**.
- Trong app có danh sách bản ghi để nghe lại, chia sẻ (Zalo, Drive…) hoặc xóa.
- Không cần mạng, không gửi dữ liệu đi đâu.

## Giới hạn cần biết

Từ Android 10, Google không cho app bên ngoài lấy trực tiếp âm thanh cuộc gọi. App này ghi qua **micro** trong lúc gọi, có dịch vụ Trợ năng hỗ trợ. Vì vậy:

- Chắc chắn thu được giọng **của bạn**.
- Giọng **người bên kia** có thể nhỏ, hoặc không có, tùy máy và nguồn âm thanh. **Bật loa ngoài** thì thu được rõ cả hai bên.
- Gọi qua Zalo, Messenger hay WhatsApp không được hỗ trợ, chỉ ghi được cuộc gọi qua SIM.

---

## Bước 1: Tạo file APK

Chọn **một** trong hai cách.

### Cách A: Nhờ GitHub build giúp (không cần cài gì trên máy tính)

1. Tạo tài khoản miễn phí tại https://github.com (nếu chưa có).
2. Bấm **New repository**, đặt tên (ví dụ `ghi-am`), chọn **Private**, rồi bấm **Create repository**.
3. Trên trang repo vừa tạo, bấm **uploading an existing file**.
4. Giải nén file zip, rồi kéo **toàn bộ nội dung bên trong** thư mục `GhiAmCuocGoi` (không kéo chính thư mục đó) vào trang web. Phải có đủ thư mục ẩn `.github`.
   - Trên máy Mac, nhấn `Cmd + Shift + .` trong Finder để hiện thư mục ẩn.
5. Bấm **Commit changes**.
6. Mở tab **Actions**. Đợi khoảng 3–5 phút cho đến khi lượt build "Build APK" có dấu ✓ xanh.
7. Bấm vào lượt build đó, kéo xuống mục **Artifacts** và tải **GhiAmCuocGoi-apk**. Giải nén ra được file **`app-debug.apk`**.

Nếu lượt build bị ✗ đỏ, bấm vào bước bị lỗi, copy đoạn lỗi cuối cùng rồi gửi cho Claude để sửa.

### Cách B: Dùng Android Studio

1. Cài Android Studio từ https://developer.android.com/studio
2. Chọn **File › Open**, rồi mở thư mục `GhiAmCuocGoi`. Đợi Android Studio tải xong các thành phần cần thiết.
3. Chọn **Build › Build App Bundle(s) / APK(s) › Build APK(s)**. File APK nằm ở `app/build/outputs/apk/debug/app-debug.apk`.

## Bước 2: Cài lên điện thoại

1. Chép `app-debug.apk` sang điện thoại, qua cáp, Zalo "My Documents" hoặc Google Drive đều được.
2. Mở file bằng **Quản lý tệp**. Khi máy hỏi, cho phép **cài ứng dụng không rõ nguồn gốc**.
3. Nếu Honor cảnh báo "ứng dụng chưa xác minh", chọn **Vẫn cài đặt**. Đây là app bạn tự build nên máy không nhận ra.

## Bước 3: Thiết lập trong app (làm một lần)

Mở app **Ghi Âm Cuộc Gọi** và làm lần lượt 3 thẻ trên màn hình:

1. **Cấp quyền:** bấm *Cấp quyền* và cho phép tất cả (Micro, Điện thoại, Nhật ký cuộc gọi, Danh bạ, Nhạc và âm thanh).
2. **Bật dịch vụ Trợ năng:** bấm *Mở Trợ năng* › *Ứng dụng đã tải xuống* › *Ghi Âm Cuộc Gọi* › bật.
   - Nếu công tắc bị **mờ** hoặc máy báo "cài đặt bị hạn chế": quay lại app, bấm *Thông tin ứng dụng* › menu **⋮** góc trên bên phải › **Cho phép cài đặt bị hạn chế**, rồi bật lại.
3. **Cho chạy nền:** bấm *Bỏ tối ưu hóa pin* › *Cho phép*. Trên Honor nên làm thêm:
   **Cài đặt › Pin › Khởi chạy ứng dụng › Ghi Âm Cuộc Gọi**, tắt *Quản lý tự động* rồi bật cả 3 mục.
   Nếu bỏ qua bước này, MagicOS có thể tự tắt dịch vụ và app sẽ không ghi âm nữa.

## Bước 4: Gọi thử và chọn nguồn âm thanh tốt nhất

1. Gọi thử cho một người quen, nói vài câu rồi cúp máy.
2. Mở app và nghe lại bản ghi ở phần **Bản ghi âm**.
3. Nếu bản ghi im lặng hoặc không nghe được người bên kia, đổi **Nguồn âm thanh** trong app rồi gọi thử lại. Thử lần lượt:
   *Nhận dạng giọng nói* → *Giao tiếp thoại* → *Micro* → *Micro quay phim* → *Luồng cuộc gọi*.
   Giữ lại nguồn cho kết quả tốt nhất trên máy bạn.

## Cập nhật app sau này

Mỗi lần GitHub build, file APK được ký bằng một khóa mới. Muốn cài bản mới, bạn phải **gỡ bản cũ trước**. Các bản ghi vẫn nằm nguyên trong `Recordings/GhiAmCuocGoi`. Sau khi cài lại, nhớ cấp quyền **Nhạc và âm thanh** để app hiện lại danh sách bản ghi cũ.

## Lưu ý

Quy định về việc ghi âm khi người kia không biết khác nhau tùy nơi, nhất là khi bạn chia sẻ bản ghi hoặc dùng nó làm bằng chứng. Hãy cân nhắc trước khi dùng.

## Cấu trúc mã nguồn

| File | Vai trò |
|---|---|
| `CallRecorderService.kt` | Dịch vụ Trợ năng: theo dõi cuộc gọi, tự ghi âm, nút nổi, đặt tên file |
| `CallRecorder.kt` | Ghi âm bằng MediaRecorder, tự thử nguồn khác nếu nguồn đã chọn lỗi |
| `Storage.kt` | Lưu, đặt tên và liệt kê bản ghi trong `Recordings/GhiAmCuocGoi` |
| `MainActivity.kt` | Màn hình chính: hướng dẫn thiết lập, cài đặt, danh sách bản ghi |
| `Prefs.kt` | Lưu cài đặt |

Yêu cầu: Android 12 trở lên (Honor 400 Pro chạy Android 15 / MagicOS 9 hoặc mới hơn).
